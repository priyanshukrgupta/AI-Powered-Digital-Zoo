import { useState } from 'react';
import { useQuery, useQueryClient } from '@tanstack/react-query';
import { Button } from '@/components/ui/button';
import { useAuth } from '@/modules/auth/auth-provider';
import { apiError } from '@/modules/auth/session';
import { http } from '@/services/http';
import { ResourcePage } from '@/modules/shared/resource-page';
import { catalog } from './catalog-config';

export function ReferenceCollectionImport() {
  const { session } = useAuth();
  const allowed = session?.user.roles.includes('ADMIN') && ['animal.write', 'species.write', 'enclosure.write', 'map.manage', 'educational.write'].every(permission => session.user.permissions.includes(permission));
  const preview = useQuery({ queryKey: ['reference-collection-preview'], enabled: !!allowed, queryFn: async () => (await http.get<{ animals: { name: string }[]; species: number }>('/api/v1/admin/reference-collection')).data });
  const [busy, setBusy] = useState(false);
  const [notice, setNotice] = useState('');
  const [error, setError] = useState('');
  const cache = useQueryClient();
  if (!allowed) return null;

  return <section className="panel reference-import"><h2>Reference demonstration collection</h2>
    <p>Add the supplied project’s example animals, their species and connected demonstration habitats. New records are labelled as reference demos. Reference photos are included where the animal identity matches.</p>
    {preview.data && <p>{preview.data.animals.map(animal => animal.name).join(' · ')} · Up to {preview.data.species} species</p>}
    {notice && <p role="status" className="success-banner">{notice}</p>}
    {(error || preview.error) && <p role="alert" className="error-banner">{error || apiError(preview.error)}</p>}
    <Button disabled={busy || !preview.data} onClick={async () => {
      if (!window.confirm('Add the reference demonstration animals, species and connected habitats? Reference records already added will be reused.')) return;
      setBusy(true);setError('');
      try {
        const { data } = await http.post<{ createdAnimals: number }>('/api/v1/admin/reference-collection');
        setNotice(data.createdAnimals ? `${data.createdAnimals} reference animals added. Active species are available in the animal form.` : 'The reference collection has already been added.');
        await Promise.all(['records', 'reference', 'public-animals', 'visitor-discovery-animals', 'dashboard'].map(key => cache.invalidateQueries({ queryKey: [key] })));
      } catch (failure) { setError(apiError(failure)); } finally { setBusy(false); }
    }}>{busy ? 'Adding collection…' : 'Add reference demo collection'}</Button>
  </section>;
}

export function SpeciesPage() { return <ResourcePage config={catalog.species}><ReferenceCollectionImport /></ResourcePage>; }
