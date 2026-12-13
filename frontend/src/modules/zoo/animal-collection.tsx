import { useState } from 'react';
import { useQuery } from '@tanstack/react-query';
import { Button } from '@/components/ui/button';
import { http } from '@/services/http';
import { QueryState, type Page } from '@/modules/shared/resource-page';
import { AnimalCard } from './animal-card';

export function AnimalCollection({ endpoint, filters = {}, scoreLabel }: { endpoint: string; filters?: Record<string, string>; scoreLabel?: string }) {
  const [page, setPage] = useState(0);
  const animals = useQuery({
    queryKey: ['animal-collection', endpoint, filters, page],
    queryFn: async () => (await http.get<Page>(endpoint, { params: { ...filters, page, size: 12 } })).data,
    refetchOnWindowFocus: 'always',
  });
  return <>
    <QueryState pending={animals.isPending} error={animals.error} empty={animals.data?.items.length === 0} />
    <div className="animal-grid">{animals.data?.items.map((animal, index) => <div key={animal.id}>
      {scoreLabel && <p className="animal-ranking">#{page * 12 + index + 1} · {String(animal.score ?? 0)} {scoreLabel}{animal.birthDate == null && scoreLabel === 'years' ? ' (estimated)' : ''}</p>}
      <AnimalCard animal={animal} />
    </div>)}</div>
    {animals.data && animals.data.totalElements > 12 && <div className="pagination">
      <Button variant="outline" disabled={page === 0} onClick={() => setPage(value => value - 1)}>Previous</Button>
      <span>Page {page + 1}</span>
      <Button variant="outline" disabled={(page + 1) * 12 >= animals.data.totalElements} onClick={() => setPage(value => value + 1)}>Next</Button>
    </div>}
  </>;
}
