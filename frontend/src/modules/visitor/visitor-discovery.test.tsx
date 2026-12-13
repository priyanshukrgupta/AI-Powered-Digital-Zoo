import { render, screen } from '@testing-library/react';
import { MemoryRouter } from 'react-router-dom';
import { afterEach, beforeEach, expect, it, vi } from 'vitest';
import { AppProviders } from '@/app/providers';
import { DashboardPage } from '@/modules/auth/account-pages';
import { DashboardPanels } from '@/modules/reporting/dashboard-panels';
import { setSession, type User } from '@/modules/auth/session';
import { http } from '@/services/http';

const visitor: User = { id: 'visitor-fixture', email: 'visitor@example.test', displayName: 'Visitor Fixture', phone: null, preferredLanguage: 'en', status: 'ACTIVE', roles: ['VISITOR'], permissions: ['booking.create'], directPermissions: [], version: 0 };
const animal = { id: 'animal-fixture', name: 'Reference lion', commonName: 'Lion', scientificName: 'Panthera leo', category: 'MAMMAL', isDemo: true };
const activity = { id: 'audit-fixture', action: 'LOGIN', occurredAt: '2026-11-09T10:00:00Z' };
function session(user = visitor) { setSession({ user, accessToken: 'fixture-token', expiresAt: Date.now() + 600000 }); }
function app(component: React.ReactNode) { return render(<AppProviders bootstrapSession={false}><MemoryRouter>{component}</MemoryRouter></AppProviders>); }
beforeEach(() => session());
afterEach(() => { vi.restoreAllMocks();setSession(null); });

it('puts wildlife discovery, reference photos and existing visitor routes on the dashboard', async () => {
  vi.spyOn(http, 'get').mockImplementation(async url => ({ data: url === '/api/v1/dashboards/visitor' ? { role: 'VISITOR', profile: visitor, metrics: { upcomingBookings: 0 }, activities: [activity] } : url === '/api/v1/animals' ? { items: [animal], totalElements: 1 } : url.includes('/images') ? [{ id: 'reference-lion', url: '/api/v1/discovery/reference-media/lion', altText: 'Published reference lion photo' }] : { items: [], totalElements: 0 } }));
  app(<DashboardPage role="visitor" />);
  expect(await screen.findByRole('heading', { name: 'Explore your zoo.' })).toBeInTheDocument();
  expect(await screen.findByRole('img', { name: 'Published reference lion photo' })).toHaveAttribute('src', '/api/v1/discovery/reference-media/lion');
  expect(screen.getByRole('img', { name: 'A green parrot perched on a branch' })).toHaveAttribute('src', '/reference/parrot.webp');
  expect(screen.getByRole('link', { name: 'View all animals' })).toHaveAttribute('href', '/animals');
  expect(screen.getByRole('link', { name: 'Origin world map' })).toHaveAttribute('href', '/explore/origins');
  expect(screen.getByRole('link', { name: 'My adoptions' })).toHaveAttribute('href', '/visitor/adoptions');
  expect(screen.queryByText('LOGIN')).not.toBeInTheDocument();
});

it.each(['VISITOR', 'STAFF'])('hides audit activity from a %s even if a stale response includes it', role => {
  session({ ...visitor, roles: [role], permissions: ['audit.read'] });
  vi.spyOn(http, 'get').mockResolvedValue({ data: { items: [], totalElements: 0 } });
  app(<DashboardPanels data={{ activities: [activity] }} />);
  expect(screen.queryByRole('heading', { name: 'Recent activity' })).not.toBeInTheDocument();
  expect(screen.queryByText('LOGIN')).not.toBeInTheDocument();
});

it('keeps the audit activity panel available to authorized Admins', () => {
  session({ ...visitor, roles: ['ADMIN'], permissions: ['audit.read'] });
  vi.spyOn(http, 'get').mockResolvedValue({ data: { items: [], totalElements: 0 } });
  app(<DashboardPanels data={{ activities: [activity] }} />);
  expect(screen.getByRole('heading', { name: 'Recent activity' })).toBeInTheDocument();
  expect(screen.getByText('LOGIN')).toBeInTheDocument();
});

it('keeps exploration available when the operational animal register is empty', async () => {
  vi.spyOn(http, 'get').mockImplementation(async url => ({ data: url === '/api/v1/dashboards/visitor' ? { role: 'VISITOR', profile: visitor } : { items: [], totalElements: 0 } }));
  app(<DashboardPage role="visitor" />);
  expect(await screen.findByText(/The zoo team is preparing the animal collection/)).toBeInTheDocument();
  expect(screen.getByRole('link', { name: 'Habitat videos' })).toHaveAttribute('href', '/explore/videos');
  expect(screen.getByRole('link', { name: 'Animal birthdays' })).toHaveAttribute('href', '/explore/birthdays');
});
