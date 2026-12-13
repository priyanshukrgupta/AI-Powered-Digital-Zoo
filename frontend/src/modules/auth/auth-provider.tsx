import { createContext, useContext, useEffect, useRef, useState, useSyncExternalStore, type PropsWithChildren } from 'react';
import { useQueryClient } from '@tanstack/react-query';
import { Navigate, Outlet, useLocation } from 'react-router-dom';
import { refreshSession, sessionSnapshot, subscribeSession, type Session } from './session';

const AuthContext = createContext<{ session: Session | null; restoring: boolean }>({ session: null, restoring: true });
export function AuthProvider({ children, bootstrap = true }: PropsWithChildren<{ bootstrap?: boolean }>) {
  const session = useSyncExternalStore(subscribeSession, sessionSnapshot);
  const cache = useQueryClient(); const previousUser = useRef(session?.user.id);
  const [restoring, setRestoring] = useState(bootstrap);
  useEffect(() => { if (!bootstrap) return; let live = true; void refreshSession().catch(() => {}).finally(() => { if (live) setRestoring(false); }); return () => { live = false; }; }, [bootstrap]);
  useEffect(() => { if (previousUser.current !== session?.user.id) { cache.removeQueries({ predicate: query => !['foundation', 'public'].includes(String(query.queryKey[0])) }); previousUser.current = session?.user.id; } }, [session?.user.id, cache]);
  return <AuthContext.Provider value={{ session, restoring }}>{children}</AuthContext.Provider>;
}
export const useAuth = () => useContext(AuthContext);
export function RequireAuth({ role, permission, anyPermissions, anyRoles }: { role?: string; permission?: string; anyPermissions?: string[]; anyRoles?: string[] }) {
  const { session, restoring } = useAuth(); const location = useLocation();
  if (restoring) return <main className="auth-card" role="status">Restoring your session…</main>;
  if (!session) return <Navigate to="/login" state={{ from: location.pathname }} replace />;
  if ((role && !session.user.roles.includes(role)) || (permission && !session.user.permissions.includes(permission)) || (anyPermissions && !anyPermissions.some(value => session.user.permissions.includes(value))) || (anyRoles && !anyRoles.some(value => session.user.roles.includes(value)))) return <main className="auth-card"><h1>Access restricted</h1><p>Your account does not have access to this page.</p></main>;
  return <Outlet />;
}
