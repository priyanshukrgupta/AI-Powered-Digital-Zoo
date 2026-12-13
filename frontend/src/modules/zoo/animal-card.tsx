import { useState } from 'react';
import { useQuery } from '@tanstack/react-query';
import { Link } from 'react-router-dom';
import { ArrowUpRight, MapPin, PawPrint } from 'lucide-react';
import { http } from '@/services/http';
import type { Row } from '@/modules/shared/resource-page';

interface AnimalImage { id: string; altText: string; url?: string }

export function AnimalCard({ animal }: { animal: Row }) {
  const [failedImage, setFailedImage] = useState<string | null>(null);
  const images = useQuery({
    queryKey: ['images', animal.id],
    queryFn: async () => (await http.get<AnimalImage[]>(`/api/v1/animals/${animal.id}/images`)).data,
    staleTime: 60_000,
  });
  const photo = images.data?.[0];

  return <Link className="animal-card" to={`/animals/${animal.id}`}>
    <div className="animal-card-art">
      {photo && failedImage !== photo.id
        ? <img src={photo.url || `/api/v1/files/${encodeURIComponent(photo.id)}`} alt={photo.altText || String(animal.name)} loading="lazy" decoding="async" onError={() => setFailedImage(photo.id)} />
        : <><PawPrint size={66} strokeWidth={1} aria-hidden="true" /><small className="animal-photo-status">{images.isPending ? 'Loading photo' : 'Photo coming soon'}</small></>}
      <span>{String(animal.category || '').replaceAll('_', ' ')}</span>
    </div>
    <div className="animal-card-body">
      <span className="eyebrow">{String(animal.commonName || '')}</span>
      {animal.isDemo === true && <small className="badge">Reference demo animal</small>}
      <h2>{String(animal.name)} <ArrowUpRight size={20} aria-hidden="true" /></h2>
      <p><i>{String(animal.scientificName || '')}</i></p>
      <small><MapPin size={14} aria-hidden="true" />{String(animal.enclosureName || 'Explore this animal’s story')}</small>
    </div>
  </Link>;
}
