use reqwest::Client;
use serde::{Deserialize, Serialize};
use serde_json::Value;
use std::sync::Mutex;
use tauri::State;

pub struct ApiState {
    pub client: Client,
    pub base_url: Mutex<String>,
    pub token: Mutex<Option<String>>,
}

impl Default for ApiState {
    fn default() -> Self {
        Self {
            client: Client::new(),
            base_url: Mutex::new(
                std::env::var("HOTEL_API_URL").unwrap_or_else(|_| "http://localhost:8080".into()),
            ),
            token: Mutex::new(None),
        }
    }
}

#[derive(Debug, Serialize, Deserialize)]
pub struct LoginPayload {
    pub username: String,
    pub password: String,
}

#[tauri::command]
fn set_api_url(state: State<'_, ApiState>, url: String) -> Result<String, String> {
    let trimmed = url.trim().trim_end_matches('/').to_string();
    let mut base = state.base_url.lock().map_err(|e| e.to_string())?;
    *base = trimmed.clone();
    Ok(trimmed)
}

#[tauri::command]
fn set_auth_token(state: State<'_, ApiState>, token: Option<String>) -> Result<(), String> {
    let mut guard = state.token.lock().map_err(|e| e.to_string())?;
    *guard = token;
    Ok(())
}

#[tauri::command]
async fn api_health(state: State<'_, ApiState>) -> Result<Value, String> {
    let url = format!("{}/api/v1/health", state.base_url.lock().map_err(|e| e.to_string())?);
    let resp = state
        .client
        .get(&url)
        .send()
        .await
        .map_err(|e| format!("ไม่สามารถเชื่อมต่อ API ได้: {e}"))?;
    resp.json::<Value>().await.map_err(|e| e.to_string())
}

#[tauri::command]
async fn api_login(state: State<'_, ApiState>, payload: LoginPayload) -> Result<Value, String> {
    let base = state.base_url.lock().map_err(|e| e.to_string())?.clone();
    let url = format!("{base}/api/v1/auth/login");
    let resp = state
        .client
        .post(&url)
        .json(&payload)
        .send()
        .await
        .map_err(|e| format!("เชื่อมต่อเซิร์ฟเวอร์ล้มเหลว: {e}"))?;
    let status = resp.status();
    let json = resp.json::<Value>().await.map_err(|e| e.to_string())?;
    if !status.is_success() {
        return Err(json["message"]
            .as_str()
            .unwrap_or("เข้าสู่ระบบไม่สำเร็จ")
            .to_string());
    }
    if let Some(tok) = json["token"].as_str() {
        let mut guard = state.token.lock().map_err(|e| e.to_string())?;
        *guard = Some(tok.to_string());
    }
    Ok(json)
}

#[tauri::command]
async fn api_request(
    state: State<'_, ApiState>,
    method: String,
    path: String,
    body: Option<Value>,
) -> Result<Value, String> {
    let base = state.base_url.lock().map_err(|e| e.to_string())?.clone();
    let token = state.token.lock().map_err(|e| e.to_string())?.clone();
    let url = format!("{base}{path}");

    let mut req = match method.to_uppercase().as_str() {
        "POST" => state.client.post(&url),
        "PUT" => state.client.put(&url),
        "PATCH" => state.client.patch(&url),
        "DELETE" => state.client.delete(&url),
        _ => state.client.get(&url),
    };

    if let Some(t) = token {
        req = req.bearer_auth(t);
    }
    if let Some(b) = body {
        req = req.json(&b);
    }

    let resp = req
        .send()
        .await
        .map_err(|e| format!("เชื่อมต่อ API ล้มเหลว: {e}"))?;
    let status = resp.status();
    let text = resp.text().await.map_err(|e| e.to_string())?;
    let json: Value = if text.is_empty() {
        Value::Null
    } else {
        serde_json::from_str(&text).unwrap_or(Value::String(text))
    };

    if !status.is_success() {
        let msg = json["message"]
            .as_str()
            .unwrap_or("เกิดข้อผิดพลาดในการเรียก API")
            .to_string();
        return Err(msg);
    }
    Ok(json)
}

#[cfg_attr(mobile, tauri::mobile_entry_point)]
pub fn run() {
    tauri::Builder::default()
        .manage(ApiState::default())
        .invoke_handler(tauri::generate_handler![
            set_api_url,
            set_auth_token,
            api_health,
            api_login,
            api_request
        ])
        .run(tauri::generate_context!())
        .expect("error while running Grand Aurora Front Desk Tauri app");
}
