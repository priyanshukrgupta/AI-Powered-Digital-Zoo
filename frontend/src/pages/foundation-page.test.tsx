import { render, screen, waitFor } from '@testing-library/react';
import userEvent from '@testing-library/user-event';
import { MemoryRouter } from 'react-router-dom';
import { beforeEach, describe, expect, it, vi } from 'vitest';
import { AppProviders } from '@/app/providers';
import { AppRoutes } from '@/routes/app-routes';
import { getHealth, getPlatform } from '@/services/platform';

vi.mock('@/services/platform', () => ({ getPlatform: vi.fn(), getHealth: vi.fn() }));
const platform = { name: 'Digital Zoo Platform', version: '0.1.0', phase: 'PHASE_2_FOUNDATION' as const, authenticationImplemented: false as const };

function renderApp(path = '/system') {
  return render(<AppProviders bootstrapSession={false}><MemoryRouter initialEntries={[path]}><AppRoutes /></MemoryRouter></AppProviders>);
}

describe('foundation connectivity', () => {
  beforeEach(() => {
    vi.mocked(getPlatform).mockResolvedValue(platform);
    vi.mocked(getHealth).mockResolvedValue({ status: 'UP' });
  });

  it('shows checking until backend requests actually resolve', () => {
    vi.mocked(getPlatform).mockReturnValue(new Promise(() => {}));
    vi.mocked(getHealth).mockReturnValue(new Promise(() => {}));
    renderApp();
    expect(screen.getAllByText('Checking')).toHaveLength(3);
    expect(screen.queryByText('Connected')).not.toBeInTheDocument();
    expect(screen.getByRole('button', { name: 'Checking services' })).toBeDisabled();
  });

  it('reports healthy services only after each backend response succeeds', async () => {
    renderApp();
    expect(await screen.findByText('All foundation services responded successfully.')).toBeInTheDocument();
    expect(screen.getAllByText('Connected')).toHaveLength(3);
    expect(screen.getByText('Digital Zoo Platform · v0.1.0')).toBeInTheDocument();
    expect(getHealth).toHaveBeenCalledWith('mysql', expect.any(AbortSignal));
    expect(getHealth).toHaveBeenCalledWith('mongodb', expect.any(AbortSignal));
  });

  it('shows unavailable instead of success when the backend cannot be reached', async () => {
    vi.mocked(getPlatform).mockRejectedValue(new Error('network failed'));
    vi.mocked(getHealth).mockRejectedValue(new Error('network failed'));
    renderApp();
    expect(await screen.findAllByText('Unavailable')).toHaveLength(3);
    expect(screen.queryByText('All foundation services responded successfully.')).not.toBeInTheDocument();
  });

  it('does not label a DOWN database healthy and lets the user recheck', async () => {
    vi.mocked(getHealth).mockImplementation(async (component) => ({ status: component === 'mongodb' ? 'DOWN' : 'UP' }));
    renderApp();
    expect(await screen.findByText('Unavailable')).toBeInTheDocument();
    vi.mocked(getHealth).mockResolvedValue({ status: 'UP' });
    await userEvent.click(screen.getByRole('button', { name: 'Check again' }));
    await waitFor(() => expect(screen.getAllByText('Connected')).toHaveLength(3));
  });

  it('removes the all-healthy message if a later database refresh fails', async () => {
    renderApp();
    expect(await screen.findByText('All foundation services responded successfully.')).toBeInTheDocument();
    vi.mocked(getHealth).mockRejectedValue(new Error('connection lost'));
    await userEvent.click(screen.getByRole('button', { name: 'Check again' }));
    await waitFor(() => expect(screen.getAllByText('Unavailable')).toHaveLength(2));
    expect(screen.queryByText('All foundation services responded successfully.')).not.toBeInTheDocument();
    expect(screen.queryByText('The backend reports a healthy connection.')).not.toBeInTheDocument();
  });

  it('provides an accessible recovery route for an unknown URL', () => {
    renderApp('/not-a-page');
    expect(screen.getByRole('heading', { name: 'This path is still unexplored.' })).toBeInTheDocument();
    expect(screen.getByRole('link', { name: 'Return to foundation' })).toHaveAttribute('href', '/');
  });
});
