import { afterEach, describe, expect, it, vi } from 'vitest';
import { http } from './http';
import { getHealth, getPlatform } from './platform';

afterEach(() => vi.restoreAllMocks());

describe('backend response validation', () => {
  it('rejects an invalid platform response rather than inventing metadata', async () => {
    vi.spyOn(http, 'get').mockResolvedValue({ data: { name: 'unexpected' } });
    await expect(getPlatform()).rejects.toThrow();
  });

  it('rejects an unexpected health payload', async () => {
    vi.spyOn(http, 'get').mockResolvedValue({ data: { status: 'pretend-success' } });
    await expect(getHealth('mysql')).rejects.toThrow();
  });
});
