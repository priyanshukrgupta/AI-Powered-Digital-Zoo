import { render, screen, waitFor } from '@testing-library/react';
import userEvent from '@testing-library/user-event';
import { MemoryRouter } from 'react-router-dom';
import { afterEach, beforeEach, expect, it, vi } from 'vitest';
import { QueryClient, QueryClientProvider } from '@tanstack/react-query';
import { AuthProvider } from '@/modules/auth/auth-provider';
import { setSession } from '@/modules/auth/session';
import { http } from '@/services/http';
import { AnimalDirectoryPage } from './animal-pages';
function app() { return render(<QueryClientProvider client={new QueryClient({ defaultOptions: { queries: { retry: false } } })}><AuthProvider bootstrap={false}><MemoryRouter><AnimalDirectoryPage /></MemoryRouter></AuthProvider></QueryClientProvider>); }
beforeEach(() => setSession(null)); afterEach(() => vi.restoreAllMocks());
it('shows loading without inventing animal records', () => { vi.spyOn(http, 'get').mockReturnValue(new Promise(() => {})); app(); expect(screen.getByRole('status')).toHaveTextContent('Loading records'); expect(screen.queryByRole('link', { name: /Fixture lion/ })).not.toBeInTheDocument(); });
it('renders API animal links and sends category filters', async () => {
 const get = vi.spyOn(http, 'get').mockResolvedValue({ data: { items: [{ id: 'animal-one', name: 'Fixture lion', commonName: 'Lion', scientificName: 'Panthera leo', category: 'MAMMAL', enclosureName: 'Savanna' }], totalElements: 1 } }); app();
 expect(await screen.findByRole('link', { name: /Fixture lion/ })).toHaveAttribute('href', '/animals/animal-one'); await userEvent.selectOptions(screen.getByRole('combobox', { name: 'Animal category' }), 'BIRD');
 await waitFor(() => expect(get).toHaveBeenLastCalledWith('/api/v1/animals', { params: { page: 0, size: 12, search: '', category: 'BIRD' } }));
});
it('keeps API errors visible instead of displaying an empty success state', async () => { vi.spyOn(http, 'get').mockRejectedValue(new Error('Unavailable')); app(); expect(await screen.findByRole('alert')).toBeInTheDocument(); expect(screen.queryByText('No records yet')).not.toBeInTheDocument(); });
