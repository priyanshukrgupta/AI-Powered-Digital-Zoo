import { act, render, screen, waitFor } from '@testing-library/react';
import userEvent from '@testing-library/user-event';
import { QueryClient, QueryClientProvider } from '@tanstack/react-query';
import { MemoryRouter } from 'react-router-dom';
import { afterEach, expect, it, vi } from 'vitest';
import { AuthProvider } from './auth-provider';
import { ProfilePage } from './account-pages';
import { setSession, type User } from './session';
import { http } from '@/services/http';

const visitor: User = { id: 'profile-fixture', email: 'profile@example.test', displayName: 'Profile Fixture', phone: null, preferredLanguage: 'en', status: 'ACTIVE', roles: ['VISITOR'], permissions: [], directPermissions: [], version: 0 };
function app() {
  setSession({ user: visitor, accessToken: 'fixture-token', expiresAt: Date.now() + 600000 });
  const client = new QueryClient({ defaultOptions: { queries: { retry: false } } });
  render(<QueryClientProvider client={client}><AuthProvider bootstrap={false}><MemoryRouter><ProfilePage /></MemoryRouter></AuthProvider></QueryClientProvider>);
  return client;
}
afterEach(() => { vi.restoreAllMocks();setSession(null); });

it('prevents profile edits until the saved values have loaded', async () => {
  let complete: (value: { data: User }) => void = () => {};
  vi.spyOn(http, 'get').mockReturnValue(new Promise(resolve => { complete = resolve; }));
  app();
  expect(screen.getByLabelText('Full name')).toBeDisabled();
  expect(screen.getByRole('button', { name: 'Save profile' })).toBeDisabled();
  expect(screen.getByRole('status')).toHaveTextContent('Loading your profile');
  await act(async () => complete({ data: visitor }));
  await waitFor(() => expect(screen.getByLabelText('Full name')).toBeEnabled());
  expect(screen.getByLabelText('Full name')).toHaveValue('Profile Fixture');
});

it('preserves dirty profile fields when a background refresh returns saved data', async () => {
  const get = vi.spyOn(http, 'get').mockResolvedValue({ data: visitor });
  const client = app();
  await waitFor(() => expect(screen.getByLabelText('Full name')).toHaveValue('Profile Fixture'));
  await userEvent.clear(screen.getByLabelText('Full name'));
  await userEvent.type(screen.getByLabelText('Full name'), 'Unsaved reviewed name');
  get.mockResolvedValue({ data: { ...visitor, phone: '1234567890' } });
  await act(async () => { await client.invalidateQueries({ queryKey: ['profile'] }); });
  await waitFor(() => expect(screen.getByLabelText('Phone number')).toHaveValue('1234567890'));
  expect(screen.getByLabelText('Full name')).toHaveValue('Unsaved reviewed name');
});
