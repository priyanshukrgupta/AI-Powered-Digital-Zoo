import { fireEvent, render, screen, waitFor } from '@testing-library/react';
import userEvent from '@testing-library/user-event';
import { MemoryRouter } from 'react-router-dom';
import { afterEach, beforeEach, expect, it, vi } from 'vitest';
import { AppProviders } from '@/app/providers';
import { setSession, type User } from '@/modules/auth/session';
import { http } from '@/services/http';
import { MapPositionEditor } from './map-editor';

const admin: User = { id: 'admin-fixture', email: 'admin@example.test', displayName: 'Admin Fixture', phone: null, preferredLanguage: 'en', status: 'ACTIVE', roles: ['ADMIN'], permissions: ['map.manage'], directPermissions: [], version: 0 };
const landmark = { id: 'landmark-fixture', code: 'FIXTURE', name: 'Lion habitat', kind: 'ENCLOSURE', x: 30, y: 40, description: 'Fixture habitat', accessible: true, active: true, version: 7 };
function app() { return render(<AppProviders bootstrapSession={false}><MemoryRouter><MapPositionEditor /></MemoryRouter></AppProviders>); }
beforeEach(() => { setSession({ user: admin, accessToken: 'fixture-token', expiresAt: Date.now() + 600000 }); });
afterEach(() => { vi.restoreAllMocks();setSession(null); });

it('previews keyboard movement and saves only accepted fields with the original version', async () => {
  let saved = false;
  vi.spyOn(http, 'get').mockImplementation(async () => ({ data: [{ ...landmark, x: saved ? 31 : 30, version: saved ? 8 : 7 }] }));
  const put = vi.spyOn(http, 'put').mockImplementation(async () => { saved = true;return { data: { ...landmark, x: 31, version: 8 } }; });
  app();
  const marker = await screen.findByRole('button', { name: 'Position Lion habitat' });
  fireEvent.keyDown(marker, { key: 'Enter' });fireEvent.keyDown(marker, { key: 'ArrowRight' });
  expect(screen.getByLabelText('Horizontal coordinate')).toHaveValue(31);
  expect(put).not.toHaveBeenCalled();
  await userEvent.click(screen.getByRole('button', { name: 'Save landmark position' }));
  await waitFor(() => expect(put).toHaveBeenCalledWith('/api/v1/map/locations/landmark-fixture', {
    code: landmark.code,
    name: landmark.name,
    kind: landmark.kind,
    x: 31,
    y: landmark.y,
    description: landmark.description,
    accessible: landmark.accessible,
    active: landmark.active,
    version: landmark.version,
  }));
  expect(await screen.findByRole('status')).toHaveTextContent('Landmark position saved');
});

it('retains an unsaved position on a rejected save and can discard it', async () => {
  vi.spyOn(http, 'get').mockResolvedValue({ data: [landmark] });
  vi.spyOn(http, 'put').mockRejectedValue(new Error('Version conflict'));
  app();await screen.findByRole('button', { name: 'Position Lion habitat' });
  await userEvent.selectOptions(screen.getByLabelText('Landmark to position'), landmark.id);
  fireEvent.change(screen.getByLabelText('Vertical coordinate'), { target: { value: '55' } });
  await userEvent.click(screen.getByRole('button', { name: 'Save landmark position' }));
  expect(await screen.findByRole('alert')).toBeInTheDocument();
  expect(screen.getByLabelText('Vertical coordinate')).toHaveValue(55);
  await userEvent.click(screen.getByRole('button', { name: 'Discard & reload' }));
  expect(screen.queryByLabelText('Vertical coordinate')).not.toBeInTheDocument();
});

it('does not fetch or expose editing to visitors', () => {
  setSession({ user: { ...admin, roles: ['VISITOR'], permissions: [] }, accessToken: 'fixture-token', expiresAt: Date.now() + 600000 });
  const get = vi.spyOn(http, 'get');app();
  expect(screen.queryByRole('heading', { name: 'Arrange the zoo map' })).not.toBeInTheDocument();expect(get).not.toHaveBeenCalled();
});
