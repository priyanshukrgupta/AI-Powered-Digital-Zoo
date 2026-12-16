import { useQuery } from '@tanstack/react-query';
import { Link } from 'react-router-dom';
import { Button } from '@/components/ui/button';
import { http } from '@/services/http';

interface GeneralInformation {
  status: 'AVAILABLE' | 'STALE' | 'UNAVAILABLE'; title: string; text: string; message: string;
  sourceName: string; sourceUrl: string; license: string; licenseUrl: string; attribution: string;
  retrievedAt: string | null; revisionId: number; revisionAt: string | null; cached: boolean;
}
interface ZooAnimal { id: string; name: string; commonName: string; scientificName: string; enclosureName: string | null; locationId: string | null; locationName: string | null }
interface ZooInformation {
  status: 'AVAILABLE' | 'NO_MATCHES' | 'UNAVAILABLE'; message: string;
  species: { id: string; commonName: string; scientificName: string }[]; animals: ZooAnimal[];
  educationStatus: 'AVAILABLE' | 'NOT_PUBLISHED' | 'NOT_APPLICABLE' | 'UNAVAILABLE';
  education: { animalId: string; title: string; description: string }[];
}
function date(value: string | null) { return value ? new Date(value).toLocaleString() : ''; }

/** Mounted only for an accepted category. Each independent request can succeed/fail on its own. */
export function IdentificationInformation({ category, accountId }: { category: string; accountId: string }) {
  const general = useQuery({ queryKey: ['identification-general', accountId, category], retry: false, staleTime: 60000, refetchOnWindowFocus: false,
    queryFn: async ({ signal }) => (await http.get<GeneralInformation>(`/api/v1/identification/general/${category}`, { signal, timeout: 5000 })).data });
  const zoo = useQuery({ queryKey: ['identification-zoo', accountId, category], retry: false,
    queryFn: async ({ signal }) => (await http.get<ZooInformation>(`/api/v1/identification/zoo/${category}`, { signal })).data });
  const description = general.data;
  const catalogue = zoo.data;
  return <div className="identification-information">
    <section className="panel" aria-labelledby="identification-general-heading"><h2 id="identification-general-heading">About this animal</h2>
      <p>General reference information for the predicted category.</p>
      {general.isPending && <p role="status">Loading sourced general information…</p>}
      {(general.error || description?.status === 'UNAVAILABLE') && <div role="status"><p>General information temporarily unavailable.</p><Button variant="outline" disabled={general.isFetching} onClick={() => void general.refetch()}>Retry general information</Button></div>}
      {description && description.status !== 'UNAVAILABLE' && <>
        {description.status === 'STALE' && <p role="status" className="assistance-note">Previously cached description. Live information is temporarily unavailable or being refreshed.</p>}
        <h3>{description.title}</h3><p className="preserve-lines">{description.text}</p>
        <p><a href={description.sourceUrl} target="_blank" rel="noopener noreferrer">Source: {description.sourceName}</a> · <a href={description.licenseUrl} target="_blank" rel="noopener noreferrer">{description.license}</a></p>
        <small>{description.attribution} Retrieved {date(description.retrievedAt)}.{description.revisionId > 0 && <> Article revision {description.revisionId}{description.revisionAt && <> · Updated {date(description.revisionAt)}</>}.</>}</small>
        {description.status === 'STALE' && <div className="form-actions"><Button variant="outline" disabled={general.isFetching} onClick={() => void general.refetch()}>Retry general information</Button></div>}
      </>}
    </section>
    <section className="panel" aria-labelledby="identification-zoo-heading"><h2 id="identification-zoo-heading">In our zoo</h2>
      <p>Catalogue matches are separate from the prediction. They do not prove which species or individual was photographed.</p>
      {zoo.isPending && <p role="status">Loading current zoo information…</p>}
      {(zoo.error || catalogue?.status === 'UNAVAILABLE') && <div role="status"><p>Zoo information temporarily unavailable.</p><Button variant="outline" disabled={zoo.isFetching} onClick={() => void zoo.refetch()}>Retry zoo information</Button></div>}
      {catalogue?.status === 'NO_MATCHES' && <p>No matching animal currently listed in this zoo.</p>}
      {catalogue?.status === 'AVAILABLE' && <>
        <h3>Matching published zoo species</h3><ul>{catalogue.species.map(species => <li key={species.id}>{species.commonName} — <i>{species.scientificName}</i></li>)}</ul>
        <h3>Explore matching zoo animals</h3>
        {catalogue.animals.map(animal => {
          const education = catalogue.education.find(item => item.animalId === animal.id);
          return <article className="identification-zoo-animal" key={animal.id}><h3><Link to={`/animals/${animal.id}`}>{animal.name}</Link></h3>
            <p>Recorded species: {animal.commonName} — <i>{animal.scientificName}</i></p>
            <p>Enclosure: {animal.enclosureName || 'Not currently published'}{animal.locationName && <> · {animal.locationName}</>}</p>
            {education && <div><h4>{education.title || 'Published zoo description'}</h4><p className="preserve-lines">{education.description}</p></div>}
            <Link to="/map">View zoo map</Link>
          </article>;
        })}
        {catalogue.educationStatus === 'UNAVAILABLE' && <p role="status">Published zoo descriptions are temporarily unavailable. The catalogue matches above are still available.</p>}
        {catalogue.educationStatus === 'NOT_PUBLISHED' && <p>The zoo has not published a description for these matching animals.</p>}
      </>}
      <p><Link to="/animals">Explore the animal directory</Link></p>
    </section>
  </div>;
}
