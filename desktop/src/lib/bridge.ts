import { invoke as tauriInvoke } from '@tauri-apps/api/core';

// Tauri rejects with a plain string. Turn it into an Error so callers can show err.message.
async function invoke<T>(command: string, args?: Record<string, unknown>): Promise<T> {
  try {
    return await tauriInvoke<T>(command, args);
  } catch (e) {
    throw e instanceof Error ? e : new Error(String(e));
  }
}

declare global {
  interface Window {
    __TAURI_INTERNALS__?: unknown;
  }
}

export const isTauriRuntime = () => typeof window !== 'undefined' && Boolean(window.__TAURI_INTERNALS__);

const URL_KEY = 'bfhotel.apiUrl';
let apiBaseUrl = localStorage.getItem(URL_KEY) || 'http://localhost:8080';
let authToken: string | null = null;
let onSessionEnded = () => {};

/** Called when the server no longer accepts this sign-in, for example after BF-HRM removed the access. */
export function setSessionEndedHandler(handler: () => void) {
  onSessionEnded = handler;
}

function sessionEnded() {
  onSessionEnded();
  return new Error('เซสชันสิ้นสุดแล้ว กรุณาเข้าสู่ระบบใหม่');
}

export function getApiBaseUrl() {
  return apiBaseUrl;
}

export async function setApiBaseUrl(url: string) {
  apiBaseUrl = url.trim().replace(/\/+$/, '');
  localStorage.setItem(URL_KEY, apiBaseUrl);
  if (isTauriRuntime()) {
    await invoke('set_api_url', { url: apiBaseUrl });
  }
}

export async function setAuthToken(token: string | null) {
  authToken = token;
  if (isTauriRuntime()) {
    await invoke('set_auth_token', { token });
  }
}

/** The message of the error when BF-HRM also wants a code from the person's authenticator app. */
export const CODE_NEEDED = 'TWO_STEP_CODE_REQUIRED';

async function postLogin(url: string, body: unknown) {
  const res = await fetch(url, {
    method: 'POST',
    headers: { 'Content-Type': 'application/json' },
    body: JSON.stringify(body),
  });
  const json = await res.json();
  if (json.error?.code === CODE_NEEDED) throw new Error(CODE_NEEDED);
  if (!res.ok) throw new Error(json.message || json.error?.message || 'เข้าสู่ระบบไม่สำเร็จ');
  return json;
}

export async function login(username: string, password: string) {
  const data = isTauriRuntime()
    ? await invoke<any>('api_login', { payload: { username, password } })
    : await postLogin(`${apiBaseUrl}/api/v1/auth/login`, { username, password });
  authToken = data.token;
  return data;
}

/** True when staff sign in with their BF-HRM account. */
export async function usesHrmLogin(): Promise<boolean> {
  return (await apiRequest<{ hrm: boolean }>('GET', '/api/v1/auth/methods')).hrm;
}

/** Sends the password and code to BF-HRM only, then gives BFhotel the ticket that comes back. */
export async function loginWithHrm(email: string, password: string, code?: string) {
  // The API gateway serves BFhotel at /hotel and BF-HRM at /hrm
  if (!apiBaseUrl.endsWith('/hotel')) {
    throw new Error('ที่อยู่เซิร์ฟเวอร์ต้องเป็นที่อยู่ของ API gateway ที่ลงท้ายด้วย /hotel');
  }
  const hrmUrl = apiBaseUrl.replace(/\/hotel$/, '/hrm');
  let data: any;
  if (isTauriRuntime()) {
    data = await invoke<any>('api_login_hrm', { hrmUrl, email, password, code });
  } else {
    const answer = await postLogin(`${hrmUrl}/api/v1/auth/app-login`, { app: 'bfhotel', email, password, code });
    data = await postLogin(`${apiBaseUrl}/api/v1/auth/hrm`, { ticket: answer.data.ticket });
  }
  authToken = data.token;
  return data;
}

export async function apiRequest<T = any>(
  method: 'GET' | 'POST' | 'PUT' | 'PATCH' | 'DELETE',
  path: string,
  body?: unknown
): Promise<T> {
  if (isTauriRuntime()) {
    try {
      return await invoke<T>('api_request', { method, path, body: body ?? null });
    } catch (e: any) {
      throw e.message === 'SESSION_ENDED' ? sessionEnded() : e;
    }
  }
  const headers: Record<string, string> = {};
  if (authToken) headers.Authorization = `Bearer ${authToken}`;
  if (body !== undefined) headers['Content-Type'] = 'application/json';
  const res = await fetch(`${apiBaseUrl}${path}`, {
    method,
    headers,
    body: body !== undefined ? JSON.stringify(body) : undefined,
  });
  const text = await res.text();
  const json = text ? JSON.parse(text) : null;
  if (json?.code === 'SESSION_ENDED') throw sessionEnded();
  if (!res.ok) throw new Error(json?.message || `HTTP ${res.status}`);
  return json as T;
}

export async function apiDownloadText(path: string, filename: string): Promise<void> {
  let content: string;
  if (isTauriRuntime()) {
    const raw = await invoke<any>('api_request', { method: 'GET', path, body: null });
    content = typeof raw === 'string' ? raw : JSON.stringify(raw);
  } else {
    const headers: Record<string, string> = {};
    if (authToken) headers.Authorization = `Bearer ${authToken}`;
    const res = await fetch(`${apiBaseUrl}${path}`, { headers });
    if (!res.ok) throw new Error(`HTTP ${res.status}`);
    content = await res.text();
  }
  download(new Blob([content], { type: 'text/csv;charset=utf-8;' }), filename);
}

/** Saves a file that the server sent as base64. */
export function saveFile(base64: string, filename: string, type: string) {
  download(new Blob([Uint8Array.from(atob(base64), (c) => c.charCodeAt(0))], { type }), filename);
}

function download(blob: Blob, filename: string) {
  const url = URL.createObjectURL(blob);
  const a = document.createElement('a');
  a.href = url;
  a.download = filename;
  document.body.appendChild(a);
  a.click();
  document.body.removeChild(a);
  URL.revokeObjectURL(url);
}

/** Today plus n days as YYYY-MM-DD in local time. UTC would give yesterday before 07:00 in Thailand. */
export function localDate(plusDays = 0) {
  const d = new Date();
  d.setDate(d.getDate() + plusDays);
  return d.toLocaleDateString('en-CA');
}

export function formatTHB(amount: number) {
  return new Intl.NumberFormat('th-TH', {
    style: 'currency',
    currency: 'THB',
    maximumFractionDigits: 0,
  }).format(amount || 0);
}
