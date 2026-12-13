import { act, render, screen, waitFor } from '@testing-library/react';
import userEvent from '@testing-library/user-event';
import { MemoryRouter } from 'react-router-dom';
import { focusManager } from '@tanstack/react-query';
import { afterEach, expect, it, vi } from 'vitest';
import { AppProviders } from '@/app/providers';
import { http } from '@/services/http';
import { animalFields } from '@/modules/zoo/catalog-config';
import { RecordForm } from './resource-page';

const fields = animalFields.slice(0, 3);
const emptyPage = { items: [], totalElements: 0, size: 100 };
const speciesPage = { items: [{ id: 'fixture-species', commonName: 'Fixture species' }], totalElements: 1, size: 100 };

function form(onSubmit = vi.fn().mockResolvedValue(undefined)) {
  return render(<AppProviders bootstrapSession={false}><MemoryRouter><RecordForm fields={fields} onSubmit={onSubmit} /></MemoryRouter></AppProviders>);
}

afterEach(() => { vi.restoreAllMocks(); focusManager.setFocused(undefined); });

it('explains an empty species list and opens the species register in a separate tab', async () => {
  vi.spyOn(http, 'get').mockResolvedValue({ data: emptyPage });
  form();
  expect(await screen.findByText(/No active species are available/)).toBeInTheDocument();
  const link = screen.getByRole('link', { name: 'Open Species in a new tab' });
  expect(link).toHaveAttribute('href', '/workspace/species');
  expect(link).toHaveAttribute('target', '_blank');
  expect(screen.getAllByRole('option')).toHaveLength(1);
});

it('loads newly created species on returning to the form while retaining entered animal details', async () => {
  const get = vi.spyOn(http, 'get').mockResolvedValueOnce({ data: emptyPage }).mockResolvedValue({ data: speciesPage });
  const submit = vi.fn().mockResolvedValue(undefined);
  form(submit);
  await screen.findByText(/No active species are available/);
  await userEvent.type(screen.getByRole('textbox', { name: 'Animal code' }), 'A1');
  await userEvent.type(screen.getByRole('textbox', { name: 'Animal name' }), 'Fixture animal');
  await act(async () => { focusManager.setFocused(false); focusManager.setFocused(true); });
  expect(await screen.findByRole('option', { name: 'Fixture species' })).toBeInTheDocument();
  expect(get).toHaveBeenCalledTimes(2);
  expect(screen.getByRole('textbox', { name: 'Animal code' })).toHaveValue('A1');
  expect(screen.getByRole('textbox', { name: 'Animal name' })).toHaveValue('Fixture animal');
  await userEvent.selectOptions(screen.getByRole('combobox'), 'fixture-species');
  await userEvent.click(screen.getByRole('button', { name: 'Save record' }));
  await waitFor(() => expect(submit).toHaveBeenCalledWith({ animalCode: 'A1', name: 'Fixture animal', speciesId: 'fixture-species' }));
  expect(screen.queryByText(/No active species are available/)).not.toBeInTheDocument();
});

it('keeps request failures visible separately from a successfully empty species list', async () => {
  vi.spyOn(http, 'get').mockRejectedValue(new Error('Species request failed'));
  form();
  expect(await screen.findByRole('alert')).toBeInTheDocument();
  expect(screen.queryByText(/No active species are available/)).not.toBeInTheDocument();
});

it('shows loading before the species response is known', () => {
  vi.spyOn(http, 'get').mockImplementation(() => new Promise(() => {}));
  form();
  expect(screen.getByRole('status')).toHaveTextContent('Loading records');
  expect(screen.queryByText(/No active species are available/)).not.toBeInTheDocument();
});
