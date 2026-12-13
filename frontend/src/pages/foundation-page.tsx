import { useQueries, useQueryClient } from '@tanstack/react-query';
import { ArrowRight, Check, CircleAlert, Database, Leaf, RefreshCw, Server, Sprout, type LucideIcon } from 'lucide-react';
import { motion } from 'framer-motion';
import { Button } from '@/components/ui/button';
import { SiteShell } from '@/components/shared/site-shell';
import { getHealth, getPlatform } from '@/services/platform';
import { connectionError } from '@/services/errors';

type StatusCardProps = {
  title: string; subtitle: string; icon: LucideIcon;
  state: 'checking' | 'connected' | 'unavailable'; detail: string;
};

function StatusCard({ title, subtitle, icon: Icon, state, detail }: StatusCardProps) {
  return (
    <article className={`status-card status-${state}`}>
      <div className="status-card-top"><span className="service-icon"><Icon size={20} aria-hidden="true" /></span>
        <span className="service-status">
          {state === 'checking' ? <RefreshCw size={13} className="spin" aria-hidden="true" /> : state === 'connected' ? <Check size={13} aria-hidden="true" /> : <CircleAlert size={13} aria-hidden="true" />}
          {state === 'checking' ? 'Checking' : state === 'connected' ? 'Connected' : 'Unavailable'}
        </span>
      </div>
      <h3>{title}</h3><p className="service-subtitle">{subtitle}</p><p className="service-detail">{detail}</p>
    </article>
  );
}

export function FoundationPage() {
  const queryClient = useQueryClient();
  const [platform, mysql, mongodb, health] = useQueries({ queries: [
    { queryKey: ['foundation', 'platform'], queryFn: ({ signal }) => getPlatform(signal) },
    { queryKey: ['foundation', 'mysql'], queryFn: ({ signal }) => getHealth('mysql', signal) },
    { queryKey: ['foundation', 'mongodb'], queryFn: ({ signal }) => getHealth('mongodb', signal) },
    { queryKey: ['foundation', 'health'], queryFn: ({ signal }) => getHealth(undefined, signal) },
  ] });
  const queries = [platform, mysql, mongodb, health];
  const checking = queries.some((query) => query.isFetching);
  const ready = queries.every((query) => query.isSuccess) && mysql.data?.status === 'UP' && mongodb.data?.status === 'UP' && health.data?.status === 'UP';
  const checkedAt = Math.max(...queries.map((query) => query.dataUpdatedAt));
  const stateFor = (pending: boolean, success: boolean, status?: string): StatusCardProps['state'] =>
    pending ? 'checking' : success && (!status || status === 'UP') ? 'connected' : 'unavailable';

  return (
    <SiteShell>
      <main id="main-content" className="content-width">
        <section className="hero" aria-labelledby="page-title">
          <motion.div initial={{ opacity: 0, y: 10 }} animate={{ opacity: 1, y: 0 }} transition={{ duration: 0.35 }} className="hero-copy">
            <span className="eyebrow"><Sprout size={15} aria-hidden="true" />THE FOUNDATIONS ARE GROWING</span>
            <h1 id="page-title">A connected future.<br /><em>A considered beginning.</em></h1>
            <p className="hero-description">One shared platform for animal care, zoo operations, and a richer visitor experience. We’re starting with a dependable foundation.</p>
            <a href="#environment" className="text-link">View environment status <ArrowRight size={17} aria-hidden="true" /></a>
          </motion.div>
          <div className="botanical-panel" aria-hidden="true">
            <div className="botanical-ring ring-one" /><div className="botanical-ring ring-two" />
            <div className="botanical-leaf leaf-one" /><div className="botanical-leaf leaf-two" /><div className="botanical-leaf leaf-three" />
            <div className="botanical-stem" /><div className="botanical-caption"><Leaf size={15} />Built to grow responsibly</div>
            <span className="botanical-coordinate">DZ / 01</span>
          </div>
        </section>
        <section id="environment" className="environment-section" aria-labelledby="environment-title">
          <div className="section-heading"><div><span className="eyebrow">ENVIRONMENT CHECK</span><h2 id="environment-title">Connected from the ground up.</h2></div>
            <Button variant="outline" onClick={() => void queryClient.invalidateQueries({ queryKey: ['foundation'] })} disabled={checking}>
              <RefreshCw size={15} className={checking ? 'spin' : undefined} aria-hidden="true" />{checking ? 'Checking services' : 'Check again'}
            </Button>
          </div>
          <div className="status-grid" aria-live="polite" aria-busy={checking}>
            <StatusCard title="Application API" subtitle="Spring Boot service" icon={Server}
              state={stateFor(platform.isPending, platform.isSuccess)}
              detail={platform.isSuccess ? `${platform.data.name} · v${platform.data.version}` : platform.isPending ? 'Waiting for the application to respond.' : connectionError(platform.error)} />
            <StatusCard title="Operational database" subtitle="MySQL · system of record" icon={Database}
              state={stateFor(mysql.isPending, mysql.isSuccess, mysql.data?.status)}
              detail={mysql.isPending ? 'Checking through the backend.' : mysql.isError ? connectionError(mysql.error) : mysql.isSuccess && mysql.data.status === 'UP' ? 'The backend reports a healthy connection.' : 'The backend reports this connection is not healthy.'} />
            <StatusCard title="Document database" subtitle="MongoDB · educational content" icon={Leaf}
              state={stateFor(mongodb.isPending, mongodb.isSuccess, mongodb.data?.status)}
              detail={mongodb.isPending ? 'Checking through the backend.' : mongodb.isError ? connectionError(mongodb.error) : mongodb.isSuccess && mongodb.data.status === 'UP' ? 'The backend reports a healthy connection.' : 'The backend reports this connection is not healthy.'} />
          </div>
          <div className="environment-note" role="status">
            <span className={`status-dot ${ready ? 'is-ready' : ''}`} />
            <p>{checking ? 'Checking the application and both database connections.' : ready ? 'All foundation services responded successfully.' : 'Some services are unavailable. Check the backend configuration and try again.'}
              {checkedAt > 0 && !checking && <span className="checked-at"> Last successful response at {new Intl.DateTimeFormat(undefined, { hour: '2-digit', minute: '2-digit', second: '2-digit' }).format(checkedAt)}.</span>}
            </p>
          </div>
        </section>
        <aside className="scope-note"><span className="scope-label">A deliberate first step</span><p>This preview verifies the project foundation. Operational workflows are available through the public website and authorized workspaces.</p></aside>
      </main>
    </SiteShell>
  );
}
