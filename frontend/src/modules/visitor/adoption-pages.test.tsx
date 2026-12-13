import { render, screen, waitFor } from '@testing-library/react';
import userEvent from '@testing-library/user-event';
import { MemoryRouter } from 'react-router-dom';
import { afterEach, beforeEach, expect, it, vi } from 'vitest';
import { AppProviders } from '@/app/providers';
import { setSession, type User } from '@/modules/auth/session';
import { http } from '@/services/http';
import { AnimalVisitorActions, MyAdoptionsPage } from './adoption-pages';
import { ReferenceCollectionImport } from '@/modules/zoo/reference-collection';

const visitor: User = { id: 'visitor-fixture', email: 'visitor@example.test', displayName: 'Visitor Fixture', phone: null, preferredLanguage: 'en', status: 'ACTIVE', roles: ['VISITOR'], permissions: [], directPermissions: [], version: 0 };
function app(component: React.ReactNode) { return render(<AppProviders bootstrapSession={false}><MemoryRouter>{component}</MemoryRouter></AppProviders>); }
beforeEach(() => { setSession({ user: visitor, accessToken: 'fixture-token', expiresAt: Date.now() + 600000 });vi.spyOn(http, 'put').mockResolvedValue({ data: {} }); });
afterEach(() => { vi.restoreAllMocks();setSession(null); });

it('reuses the same adoption operation key when retrying an unchanged failed request', async () => {
  vi.spyOn(http, 'get').mockResolvedValue({ data: { favourite: false } });
  const post = vi.spyOn(http, 'post').mockRejectedValueOnce(new Error('Connection interrupted')).mockResolvedValueOnce({ data: { id: 'adoption-fixture' } });
  app(<AnimalVisitorActions animalId="animal-fixture" />);
  await userEvent.click(screen.getByRole('button', { name: 'Request symbolic adoption' }));
  await userEvent.click(screen.getByRole('button', { name: 'Submit adoption request' }));
  expect(await screen.findByRole('alert')).toBeInTheDocument();
  await userEvent.click(screen.getByRole('button', { name: 'Submit adoption request' }));
  expect(await screen.findByRole('status')).toHaveTextContent('awaiting Admin review');
  expect(post).toHaveBeenCalledTimes(2);
  expect(post.mock.calls[0][2]?.headers?.['Idempotency-Key']).toEqual(post.mock.calls[1][2]?.headers?.['Idempotency-Key']);
  expect(post.mock.calls[0][1]).toEqual({ animalId: 'animal-fixture', durationMonths: 12, supportAmount: 0, notes: '' });
});

it('shows certificate access for approved adoptions and actual recorded payment separately', async () => {
  vi.spyOn(http, 'get').mockResolvedValue({ data: { items: [{ id: 'adoption-fixture', animalId: 'animal-fixture', animalName: 'Fixture lion', speciesName: 'Lion', status: 'ACTIVE', supportAmount: 500, currency: 'INR', netCollected: 0, durationMonths: 12, version: 1 }], totalElements: 1 } });
  app(<MyAdoptionsPage />);
  expect(await screen.findByRole('link', { name: 'View certificate' })).toHaveAttribute('href', '/visitor/adoptions/adoption-fixture/certificate');
  expect(screen.getByText(/Actual net payment/)).toHaveTextContent('0.00');
});

it('keeps reference collection import restricted to capable Admins and confirms before importing', async () => {
  setSession({ user: { ...visitor, roles: ['ADMIN'], permissions: ['animal.write', 'species.write', 'enclosure.write', 'map.manage', 'educational.write'] }, accessToken: 'fixture-token', expiresAt: Date.now() + 600000 });
  vi.spyOn(http, 'get').mockResolvedValue({ data: { animals: [{ name: 'Simba' }], species: 5 } });
  vi.spyOn(window, 'confirm').mockReturnValue(true);const post = vi.spyOn(http, 'post').mockResolvedValue({ data: { createdAnimals: 6 } });
  app(<ReferenceCollectionImport />);
  await screen.findByText(/Simba/);await userEvent.click(screen.getByRole('button', { name: 'Add reference demo collection' }));
  await waitFor(() => expect(post).toHaveBeenCalledWith('/api/v1/admin/reference-collection'));
  expect(await screen.findByRole('status')).toHaveTextContent('Active species are available');
});

it('does not present the import action to visitors', () => {
  const get = vi.spyOn(http, 'get');app(<ReferenceCollectionImport />);
  expect(screen.queryByRole('button', { name: 'Add reference demo collection' })).not.toBeInTheDocument();expect(get).not.toHaveBeenCalled();
});
