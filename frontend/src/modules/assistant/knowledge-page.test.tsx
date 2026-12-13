import { render, screen, waitFor } from '@testing-library/react';
import userEvent from '@testing-library/user-event';
import { MemoryRouter } from 'react-router-dom';
import { afterEach, expect, it, vi } from 'vitest';
import { AppProviders } from '@/app/providers';
import { setSession, type User } from '@/modules/auth/session';
import { http } from '@/services/http';
import { KnowledgePage } from './knowledge-page';

afterEach(() => { vi.restoreAllMocks(); setSession(null); });
it('uses existing education authoring and confirms exclusion of derived knowledge', async () => {
  const admin: User = { id: 'admin-fixture', email: 'admin@example.test', displayName: 'Admin', phone: null, preferredLanguage: 'en', status: 'ACTIVE', roles: ['ADMIN'], permissions: ['educational.write'], directPermissions: [], version: 0 };
  setSession({ user: admin, accessToken: 'fixture-token', expiresAt: Date.now() + 600000 });
  vi.spyOn(http, 'get').mockResolvedValue({ data: { configured: true, status: 'READY', documents: [
    { id: 'education:fixture:en', title: 'Elephant facts', url: '/animals/fixture', language: 'en', group: 'education', revision: 2, status: 'READY', error: '' },
  ] } });
  const post = vi.spyOn(http, 'post').mockResolvedValue({ data: {} });
  const confirm = vi.spyOn(window, 'confirm').mockReturnValue(false);
  render(<AppProviders bootstrapSession={false}><MemoryRouter><KnowledgePage /></MemoryRouter></AppProviders>);
  await screen.findByText('Elephant facts');
  expect(screen.getByRole('link', { name: 'Open animal education editors' })).toHaveAttribute('href', '/workspace/animals');
  await userEvent.click(screen.getByRole('button', { name: 'Remove from assistant' }));
  expect(post).not.toHaveBeenCalled();
  confirm.mockReturnValue(true);
  await userEvent.click(screen.getByRole('button', { name: 'Remove from assistant' }));
  await waitFor(() => expect(post).toHaveBeenCalledWith('/api/v1/admin/assistant/exclusion', { id: 'education:fixture:en', excluded: true }));
  expect(await screen.findByText('Source excluded from assistant answers.')).toBeInTheDocument();
});
it('allows local indexing while chat is awaiting its backend credential', async () => {
  const admin: User = { id: 'admin-local', email: 'local@example.test', displayName: 'Admin', phone: null, preferredLanguage: 'en', status: 'ACTIVE', roles: ['ADMIN'], permissions: ['educational.write'], directPermissions: [], version: 0 };
  setSession({ user: admin, accessToken: 'fixture-token', expiresAt: Date.now() + 600000 });
  vi.spyOn(http, 'get').mockResolvedValue({ data: { configured: false, embeddingsConfigured: true, status: 'IDLE', documents: [] } });
  const post = vi.spyOn(http, 'post').mockResolvedValue({ data: {} });
  render(<AppProviders bootstrapSession={false}><MemoryRouter><KnowledgePage /></MemoryRouter></AppProviders>);
  await screen.findByText(/Chat awaiting configuration · Embeddings configured/);
  const button = screen.getByRole('button', { name: 'Index updated knowledge' });
  expect(button).toBeEnabled();
  await userEvent.click(button);
  await waitFor(() => expect(post).toHaveBeenCalledWith('/api/v1/admin/assistant/index', {}));
});
