import { useQuery } from '@tanstack/react-query';
import { Link } from 'react-router-dom';
import { ArrowUpRight, CalendarDays, Map, PawPrint, Ticket } from 'lucide-react';
import { http } from '@/services/http';
import { AnimalCard } from '@/modules/zoo/animal-card';
import { QueryState, type Page } from '@/modules/shared/resource-page';
import { WildlifePhotos } from '@/components/shared/wildlife-photos';
import { DiscoveryLinks } from '@/components/shared/discovery-links';

const experiences = [
  { to: '/animals', title: 'Explore animals', description: 'Meet the animals and discover their stories.', Icon: PawPrint },
  { to: '/map', title: 'Explore the zoo map', description: 'Find habitats, facilities and accessible routes.', Icon: Map },
  { to: '/events', title: 'Discover events', description: 'Browse the zoo’s published events and activities.', Icon: CalendarDays },
  { to: '/tickets', title: 'Plan your visit', description: 'Choose an available day and reserve your admission.', Icon: Ticket },
];

export function VisitorDiscovery() {
  const animals = useQuery({
    queryKey: ['visitor-discovery-animals'],
    queryFn: async () => (await http.get<Page>('/api/v1/animals', { params: { page: 0, size: 6, sort: 'name' } })).data,
  });

  return <section className="visitor-discovery" aria-labelledby="visitor-discovery-title">
    <div className="visitor-discovery-intro"><div>
      <span className="eyebrow">YOUR DAY OF DISCOVERY</span>
      <h2 id="visitor-discovery-title">Explore your zoo.</h2>
      <p>Get closer to wildlife, find your way around and plan your next visit.</p>
      <Link className="text-link" to="/announcements">Latest zoo news <ArrowUpRight size={16} /></Link>
    </div><WildlifePhotos /></div>
    <nav className="visitor-experience-grid" aria-label="Explore the zoo">
      {experiences.map(({ to, title, description, Icon }) => <Link className="panel discovery-card" key={to} to={to}>
        <Icon size={28} aria-hidden="true" />
        <h3>{title} <ArrowUpRight size={17} aria-hidden="true" /></h3>
        <p>{description}</p>
      </Link>)}
    </nav>
    <section className="visitor-more-discovery"><h2>More ways to explore</h2><DiscoveryLinks /></section>
    <div className="page-heading"><h2>Meet the animals</h2><Link className="text-link" to="/animals">View all animals <ArrowUpRight size={16} /></Link></div>
    <QueryState pending={animals.isPending} error={animals.error} />
    {animals.data?.items.length === 0 && <p className="panel">The zoo team is preparing the animal collection. Published animal profiles and their photos will appear here.</p>}
    <div className="animal-grid">{animals.data?.items.map(animal => <AnimalCard key={animal.id} animal={animal} />)}</div>
  </section>;
}
