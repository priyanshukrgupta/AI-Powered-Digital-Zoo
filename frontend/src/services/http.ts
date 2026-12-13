import axios from 'axios';
import { refreshSession, sessionSnapshot, setSession } from '@/modules/auth/session';
import { notify } from '@/components/shared/toasts';

// Only a public API origin is consumed by the browser. Database configuration stays server-side.
export const http = axios.create({
  baseURL: import.meta.env.VITE_API_BASE_URL || '',
  timeout: 8_000,
  headers: { Accept: 'application/json' },
  withCredentials: true,
  withXSRFToken: true,
});
http.interceptors.request.use(async config => {
  let session = sessionSnapshot();
  if (session && session.expiresAt <= Date.now() + 15000) session = await refreshSession();
  if (session) config.headers.set('Authorization', `Bearer ${session.accessToken}`);
  return config;
});
http.interceptors.response.use(response => { if (response.config.method && !['get','head','options'].includes(response.config.method)) notify('Operation completed.'); return response; }, error => {
  if (axios.isAxiosError(error) && error.response?.status === 401) setSession(null);
  return Promise.reject(error);
});
