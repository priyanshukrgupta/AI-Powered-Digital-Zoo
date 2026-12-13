import { useMemo, useRef, useState } from 'react';
import { useQuery } from '@tanstack/react-query';
import { Link } from 'react-router-dom';
import { SiteShell } from '@/components/shared/site-shell';
import { Button } from '@/components/ui/button';
import { AccountLayout } from '@/modules/auth/account-pages';
import { AnimalCard } from '@/modules/zoo/animal-card';
import { AnimalCollection } from '@/modules/zoo/animal-collection';
import { QueryState, type Page, type Row } from '@/modules/shared/resource-page';
import { http } from '@/services/http';

export function FavouritesPage() {
  return <AccountLayout><span className="eyebrow">YOUR WILDLIFE COLLECTION</span><h1>Favourite animals</h1><p>Keep the animal stories you want to return to.</p><AnimalCollection endpoint="/api/v1/visitor/favourites" /></AccountLayout>;
}

export function AnimalLeaderboardPage() {
  const [ranking, setRanking] = useState('favourites');
  return <SiteShell><main id="main-content" className="content-width public-main"><span className="eyebrow">DISCOVER A LITTLE MORE</span><h1>Animal favourites & milestones</h1>
    <p>Explore rankings from recorded visitor favourites, approved adoptions, profile visits and known ages.</p>
    <label className="filter-bar">Rank by<select value={ranking} onChange={event => setRanking(event.target.value)}>
      <option value="favourites">Visitor favourites</option><option value="adoptions">Approved adoptions</option><option value="visits">Daily profile visits</option><option value="age">Oldest animals</option>
    </select></label>
    <AnimalCollection key={ranking} endpoint="/api/v1/discovery/leaderboard" filters={{ ranking }} scoreLabel={{ favourites: 'favourites', adoptions: 'adoptions', visits: 'daily profile visits', age: 'years' }[ranking]} />
  </main></SiteShell>;
}

export function BirthdaysPage() {
  const [days, setDays] = useState('90');
  const birthdays = useQuery({ queryKey: ['animal-birthdays', days], queryFn: async () => (await http.get<Row[]>('/api/v1/discovery/birthdays', { params: { days } })).data });
  return <SiteShell><main id="main-content" className="content-width public-main"><span className="eyebrow">CELEBRATE WILDLIFE</span><h1>Animal birthdays</h1><p>Upcoming birthdays from the zoo’s recorded dates of birth.</p>
    <label className="filter-bar">Look ahead<select value={days} onChange={event => setDays(event.target.value)}><option value="30">30 days</option><option value="90">90 days</option><option value="366">A year</option></select></label>
    <QueryState pending={birthdays.isPending} error={birthdays.error} />
    {birthdays.data?.length === 0 && <p className="panel">The zoo team has no exact birthdays published within this period. Animals with estimated birth years appear in their profiles.</p>}
    <div className="animal-grid">{birthdays.data?.map(animal => <div key={animal.id}><p className="animal-ranking">{Number(animal.daysUntil) === 0 ? 'Birthday today' : `${String(animal.daysUntil)} days to go`} · {String(animal.nextBirthday)} · Turning {String(animal.turningAge)}</p><AnimalCard animal={animal} /></div>)}</div>
  </main></SiteShell>;
}

