import { render, screen, waitFor } from '@testing-library/react';
import userEvent from '@testing-library/user-event';
import { MemoryRouter } from 'react-router-dom';
import { afterEach, beforeEach, expect, it, vi } from 'vitest';
import { AppProviders } from '@/app/providers';
import { setSession } from '@/modules/auth/session';
import { http } from '@/services/http';
import { AnimalLeaderboardPage, AnimalVideos, BirthdaysPage, HabitatVideosPage, OriginMapPage, QrGalleryPage } from './discovery-pages';

const animal = { id: 'lion-fixture', name: 'Simba fixture', commonName: 'Lion', category: 'MAMMAL', scientificName: 'Panthera leo', isDemo: true, score: 3 };
function app(component: React.ReactNode) { return render(<AppProviders bootstrapSession={false}><MemoryRouter>{component}</MemoryRouter></AppProviders>); }
beforeEach(() => setSession(null));
afterEach(() => { vi.restoreAllMocks();vi.unstubAllGlobals(); });

it('filters actual rankings and shows their recorded counts', async () => {
  const get = vi.spyOn(http, 'get').mockImplementation(async url => ({ data: url.includes('/images') ? [] : { items: [animal], totalElements: 1 } }));
  app(<AnimalLeaderboardPage />);
  expect(await screen.findByText('#1 · 3 favourites')).toBeInTheDocument();
  await userEvent.selectOptions(screen.getByLabelText('Rank by'), 'visits');
  expect(await screen.findByText('#1 · 3 daily profile visits')).toBeInTheDocument();
  expect(get).toHaveBeenCalledWith('/api/v1/discovery/leaderboard', { params: { ranking: 'visits', page: 0, size: 12 } });
});

it('explains missing exact birthdays and changes the requested lookahead', async () => {
  const get = vi.spyOn(http, 'get').mockResolvedValue({ data: [] });
  app(<BirthdaysPage />);
  expect(await screen.findByText(/no exact birthdays published/)).toBeInTheDocument();
  await userEvent.selectOptions(screen.getByLabelText('Look ahead'), '366');
  await waitFor(() => expect(get).toHaveBeenCalledWith('/api/v1/discovery/birthdays', { params: { days: '366' } }));
});

it('publishes QR links for recorded animals and pages the gallery', async () => {
  const get = vi.spyOn(http, 'get').mockResolvedValue({ data: { items: [animal], totalElements: 13 } });
  app(<QrGalleryPage />);
  expect(await screen.findByRole('img', { name: 'QR code for Simba fixture' })).toHaveAttribute('src', '/api/v1/animals/lion-fixture/qr');
  expect(screen.getByRole('link', { name: 'Animal story' })).toHaveAttribute('href', '/animals/lion-fixture');
  await userEvent.click(screen.getByRole('button', { name: 'Next' }));
  await waitFor(() => expect(get).toHaveBeenCalledWith('/api/v1/animals', { params: { search: '', page: 1, size: 12 } }));
});

it('loads the local map and drills into the selected recorded country', async () => {
  vi.stubGlobal('fetch', vi.fn().mockResolvedValue({ ok: true, json: async () => ({ features: [] }) }));
  const get = vi.spyOn(http, 'get').mockImplementation(async url => ({ data: url === '/api/v1/discovery/origins' ? [{ country: 'India', animals: 1, latitude: 20, longitude: 78 }] : url.includes('/images') ? [] : { items: [animal], totalElements: 1 } }));
  app(<OriginMapPage />);
  await userEvent.click(await screen.findByRole('button', { name: 'Explore India, 1 animals' }));
  expect(await screen.findByRole('heading', { name: 'Animals from India' })).toBeInTheDocument();
  await waitFor(() => expect(get).toHaveBeenCalledWith('/api/v1/discovery/origins/India/animals', { params: { page: 0, size: 12 } }));
});

it('loads videos by the actual habitat and pages animal placements', async () => {
  const get = vi.spyOn(http, 'get').mockImplementation(async url => ({ data: url === '/api/v1/discovery/zones' ? [{ id: 'habitat-fixture', name: 'Savannah', animals: 13 }] : url.includes('/videos') ? [] : { items: [animal], totalElements: 13 } }));
  app(<HabitatVideosPage />);
  expect(await screen.findByText(/has not published a video/)).toBeInTheDocument();
  await userEvent.click(screen.getByRole('button', { name: 'Next' }));
  await waitFor(() => expect(get).toHaveBeenCalledWith('/api/v1/discovery/zones/habitat-fixture/animals', { params: { page: 1, size: 12 } }));
});

it('offers explicit video controls with deferred loading and no autoplay', async () => {
  vi.spyOn(http, 'get').mockResolvedValue({ data: [{ id: 'video-fixture', title: 'Lion habitat recording' }] });
  app(<AnimalVideos animalId="lion-fixture" />);
  const video = await screen.findByLabelText('Lion habitat recording');
  expect(video).toHaveAttribute('controls');expect(video).toHaveAttribute('preload', 'none');
  expect(video).toHaveAttribute('src', '/api/v1/videos/video-fixture/stream');expect(video).not.toHaveAttribute('autoplay');
});
