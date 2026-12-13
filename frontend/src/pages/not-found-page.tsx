import { ArrowLeft } from 'lucide-react';
import { Link } from 'react-router-dom';
import { Button } from '@/components/ui/button';
import { SiteShell } from '@/components/shared/site-shell';

export function NotFoundPage() {
  return <SiteShell><main id="main-content" className="content-width not-found"><span className="eyebrow">404 · PAGE NOT FOUND</span><h1>This path is still unexplored.</h1><p>The page you requested does not exist.</p><Button asChild><Link to="/"><ArrowLeft size={16} aria-hidden="true" />Return to foundation</Link></Button></main></SiteShell>;
}