export function QrGalleryPage() {
  const [search, setSearch] = useState('');
  const [page, setPage] = useState(0);
  const animals = useQuery({ queryKey: ['qr-gallery', search, page], queryFn: async () => (await http.get<Page>('/api/v1/animals', { params: { search, page, size: 12 } })).data });
  return <SiteShell><main id="main-content" className="content-width public-main"><span className="eyebrow">SCAN & DISCOVER</span><h1>Animal QR gallery</h1><p>Open an animal’s story or its printable QR image.</p>
    <label className="search-field">Search animals<input type="search" value={search} maxLength={120} onChange={event => { setSearch(event.target.value);setPage(0); }} /></label>
    <QueryState pending={animals.isPending} error={animals.error} empty={animals.data?.items.length === 0} />
    <div className="animal-grid">{animals.data?.items.map(animal => <section className="panel qr-animal" key={animal.id}><h2>{String(animal.name)}</h2><p>{String(animal.commonName)}</p><img src={`/api/v1/animals/${animal.id}/qr`} alt={`QR code for ${String(animal.name)}`} loading="lazy" width="220" height="220" /><div className="action-row"><Link className="text-link" to={`/animals/${animal.id}`}>Animal story</Link><a className="text-link" href={`/api/v1/animals/${animal.id}/qr`} target="_blank" rel="noreferrer">Open QR image</a></div></section>)}</div>
    {animals.data && animals.data.totalElements > 12 && <div className="pagination"><Button variant="outline" disabled={!page} onClick={() => setPage(value => value - 1)}>Previous</Button><span>Page {page + 1}</span><Button variant="outline" disabled={(page + 1) * 12 >= animals.data.totalElements} onClick={() => setPage(value => value + 1)}>Next</Button></div>}
  </main></SiteShell>;
}

interface Origin { country: string; animals: number; latitude?: number; longitude?: number }
interface LandFeature { geometry: { type: 'Polygon' | 'MultiPolygon'; coordinates: number[][][] | number[][][][] } }

export function OriginMapPage() {
  const [selected, setSelected] = useState('');
  const origins = useQuery({ queryKey: ['animal-origins'], queryFn: async () => (await http.get<Origin[]>('/api/v1/discovery/origins')).data });
  const land = useQuery({ queryKey: ['world-land'], staleTime: Infinity, queryFn: async () => { const response = await fetch('/reference/world-land.geojson');if (!response.ok) throw new Error('Map outline could not be loaded');return response.json() as Promise<{ features: LandFeature[] }>; } });
  const paths = useMemo(() => land.data?.features.map(feature => {
    const polygons = feature.geometry.type === 'Polygon' ? [feature.geometry.coordinates as number[][][]] : feature.geometry.coordinates as number[][][][];
    return polygons.map(polygon => polygon.map(ring => 'M' + ring.map(([longitude, latitude]) => `${(longitude + 180).toFixed(2)},${(90 - latitude).toFixed(2)}`).join('L') + 'Z').join('')).join('');
  }) || [], [land.data]);
  const current = origins.data?.find(origin => origin.country === selected);
  const viewBox = current?.latitude != null && current.longitude != null ? `${Math.max(0, Math.min(260, current.longitude + 130))} ${Math.max(0, Math.min(130, 65 - current.latitude))} 100 50` : '0 0 360 180';
  return <SiteShell><main id="main-content" className="content-width public-main"><span className="eyebrow">WILDLIFE ACROSS THE WORLD</span><h1>Animal origin atlas</h1><p>Explore the recorded countries of origin of the zoo’s animals. Markers show country centres.</p>
    <QueryState pending={origins.isPending || land.isPending} error={origins.error || land.error} />
    <div className="origin-layout"><section className="panel origin-map"><svg viewBox={viewBox} aria-label="World map of recorded animal origins" role="group"><rect width="360" height="180" fill="#e6f0f0" />{paths.map((path, index) => <path key={index} d={path} fill="#bdcfa7" stroke="#f7f8ef" strokeWidth="0.25" fillRule="evenodd" />)}
      {origins.data?.filter(origin => origin.latitude != null && origin.longitude != null).map(origin => <g key={origin.country} tabIndex={0} role="button" aria-label={`Explore ${origin.country}, ${origin.animals} animals`} onClick={() => setSelected(origin.country)} onKeyDown={event => { if (event.key === 'Enter' || event.key === ' ') { event.preventDefault();setSelected(origin.country); } }}><title>{origin.country} · {origin.animals} animals</title><circle cx={origin.longitude! + 180} cy={90 - origin.latitude!} r={selected ? 1.5 : 2.5} fill="#a15c2f" stroke="#fff" strokeWidth="0.6" /></g>)}
    </svg><Button variant="outline" onClick={() => setSelected('')}>Show whole world</Button><p className="data-asof">Made with <a href="https://www.naturalearthdata.com/about/terms-of-use/" target="_blank" rel="noreferrer">Natural Earth</a>.</p></section>
    <aside className="panel"><h2>Countries of origin</h2>{origins.data?.length === 0 && <p>Countries appear when the zoo team publishes an animal’s country of origin.</p>}{origins.data?.map(origin => <button className="origin-country" key={origin.country} onClick={() => setSelected(origin.country)}>{origin.country}<span>{origin.animals} animals</span></button>)}</aside></div>
    {selected && <section><h2>Animals from {selected}</h2><AnimalCollection key={selected} endpoint={`/api/v1/discovery/origins/${encodeURIComponent(selected)}/animals`} /></section>}
  </main></SiteShell>;
}

