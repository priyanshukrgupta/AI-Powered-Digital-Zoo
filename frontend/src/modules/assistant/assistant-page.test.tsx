import { render, screen, waitFor } from '@testing-library/react';
import userEvent from '@testing-library/user-event';
import { MemoryRouter } from 'react-router-dom';
import { afterEach, beforeEach, expect, it, vi } from 'vitest';
import { AppProviders } from '@/app/providers';
import { setSession, type User } from '@/modules/auth/session';
import { http } from '@/services/http';
import { AssistantPage } from './assistant-page';

const visitor: User = { id: 'visitor-fixture', email: 'visitor@example.test', displayName: 'Visitor', phone: null, preferredLanguage: 'en', status: 'ACTIVE', roles: ['VISITOR'], permissions: [], directPermissions: [], version: 0 };
const response = { text: 'Elephants eat grass and leaves.', language: 'en', status: 'ANSWERED', sources: [{ id: 'education-one', title: 'Elephant diet', url: '/animals/fixture', excerpt: 'Elephants eat grass and leaves.' }] };
function app() { return render(<AppProviders bootstrapSession={false}><MemoryRouter><AssistantPage /></MemoryRouter></AppProviders>); }
beforeEach(() => {
  setSession({ user: visitor, accessToken: 'fixture-token', expiresAt: Date.now() + 600000 });
  vi.spyOn(http, 'get').mockResolvedValue({ data: { configured: true, indexStatus: 'READY' } });
});
afterEach(() => { vi.restoreAllMocks(); setSession(null); });

it('sends a visitor question and renders actual source links as plain text', async () => {
  const post = vi.spyOn(http, 'post').mockResolvedValue({ data: response });
  app(); await screen.findByRole('button', { name: 'Send question' });
  await userEvent.type(screen.getByLabelText('Your question'), 'What do elephants eat?');
  await userEvent.click(screen.getByRole('button', { name: 'Send question' }));
  expect(await screen.findByText(response.text, { selector: 'p' })).toBeInTheDocument();
  expect(screen.getByRole('link', { name: 'Elephant diet' })).toHaveAttribute('href', '/animals/fixture');
  expect(post).toHaveBeenCalledWith('/api/v1/assistant/chat', { conversationId: expect.any(String), question: 'What do elephants eat?' }, expect.objectContaining({ timeout: 45000 }));
});
it('retains a failed question for retry and clears server context with a new conversation ID', async () => {
  const post = vi.spyOn(http, 'post').mockRejectedValueOnce(new Error('Unavailable')).mockResolvedValue({ data: response });
  const remove = vi.spyOn(http, 'delete').mockResolvedValue({});
  app(); await screen.findByLabelText('Your question');
  await userEvent.type(screen.getByLabelText('Your question'), 'Tell me about elephants.');
  await userEvent.click(screen.getByRole('button', { name: 'Send question' }));
  await userEvent.click(await screen.findByRole('button', { name: 'Retry question' }));
  await screen.findByText(response.text, { selector: 'p' });
  expect(screen.getAllByText('Tell me about elephants.')).toHaveLength(1);
  const firstId = post.mock.calls[0][1] as { conversationId: string };
  expect((post.mock.calls[1][1] as { conversationId: string }).conversationId).toBe(firstId.conversationId);
  await userEvent.click(screen.getByRole('button', { name: 'Clear chat' }));
  await waitFor(() => expect(remove).toHaveBeenCalledWith(`/api/v1/assistant/conversations/${firstId.conversationId}`));
  expect(screen.queryByText(response.text)).not.toBeInTheDocument();
  await userEvent.type(screen.getByLabelText('Your question'), 'A new question');
  await userEvent.click(screen.getByRole('button', { name: 'Send question' }));
  await waitFor(() => expect(post).toHaveBeenCalledTimes(3));
  expect((post.mock.calls[2][1] as { conversationId: string }).conversationId).not.toBe(firstId.conversationId);
});
it('shows missing configuration honestly and keeps sending disabled', async () => {
  vi.mocked(http.get).mockResolvedValue({ data: { configured: false, indexStatus: 'IDLE' } });
  const post = vi.spyOn(http, 'post'); app();
  expect(await screen.findByText(/awaiting provider configuration/)).toBeInTheDocument();
  await userEvent.type(screen.getByLabelText('Your question'), 'Hello');
  expect(screen.getByRole('button', { name: 'Send question' })).toBeDisabled();
  expect(post).not.toHaveBeenCalled();
});
