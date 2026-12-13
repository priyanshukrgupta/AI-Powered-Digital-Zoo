import { afterEach, expect, it, vi } from 'vitest';
import { http } from '@/services/http';
import { loadReferenceOptions } from './reference-options';

afterEach(() => vi.restoreAllMocks());

it('includes a selectable record after the first page while retaining endpoint filters', async () => {
  const first = Array.from({ length: 100 }, (_, index) => ({ id: String(index) }));
  const get = vi.spyOn(http, 'get')
    .mockResolvedValueOnce({ data: { items: first, totalElements: 101, size: 100 } })
    .mockResolvedValueOnce({ data: { items: [{ id: 'last-eligible-record' }], totalElements: 101, size: 100 } });
  const rows = await loadReferenceOptions<{ id: string }>('/api/v1/inventory/items?kind=FOOD&size=20');
  expect(rows).toHaveLength(101);
  expect(rows.at(-1)?.id).toBe('last-eligible-record');
  expect(get).toHaveBeenLastCalledWith('/api/v1/inventory/items', { params: { kind: 'FOOD', size: 100, page: 1 } });
});

it('rejects the whole list when a later page fails', async () => {
  vi.spyOn(http, 'get')
    .mockResolvedValueOnce({ data: { items: [{ id: 'first' }], totalElements: 2, size: 1 } })
    .mockRejectedValueOnce(new Error('Second page unavailable'));
  await expect(loadReferenceOptions('/api/v1/species')).rejects.toThrow('Second page unavailable');
});

it('supports an unpaged eligible-record endpoint without requesting additional pages', async () => {
  const get = vi.spyOn(http, 'get').mockResolvedValue({ data: [{ id: 'eligible-vet' }] });
  expect(await loadReferenceOptions('/api/v1/staff/eligible?designation=VETERINARIAN')).toEqual([{ id: 'eligible-vet' }]);
  expect(get).toHaveBeenCalledTimes(1);
});
