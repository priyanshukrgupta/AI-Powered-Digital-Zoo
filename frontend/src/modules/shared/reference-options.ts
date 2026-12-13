import { http } from '@/services/http';

interface ReferencePage<T> { items: T[]; totalElements: number; size: number }

/** Read every bounded page; never present a failed partial list as complete. */
export async function loadReferenceOptions<T>(source: string): Promise<T[]> {
  const [path, query = ''] = source.split('?', 2);
  const filters = Object.fromEntries(new URLSearchParams(query));
  const rows: T[] = [];
  for (let page = 0; page < 100; page++) {
    const { data } = await http.get<T[] | ReferencePage<T>>(path, { params: { ...filters, size: 100, page } });
    if (Array.isArray(data)) return data;
    if (!Array.isArray(data.items) || !Number.isSafeInteger(data.totalElements) || data.totalElements > 10000) {
      throw new Error('The choice list is too large or invalid. Narrow the available records before continuing.');
    }
    rows.push(...data.items);
    if (rows.length >= data.totalElements) return rows;
    if (!data.items.length || !Number.isSafeInteger(data.size) || data.size < 1) break;
  }
  throw new Error('The complete choice list could not be loaded. Refresh before selecting a record.');
}
