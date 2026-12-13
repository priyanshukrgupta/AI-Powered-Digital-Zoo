import type { PropsWithChildren } from 'react';
import { Leaf, ArrowUpRight } from 'lucide-react';
import { Link } from 'react-router-dom';
import { useAuth } from '@/modules/auth/auth-provider';
import { dashboardPath } from '@/modules/auth/session';
import { DiscoveryLinks } from './discovery-links';

export function SiteShell({ children }: PropsWithChildren) {
  const { session } = useAuth();
  return (
    <div className="site-shell">
      <a className="skip-link" href="#main-content">Skip to content</a>
      <header className="site-header content-width">
        <Link to="/" className="brand" aria-label="Digital Zoo home">
          <span className="brand-mark"><Leaf size={23} aria-hidden="true" /></span>
          <span>digital<span className="brand-light">zoo</span><small>A living connection.</small></span>
        </Link>
        <nav className="public-nav" aria-label="Main navigation"><Link to="/animals">Animals</Link><Link to="/map">Zoo map</Link><Link to="/events">Events</Link><Link to="/announcements">News</Link><Link to="/tickets">Visit</Link><details className="public-discovery-menu"><summary>Explore more</summary><DiscoveryLinks /></details>{session ? <Link className="button button-primary" to={dashboardPath(session.user)}>My workspace</Link> : <><Link to="/login">Sign in</Link><Link className="button button-primary" to="/register">Create account</Link></>}</nav>
      </header>
      {children}
      <footer className="site-footer content-width">
        <p>Thoughtfully built for wildlife. Designed around people.</p>
        <span>AI-Powered Digital Zoo <ArrowUpRight size={14} aria-hidden="true" /></span>
      </footer>
    </div>
  );
}
