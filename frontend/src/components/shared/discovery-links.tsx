import { Link } from 'react-router-dom';

const links = [
  { to: '/assistant', label: 'Zoo assistant' },
  { to: '/identify', label: 'Identify an animal' },
  { to: '/explore/videos', label: 'Habitat videos' },
  { to: '/explore/origins', label: 'Origin world map' },
  { to: '/explore/birthdays', label: 'Animal birthdays' },
  { to: '/explore/rankings', label: 'Favourites & milestones' },
  { to: '/explore/qr', label: 'Animal QR gallery' },
];

export function DiscoveryLinks() {
  return <ul className="discovery-links">{links.map(link => <li key={link.to}><Link to={link.to}>{link.label}</Link></li>)}</ul>;
}
