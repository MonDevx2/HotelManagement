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

let apiBaseUrl = 'http://localhost:8080';
let authToken: string | null = null;

export function getApiBaseUrl() {
  return apiBaseUrl;
}

export async function setApiBaseUrl(url: string) {
  apiBaseUrl = url.trim().replace(/\/+$/, '');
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

export async function login(username: string, password: string) {
  if (isTauriRuntime()) {
    const data = await invoke<any>('api_login', { payload: { username, password } });
    authToken = data.token;
    return data;
  }
  const res = await fetch(`${apiBaseUrl}/api/v1/auth/login`, {
    method: 'POST',
    headers: { 'Content-Type': 'application/json' },
    body: JSON.stringify({ username, password }),
  });
  const json = await res.json();
  if (!res.ok) throw new Error(json.message || 'เข้าสู่ระบบไม่สำเร็จ');
  authToken = json.token;
  return json;
}

export async function apiRequest<T = any>(
  method: 'GET' | 'POST' | 'PUT' | 'PATCH' | 'DELETE',
  path: string,
  body?: unknown
): Promise<T> {
  if (isTauriRuntime()) {
    return invoke<T>('api_request', { method, path, body: body ?? null });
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
  const blob = new Blob([content], { type: 'text/csv;charset=utf-8;' });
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
