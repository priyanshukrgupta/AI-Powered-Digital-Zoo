import axios from 'axios';
import { z } from 'zod';

export interface User { id: string; email: string; displayName: string; phone: string | null; preferredLanguage: string; status: string; roles: string[]; permissions: string[]; directPermissions: string[]; version: number }
export interface Session { accessToken: string; expiresAt: number; user: User }
const issueSchema = z.object({ accessToken: z.string().min(1), expiresIn: z.number().positive(), user: z.object({ id: z.string(), email: z.string(), displayName: z.string(), phone: z.string().nullable(), preferredLanguage: z.string(), status: z.string(), roles: z.array(z.enum(['ADMIN', 'STAFF', 'VISITOR'])), permissions: z.array(z.string()), directPermissions: z.array(z.string()), version: z.number() }) });
type Issue = z.infer<typeof issueSchema>;
export const authTransport = axios.create({ baseURL: import.meta.env.VITE_API_BASE_URL || '', timeout: 8000, withCredentials: true, withXSRFToken: true });
let session: Session | null = null;
const listeners = new Set<() => void>();
let refreshing: Promise<Session> | null = null;
const channel = typeof BroadcastChannel !== 'undefined' ? new BroadcastChannel('digital-zoo-session') : null;
export const sessionSnapshot = () => session;
export const subscribeSession = (listener: () => void) => { listeners.add(listener); return () => { listeners.delete(listener); }; };
export function setSession(value: Session | null) { session = value; listeners.forEach(listener => listener()); }
if (channel) channel.onmessage = event => { if (event.data === 'logout') setSession(null); };
function accept(input: Issue) { const issue = issueSchema.parse(input); const value = { accessToken: issue.accessToken, expiresAt: Date.now() + issue.expiresIn * 1000, user: issue.user }; setSession(value); return value; }
export async function csrf() { await authTransport.get('/api/v1/auth/csrf'); }
export async function signIn(body: { email: string; password: string }) { await csrf(); return accept((await authTransport.post<Issue>('/api/v1/auth/login', body)).data); }
export async function registerVisitor(body: { email: string; password: string; displayName: string }) { await csrf(); return accept((await authTransport.post<Issue>('/api/v1/auth/register', body)).data); }
export async function refreshSession(): Promise<Session> {
  if (refreshing) return refreshing;
  const rotate = async () => { await csrf(); return accept((await authTransport.post<Issue>('/api/v1/auth/refresh')).data); };
  const run = async (): Promise<Session> => {
    if (typeof navigator !== 'undefined' && navigator.locks) return await navigator.locks.request('digital-zoo-refresh', rotate);
    return await rotate();
  };
  const pending = run().catch(error => { if (axios.isAxiosError(error) && error.response?.status === 401) setSession(null); throw error; }).finally(() => { refreshing = null; });
  refreshing = pending;
  return pending;
}
export async function signOut() { await csrf(); await authTransport.post('/api/v1/auth/logout'); setSession(null); channel?.postMessage('logout'); }
export function dashboardPath(user: User) { return user.roles.includes('ADMIN') ? '/admin' : user.roles.includes('STAFF') ? '/staff' : '/visitor'; }
export function apiError(error: unknown) { return axios.isAxiosError(error) ? String(error.response?.data?.detail || (error.response?.status === 401 ? 'Your session has expired. Sign in again.' : 'The request could not be completed. Check your connection and try again.')) : error instanceof Error ? error.message : 'The request could not be completed.'; }
