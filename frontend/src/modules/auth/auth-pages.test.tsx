import { render, screen } from '@testing-library/react';
import userEvent from '@testing-library/user-event';
import { MemoryRouter } from 'react-router-dom';
import { beforeEach, afterEach, describe, it, expect, vi } from 'vitest';
import { AppProviders } from '@/app/providers';
import { AppRoutes } from '@/routes/app-routes';
import { authTransport, setSession, sessionSnapshot, refreshSession, type User } from './session';
import { http } from '@/services/http';

const visitor: User = { id: 'test-user', email: 'visitor@example.test', displayName: 'Test Visitor', phone: null, preferredLanguage: 'en', status: 'ACTIVE', roles: ['VISITOR'], permissions: ['booking.create'], directPermissions: [], version: 0 };
function app(path: string) { return render(<AppProviders bootstrapSession={false}><MemoryRouter initialEntries={[path]}><AppRoutes /></MemoryRouter></AppProviders>); }
beforeEach(() => setSession(null));
afterEach(() => { vi.restoreAllMocks(); setSession(null); });
describe('authentication pages and access', () => {
  it('protects workspace routes when no session exists', () => { app('/visitor'); expect(screen.getByRole('heading', { name: 'Sign in to your account' })).toBeInTheDocument(); });
  it('does not render an admin page for a visitor', () => { setSession({ user: visitor, accessToken: 'fixture-token', expiresAt: Date.now() + 600000 }); app('/admin'); expect(screen.getByRole('heading', { name: 'Access restricted' })).toBeInTheDocument(); expect(screen.queryByText('Accounts & staff')).not.toBeInTheDocument(); });
  it('validates registration before sending any request', async () => {
    const request = vi.spyOn(authTransport, 'post'); app('/register'); await userEvent.click(screen.getByRole('button', { name: 'Create account' }));
    expect(await screen.findByText('Enter a valid email address')).toBeInTheDocument(); expect(screen.getByText('Use at least 12 characters')).toBeInTheDocument(); expect(request).not.toHaveBeenCalled();
  });
  it('signs in through the API and reaches the visitor workspace', async () => {
    vi.spyOn(authTransport, 'get').mockResolvedValue({ data: {} });
    vi.spyOn(authTransport, 'post').mockResolvedValue({ data: { accessToken: 'fixture-token', expiresIn: 600, user: visitor } });
    vi.spyOn(http, 'get').mockImplementation(async url => ({ data: url === '/api/v1/dashboards/visitor' ? { role: 'VISITOR', profile: visitor } : { items: [], totalElements: 0, page: 0, size: 20 } }));
    app('/login'); await userEvent.type(screen.getByLabelText('Email address'), visitor.email); await userEvent.type(screen.getByLabelText('Password'), 'Fixture-password-2026!');
    await userEvent.click(screen.getByRole('button', { name: 'Sign in' })); expect(await screen.findByRole('heading', { name: 'Welcome, Test.' })).toBeInTheDocument(); expect(sessionSnapshot()?.user.id).toBe(visitor.id);
  });
  it('serializes refresh calls instead of replaying the same cookie in parallel', async () => {
    vi.spyOn(authTransport, 'get').mockResolvedValue({ data: {} });
    const post = vi.spyOn(authTransport, 'post').mockResolvedValue({ data: { accessToken: 'rotated-fixture', expiresIn: 600, user: visitor } });
    await Promise.all([refreshSession(), refreshSession(), refreshSession()]); expect(post).toHaveBeenCalledTimes(1); expect(sessionSnapshot()?.accessToken).toBe('rotated-fixture');
  });
  it('disables password reset when the link has no token', () => { app('/reset-password'); expect(screen.getByRole('alert')).toHaveTextContent('missing its verification token'); expect(screen.queryByRole('button', { name: 'Reset password' })).not.toBeInTheDocument(); });
  it('protects account management from a visitor and an Admin without user.manage', () => {
    setSession({ user: { ...visitor, roles: ['ADMIN'], permissions: [] }, accessToken: 'fixture-token', expiresAt: Date.now() + 600000 });
    app('/admin/accounts');expect(screen.getByRole('heading', { name: 'Access restricted' })).toBeInTheDocument();expect(screen.queryByRole('button', { name: 'Add Admin' })).not.toBeInTheDocument();
  });
  it('activates an invited account through the existing endpoint with a recipient chosen password', async () => {
    vi.spyOn(authTransport, 'get').mockResolvedValue({ data: {} });const post=vi.spyOn(authTransport, 'post').mockResolvedValue({ data: {} });
    app('/activate-staff?token=one-time-test-fixture');
    await userEvent.type(screen.getByLabelText('New password'), 'Chosen-test-password-2026!');await userEvent.type(screen.getByLabelText('Confirm password'), 'Chosen-test-password-2026!');
    await userEvent.click(screen.getByRole('button', { name: 'Activate account' }));
    expect(await screen.findByRole('status')).toHaveTextContent('Your account is active.');
    expect(post).toHaveBeenCalledWith('/api/v1/auth/activate-staff', { token: 'one-time-test-fixture', password: 'Chosen-test-password-2026!' });
  });
  it('keeps password recovery on the sign-in page', () => { app('/login');expect(screen.getByRole('link', { name: 'Forgot password?' })).toHaveAttribute('href', '/forgot-password'); });
});