export function HabitatVideosPage() {
  const zones = useQuery({ queryKey: ['discovery-zones'], queryFn: async () => (await http.get<Row[]>('/api/v1/discovery/zones')).data });
  const [selected, setSelected] = useState('');
  const [page, setPage] = useState(0);
  const selectedZone = selected || zones.data?.[0]?.id || '';
  const animals = useQuery({ queryKey: ['habitat-animals', selectedZone, page], enabled: !!selectedZone, queryFn: async () => (await http.get<Page>(`/api/v1/discovery/zones/${selectedZone}/animals`, { params: { page, size: 12 } })).data });
  return <SiteShell><main id="main-content" className="content-width public-main"><span className="eyebrow">A CLOSER LOOK</span><h1>Habitat videos</h1><p>Explore published animal videos and the habitats they belong to.</p><QueryState pending={zones.isPending} error={zones.error} />
    <label className="filter-bar">Choose a habitat<select value={selectedZone} onChange={event => { setSelected(event.target.value);setPage(0); }}><option value="">Choose habitat</option>{zones.data?.map(zone => <option key={zone.id} value={zone.id}>{String(zone.name)} · {String(zone.animals)} animals</option>)}</select></label>
    {zones.data?.length === 0 && <p className="panel">Habitat videos appear after the zoo team publishes habitats, animal placements and video clips.</p>}
    {selectedZone && <><QueryState pending={animals.isPending} error={animals.error} empty={animals.data?.items.length === 0} /><div className="animal-grid">{animals.data?.items.map(animal => <section key={animal.id} className="panel"><h2><Link className="text-link" to={`/animals/${animal.id}`}>{String(animal.name)}</Link></h2><AnimalVideos animalId={animal.id} /></section>)}</div>{animals.data && animals.data.totalElements > 12 && <div className="pagination"><Button variant="outline" disabled={!page} onClick={() => setPage(value => value - 1)}>Previous</Button><span>Page {page + 1}</span><Button variant="outline" disabled={(page + 1) * 12 >= animals.data.totalElements} onClick={() => setPage(value => value + 1)}>Next</Button></div>}</>}
  </main></SiteShell>;
}

export function AnimalVideos({ animalId }: { animalId: string }) {
  const videos = useQuery({ queryKey: ['animal-videos', animalId], queryFn: async () => (await http.get<{ id: string; title: string }[]>(`/api/v1/animals/${animalId}/videos`)).data });
  const playing = useRef<HTMLVideoElement | null>(null);
  return <><QueryState pending={videos.isPending} error={videos.error} />{videos.data?.length === 0 && <p>The zoo team has not published a video for this animal yet.</p>}{videos.data?.map(video => <figure className="animal-video" key={video.id}><video controls playsInline preload="none" aria-label={video.title} src={`/api/v1/videos/${video.id}/stream`} onPlay={event => { if (playing.current && playing.current !== event.currentTarget) playing.current.pause();playing.current = event.currentTarget; }} /><figcaption>{video.title}</figcaption></figure>)}</>;
}
