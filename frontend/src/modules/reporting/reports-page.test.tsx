import { render, screen, waitFor } from '@testing-library/react';
import userEvent from '@testing-library/user-event';
import { MemoryRouter } from 'react-router-dom';
import { afterEach, beforeEach, expect, it, vi } from 'vitest';
import { AxiosError, AxiosHeaders, type AxiosAdapter, type AxiosResponse } from 'axios';
import { Blob as NativeBlob } from 'node:buffer';
import { AppProviders } from '@/app/providers';
import { setSession, type User } from '@/modules/auth/session';
import { http } from '@/services/http';
import { ReportsPage } from './reports-page';

const originalAdapter = http.defaults.adapter;
const originalCreate = Object.getOwnPropertyDescriptor(URL, 'createObjectURL');
const originalRevoke = Object.getOwnPropertyDescriptor(URL, 'revokeObjectURL');
let exportProblem: { status: number; detail: string } | undefined;
const downloaded: Array<{ href: string; filename: string }> = [];
const requests: Array<{ url: string; accept: string }> = [];
const createObjectURL = vi.fn(() => 'blob:report-test');
const revokeObjectURL = vi.fn();

beforeEach(() => {
  exportProblem = undefined; requests.length = 0; downloaded.length = 0;
  createObjectURL.mockClear(); revokeObjectURL.mockClear();
  vi.stubGlobal('Blob', NativeBlob);
  Object.defineProperty(URL, 'createObjectURL', { configurable: true, value: createObjectURL });
  Object.defineProperty(URL, 'revokeObjectURL', { configurable: true, value: revokeObjectURL });
  vi.spyOn(HTMLAnchorElement.prototype, 'click').mockImplementation(function (this: HTMLAnchorElement) {
    downloaded.push({ href: this.href, filename: this.download });
  });
  const user: User = { id: 'report-admin', email: 'report-admin@example.test', displayName: 'Report Admin', phone: null,
    preferredLanguage: 'en', status: 'ACTIVE', roles: ['ADMIN'], permissions: ['reports.read'], directPermissions: [], version: 0 };
  setSession({ user, accessToken: 'fixture-token', expiresAt: Date.now() + 600000 });
  // Exercise the actual Axios default-header merge and interceptors, without a database or network.
  const adapter: AxiosAdapter = async config => {
    const accept = String(config.headers.get('Accept') || '');
    requests.push({ url: config.url || '', accept });
    let data: unknown;
    const response: AxiosResponse = { config, status: 200, statusText: 'OK', headers: new AxiosHeaders(), data: undefined };
    if (config.url?.endsWith('/export')) {
      const problem = exportProblem || (!accept.includes('text/csv')
        ? { status: 406, detail: 'The report download requires a CSV response.' } : undefined);
      if (problem) {
        response.status = problem.status;
        response.data = new NativeBlob([JSON.stringify({ detail: problem.detail })], { type: 'application/problem+json' });
        throw new AxiosError('Report export rejected', AxiosError.ERR_BAD_RESPONSE, config, undefined, response);
      }
      data = new NativeBlob(['\ufeffanimalName,status\r\nJumbo,COMPLETED\r\n'], { type: 'text/csv' });
    } else if (config.url?.endsWith('/types')) {
      data = [{ code: 'feeding', title: 'Feeding activities', dateBasis: 'due_at' }];
    } else {
      data = { title: 'Feeding activities', from: '2026-11-12', to: '2026-11-13', timezone: 'Asia/Kolkata',
        dateBasis: 'o.due_at', generatedAt: '2026-11-13T05:00:00Z',
        data: { items: [{ id: 'feeding-fixture', animalName: 'Jumbo', status: 'COMPLETED' }], page: 0, size: 20, totalElements: 1 } };
    }
    response.data = data; return response;
  };
  http.defaults.adapter = adapter;
});
afterEach(() => {
  http.defaults.adapter = originalAdapter; setSession(null); vi.restoreAllMocks(); vi.unstubAllGlobals();
  if (originalCreate) Object.defineProperty(URL, 'createObjectURL', originalCreate); else Reflect.deleteProperty(URL, 'createObjectURL');
  if (originalRevoke) Object.defineProperty(URL, 'revokeObjectURL', originalRevoke); else Reflect.deleteProperty(URL, 'revokeObjectURL');
});
async function openReport() {
  render(<AppProviders bootstrapSession={false}><MemoryRouter><ReportsPage /></MemoryRouter></AppProviders>);
  await screen.findByText('Jumbo');
}
it('downloads CSV using the CSV media type while normal report requests still accept JSON', async () => {
  await openReport();
  await userEvent.click(screen.getByRole('button', { name: 'Export CSV' }));
  await waitFor(() => expect(downloaded).toHaveLength(1));
  expect(requests.find(request => request.url.endsWith('/export'))?.accept).toContain('text/csv');
  expect(requests.filter(request => !request.url.endsWith('/export')).every(request => request.accept === 'application/json')).toBe(true);
  expect(downloaded[0]).toEqual({ href: 'blob:report-test', filename: expect.stringMatching(/^report-feeding-.*\.csv$/) });
  expect(revokeObjectURL).toHaveBeenCalledWith('blob:report-test');
  expect(screen.queryByRole('alert')).not.toBeInTheDocument();
});
it('shows a server-provided export limit error from a JSON problem returned as a blob', async () => {
  exportProblem = { status: 422, detail: 'Refine the date range to export at most 5000 records' };
  await openReport();
  await userEvent.click(screen.getByRole('button', { name: 'Export CSV' }));
  expect(await screen.findByRole('alert')).toHaveTextContent(exportProblem.detail);
  expect(screen.getByText('Jumbo')).toBeInTheDocument();
  expect(downloaded).toHaveLength(0);
});
it('clears an old export error when the report is run again and permits a successful retry', async () => {
  exportProblem = { status: 503, detail: 'The data service is temporarily unavailable' };
  await openReport();
  await userEvent.click(screen.getByRole('button', { name: 'Export CSV' }));
  await screen.findByRole('alert');
  await userEvent.click(screen.getByRole('button', { name: 'Run report' }));
  expect(screen.queryByRole('alert')).not.toBeInTheDocument();
  exportProblem = undefined;
  await userEvent.click(screen.getByRole('button', { name: 'Export CSV' }));
  await waitFor(() => expect(downloaded).toHaveLength(1));
});
