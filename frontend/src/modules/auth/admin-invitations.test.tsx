import { render, screen, waitFor } from '@testing-library/react';
import userEvent from '@testing-library/user-event';
import { MemoryRouter } from 'react-router-dom';
import { beforeEach, afterEach, expect, it, vi } from 'vitest';
import { AppProviders } from '@/app/providers';
import { http } from '@/services/http';
import { setSession, type User } from './session';
import { AdminAccountsPage } from './admin-accounts-page';

const admin: User = { id: 'admin-fixture', email: 'admin@example.test', displayName: 'Fixture Admin', phone: null, preferredLanguage: 'en', status: 'ACTIVE', roles: ['ADMIN'], permissions: ['user.manage'], directPermissions: [], version: 0 };
const staff = { id: 'pending-staff', email: 'keeper@example.test', displayName: 'Fixture Keeper', status: 'PENDING_ACTIVATION', roles: 'STAFF', staffNumber: 'KEEPER-TEST', designation: 'ANIMAL_KEEPER', invitation: { status: 'EXPIRED', channel: 'SMTP', delivery: 'SMTP_ACCEPTED', expiresAt: '2026-01-01T00:00:00Z', deliveredAt: '2025-12-30T00:00:00Z', errorCode: null } };
function app() { return render(<AppProviders bootstrapSession={false}><MemoryRouter><AdminAccountsPage /></MemoryRouter></AppProviders>); }
beforeEach(() => setSession({ user: admin, accessToken: 'fixture-token', expiresAt: Date.now() + 600000 }));
afterEach(() => { vi.restoreAllMocks(); setSession(null); });
it('queues a staff invitation without collecting/sending a password or claiming it was sent', async () => {
  vi.spyOn(http, 'get').mockImplementation(async url => ({ data: url === '/api/v1/users' ? { items: [], totalElements: 0 } : url === '/api/v1/permissions' ? [] : { channel: 'LOCAL_FILE', configured: true } }));
  const post = vi.spyOn(http, 'post').mockResolvedValue({ data: { id: 'pending-staff', status: 'PENDING_ACTIVATION' } });
  app(); await userEvent.click(screen.getByRole('button', { name: 'Invite staff member' }));
  await userEvent.type(screen.getByLabelText('Full name'), 'Fixture Keeper');
  await userEvent.type(screen.getByLabelText('Email address'), 'keeper@example.test');
  await userEvent.type(screen.getByLabelText('Staff number'), 'KEEPER-TEST');
  await userEvent.clear(screen.getByLabelText('Employment start'));await userEvent.type(screen.getByLabelText('Employment start'), '2026-11-07');
  expect(screen.queryByLabelText('Password')).not.toBeInTheDocument();
  await userEvent.click(screen.getByRole('button', { name: 'Create invitation' }));
  expect(await screen.findByRole('status')).toHaveTextContent('queued for delivery');
  expect(post).toHaveBeenCalledWith('/api/v1/admin/staff', { displayName: 'Fixture Keeper', email: 'keeper@example.test', staffNumber: 'KEEPER-TEST', designation: 'ANIMAL_KEEPER', employmentStart: '2026-11-07', permissions: [] });
  expect(screen.queryByText('Sent')).not.toBeInTheDocument();expect(screen.getByText(/Invitations are not emailed/)).toBeInTheDocument();
});
it('reissues an expired invitation through the protected endpoint after confirmation', async () => {
  vi.spyOn(http, 'get').mockImplementation(async url => ({ data: url === '/api/v1/users' ? { items: [staff], totalElements: 1 } : url === '/api/v1/permissions' ? [] : { channel: 'SMTP', configured: true } }));
  vi.spyOn(window, 'confirm').mockReturnValue(true);const post = vi.spyOn(http, 'post').mockResolvedValue({ data: {} });
  app(); expect(await screen.findByText('Expired')).toBeInTheDocument();await userEvent.click(screen.getByRole('button', { name: 'Resend invitation' }));
  await waitFor(() => expect(post).toHaveBeenCalledWith('/api/v1/admin/staff/pending-staff/invitation'));
  expect(await screen.findByRole('status')).toHaveTextContent('Earlier activation links are invalid');
});
it('invites an Admin with only name and email and shows searchable registered identity and role', async () => {
  const first = { ...staff, id: admin.id, displayName: admin.displayName, email: admin.email, roles: 'ADMIN', status: 'ACTIVE', designation: null, invitation: null };
  const get = vi.spyOn(http, 'get').mockImplementation(async url => ({ data: url === '/api/v1/users' ? { items: [first], totalElements: 1 } : url === '/api/v1/permissions' ? [] : { channel: 'LOCAL_FILE', configured: true } }));
  const post = vi.spyOn(http, 'post').mockResolvedValue({ data: { id: 'second-admin', status: 'PENDING_ACTIVATION' } });
  app();expect(await screen.findByText(admin.email, { selector: 'td' })).toBeInTheDocument();expect(screen.getByText('ADMIN', { selector: 'td' })).toBeInTheDocument();
  await userEvent.type(screen.getByRole('searchbox', { name: 'Search accounts' }), 'ADMIN');
  await waitFor(() => expect(get).toHaveBeenCalledWith('/api/v1/users', { params: { search: 'ADMIN', status: '', page: 0, size: 20, sort: 'displayName' } }));
  await userEvent.click(screen.getByRole('button', { name: 'Add Admin' }));
  await userEvent.type(screen.getByLabelText('Full name'), 'Second Admin');await userEvent.type(screen.getByLabelText('Email address'), 'second-admin@example.test');
  expect(screen.queryByLabelText('Password')).not.toBeInTheDocument();expect(screen.queryByLabelText('Staff number')).not.toBeInTheDocument();
  await userEvent.click(screen.getByRole('button', { name: 'Create Admin invitation' }));
  expect(await screen.findByRole('status')).toHaveTextContent('Admin account created; an activation message is queued');
  expect(post).toHaveBeenCalledWith('/api/v1/admin/admins', { displayName: 'Second Admin', email: 'second-admin@example.test' });
  expect(screen.queryByText('Sent')).not.toBeInTheDocument();
});
it('keeps an Admin invitation form available after an API failure', async () => {
  vi.spyOn(http, 'get').mockImplementation(async url => ({ data: url === '/api/v1/users' ? { items: [], totalElements: 0 } : url === '/api/v1/permissions' ? [] : { channel: 'LOCAL_FILE', configured: true } }));
  vi.spyOn(http, 'post').mockRejectedValue(new Error('Invitation failed'));
  app();await userEvent.click(screen.getByRole('button', { name: 'Add Admin' }));
  await userEvent.type(screen.getByLabelText('Full name'), 'Second Admin');await userEvent.type(screen.getByLabelText('Email address'), 'duplicate@example.test');
  await userEvent.click(screen.getByRole('button', { name: 'Create Admin invitation' }));
  expect(await screen.findByRole('alert')).toBeInTheDocument();expect(screen.getByLabelText('Email address')).toHaveValue('duplicate@example.test');
  expect(screen.queryByText(/Admin account created/)).not.toBeInTheDocument();
});
it('reissues a pending Admin invitation using the Admin endpoint', async () => {
  vi.spyOn(http, 'get').mockImplementation(async url => ({ data: url === '/api/v1/users' ? { items: [{ ...staff, roles: 'ADMIN' }], totalElements: 1 } : url === '/api/v1/permissions' ? [] : { channel: 'LOCAL_FILE', configured: true } }));
  vi.spyOn(window, 'confirm').mockReturnValue(true);const post = vi.spyOn(http, 'post').mockResolvedValue({ data: {} });
  app();await screen.findByText('Expired');await userEvent.click(screen.getByRole('button', { name: 'Resend invitation' }));
  await waitFor(() => expect(post).toHaveBeenCalledWith('/api/v1/admin/admins/pending-staff/invitation'));
});
