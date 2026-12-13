import { useEffect, useRef, useState } from 'react';
import { useQuery, useQueryClient } from '@tanstack/react-query';
import { Link, useParams } from 'react-router-dom';
import { Heart } from 'lucide-react';
import { AccountLayout } from '@/modules/auth/account-pages';
import { useAuth } from '@/modules/auth/auth-provider';
import { apiError } from '@/modules/auth/session';
import { QueryState, text, type Page, type Row } from '@/modules/shared/resource-page';
import { Button } from '@/components/ui/button';
import { http } from '@/services/http';

interface Adoption extends Row { animalId: string; animalName: string; speciesName: string; status: string; supportAmount: number; currency: string; netCollected: number; durationMonths: number; version: number; certificateNumber?: string; startsOn?: string; endsOn?: string; adopterName?: string; adopterEmail?: string; payments?: Row[] }
interface AdoptionPage extends Omit<Page, 'items'> { items: Adoption[] }
const amount = (value: number) => new Intl.NumberFormat('en-IN', { style: 'currency', currency: 'INR' }).format(value);

export function AnimalVisitorActions({ animalId }: { animalId: string }) {
  const { session } = useAuth();
  const visitor = !!session?.user.roles.includes('VISITOR');
  const cache = useQueryClient();
  const engagement = useQuery({ queryKey: ['animal-engagement', animalId], enabled: visitor, queryFn: async () => (await http.get<{ favourite: boolean }>(`/api/v1/visitor/animals/${animalId}/engagement`)).data });
  const [busy, setBusy] = useState(false);const [error, setError] = useState('');const [requesting, setRequesting] = useState(false);
  useEffect(() => { if (visitor) void http.put(`/api/v1/visitor/animal-visits/${animalId}`).catch(() => {}); }, [animalId, visitor]);
  if (!visitor) return <p><Link className="text-link" to="/login">Sign in as a visitor</Link> to save favourites or request a symbolic adoption.</p>;
  return <section className="panel"><h2>Make a connection</h2><p>Save this animal’s story or support it through the symbolic adoption programme.</p>
    {error && <p role="alert" className="error-banner">{error}</p>}
    <div className="action-row"><Button variant="outline" disabled={busy || !engagement.data} onClick={async () => {
      setBusy(true);setError('');try {
        if (engagement.data?.favourite) await http.delete(`/api/v1/visitor/favourites/${animalId}`);else await http.put(`/api/v1/visitor/favourites/${animalId}`);
        await cache.invalidateQueries({ queryKey: ['animal-engagement', animalId] });await cache.invalidateQueries({ queryKey: ['animal-collection'] });
      } catch (failure) { setError(apiError(failure)); } finally { setBusy(false); }
    }}><Heart size={17} />{engagement.data?.favourite ? 'Remove from favourites' : 'Save to favourites'}</Button><Button onClick={() => setRequesting(value => !value)}>Request symbolic adoption</Button><Link className="text-link" to="/visitor/adoptions">My adoptions</Link></div>
    {requesting && <AdoptionRequest animalId={animalId} />}
  </section>;
}

function AdoptionRequest({ animalId }: { animalId: string }) {
  const [months, setMonths] = useState('12');const [support, setSupport] = useState('0');const [notes, setNotes] = useState('');
  const [busy, setBusy] = useState(false);const [notice, setNotice] = useState('');const [error, setError] = useState('');
  const operation = useRef({ fingerprint: '', key: '' });
  return <form className="record-form adoption-request" onSubmit={async event => {
    event.preventDefault();setBusy(true);setError('');
    const body = { animalId, durationMonths: Number(months), supportAmount: Number(support), notes };
    const fingerprint = JSON.stringify(body);
    if (operation.current.fingerprint !== fingerprint) operation.current = { fingerprint, key: crypto.randomUUID() };
    try { await http.post('/api/v1/visitor/adoptions', body, { headers: { 'Idempotency-Key': operation.current.key } });setNotice('Your symbolic adoption request is awaiting Admin review. Track it in My adoptions.'); }
    catch (failure) { setError(apiError(failure)); } finally { setBusy(false); }
  }}><p className="wide-field">A symbolic adoption supports the animal at the zoo. The animal stays in the zoo’s care. Any support amount is a pledge until an authorized Admin records an actual payment.</p>
    <label>Duration in months<input type="number" min="1" max="36" required value={months} onChange={event => setMonths(event.target.value)} /></label>
    <label>Support pledge in INR<input type="number" min="0" max="9999999999.99" step="0.01" required value={support} onChange={event => setSupport(event.target.value)} /></label>
    <label className="wide-field">Message to the zoo<textarea maxLength={1000} value={notes} onChange={event => setNotes(event.target.value)} /></label>
    {notice && <p role="status" className="success-banner wide-field">{notice}</p>}{error && <p role="alert" className="error-banner wide-field">{error}</p>}
    <div className="form-actions wide-field"><Button type="submit" disabled={busy || !!notice}>{busy ? 'Submitting…' : 'Submit adoption request'}</Button></div>
  </form>;
}

export function MyAdoptionsPage() {
  const [page, setPage] = useState(0);const [error, setError] = useState('');const cache = useQueryClient();
  const adoptions = useQuery({ queryKey: ['my-adoptions', page], queryFn: async () => (await http.get<AdoptionPage>('/api/v1/visitor/adoptions', { params: { page, size: 20 } })).data });
  return <AccountLayout><span className="eyebrow">SUPPORT & CONNECTION</span><h1>My symbolic adoptions</h1><p>Follow your requests, approved terms, certificates and recorded payments.</p><Link className="text-link" to="/animals">Find an animal to support</Link>
    <QueryState pending={adoptions.isPending} error={adoptions.error} empty={adoptions.data?.items.length === 0} />{error && <p role="alert" className="error-banner">{error}</p>}
    <div className="ticket-grid">{adoptions.data?.items.map(adoption => <section className="panel" key={adoption.id}><span className="badge">{adoption.status}</span><h2><Link className="text-link" to={`/animals/${adoption.animalId}`}>{adoption.animalName}</Link></h2><p>{adoption.speciesName} · {adoption.durationMonths} months</p><p>Support pledged {amount(adoption.supportAmount)}</p><p>Actual net payment {amount(adoption.netCollected)}</p>
      {adoption.status === 'CANCELLED' && adoption.netCollected > 0 && <p className="error-banner">An actual refund of {amount(adoption.netCollected)} is awaiting the zoo’s cashier.</p>}
      {adoption.startsOn && <p>{adoption.startsOn} – {adoption.endsOn}</p>}
      <div className="action-row">{['ACTIVE', 'COMPLETED'].includes(adoption.status) && <Link className="text-link" to={`/visitor/adoptions/${adoption.id}/certificate`}>View certificate</Link>}{['PENDING', 'ACTIVE'].includes(adoption.status) && <Button variant="outline" onClick={async () => {
        if (!window.confirm('Cancel this symbolic adoption? Any recorded payment will require an actual cashier refund.')) return;
        try { await http.post(`/api/v1/visitor/adoptions/${adoption.id}/cancel`, { version: adoption.version });await cache.invalidateQueries({ queryKey: ['my-adoptions'] }); } catch (failure) { setError(apiError(failure)); }
      }}>Cancel adoption</Button>}</div></section>)}</div>
    {adoptions.data && <div className="pagination"><Button variant="outline" disabled={!page} onClick={() => setPage(value => value - 1)}>Previous</Button><span>Page {page + 1}</span><Button variant="outline" disabled={(page + 1) * 20 >= adoptions.data.totalElements} onClick={() => setPage(value => value + 1)}>Next</Button></div>}
  </AccountLayout>;
}

export function AdoptionCertificatePage() {
  const { id } = useParams();
  const certificate = useQuery({ queryKey: ['adoption-certificate', id], queryFn: async () => (await http.get<Adoption>(`/api/v1/visitor/adoptions/${id}/certificate`)).data });
  return <AccountLayout><QueryState pending={certificate.isPending} error={certificate.error} />{certificate.data && <>
    <section className="adoption-certificate"><span className="eyebrow">AI-POWERED DIGITAL ZOO</span><h1>Certificate of symbolic adoption</h1><p>Presented to</p><h2>{certificate.data.adopterName}</h2><p>in recognition of their connection with</p><h2>{certificate.data.animalName}</h2><p>{certificate.data.speciesName}</p><p>{certificate.data.startsOn} – {certificate.data.endsOn}</p><strong>{certificate.data.certificateNumber}</strong><p>Recorded support pledge {amount(certificate.data.supportAmount)} · Actual net payment {amount(certificate.data.netCollected)}</p><small>The animal remains under the care and ownership of the zoo.</small></section>
    <div className="action-row certificate-actions"><Button onClick={() => window.print()}>Print certificate</Button><Link className="text-link" to="/visitor/adoptions">My adoptions</Link></div>
  </>}</AccountLayout>;
}

export function ManageAdoptionsPage() {
  const [page, setPage] = useState(0);const [status, setStatus] = useState('');const [search, setSearch] = useState('');const [selected, setSelected] = useState<string | null>(null);
  const cache = useQueryClient();
  const summary = useQuery({ queryKey: ['adoption-summary'], queryFn: async () => (await http.get<{ months: { month: string; requests: number }[]; statuses: { status: string; requests: number }[]; cash: { currency: string; netCollected: number }[] }>('/api/v1/admin/adoptions/summary')).data });
  const adoptions = useQuery({ queryKey: ['admin-adoptions', page, status, search], queryFn: async () => (await http.get<AdoptionPage>('/api/v1/admin/adoptions', { params: { page, size: 20, status, search } })).data });
  const detail = useQuery({ queryKey: ['admin-adoption', selected], enabled: !!selected, queryFn: async () => (await http.get<Adoption>(`/api/v1/admin/adoptions/${selected}`)).data });
  const refresh = async () => { await cache.invalidateQueries({ queryKey: ['admin-adoptions'] });await cache.invalidateQueries({ queryKey: ['admin-adoption'] });await cache.invalidateQueries({ queryKey: ['adoption-summary'] }); };
  return <AccountLayout><span className="eyebrow">ADOPTION ADMINISTRATION</span><h1>Symbolic adoptions</h1><p>Review requests and record actual cash collections or refunds.</p>
    <QueryState pending={summary.isPending} error={summary.error} />
    {summary.data && <section className="panel"><h2>Adoption overview</h2><div className="action-row">{summary.data.statuses.map(row => <span className="badge" key={row.status}>{row.status} · {row.requests}</span>)}</div><h3>Recorded net adoption cash</h3>{summary.data.cash.length ? summary.data.cash.map(row => <p key={row.currency}>{row.currency} {Number(row.netCollected).toFixed(2)}</p>) : <p>Cash entries will appear when an actual collection is recorded.</p>}<details><summary>Monthly adoption requests</summary><p>Months are shown in UTC.</p><table><thead><tr><th>Month</th><th>Requests</th></tr></thead><tbody>{summary.data.months.map(row => <tr key={row.month}><td>{row.month}</td><td>{row.requests}</td></tr>)}</tbody></table></details></section>}
    <div className="filter-bar"><label>Search requests<input type="search" value={search} maxLength={120} onChange={event => { setSearch(event.target.value);setPage(0); }} /></label><label>Adoption status<select value={status} onChange={event => { setStatus(event.target.value);setPage(0); }}><option value="">All statuses</option>{['PENDING', 'ACTIVE', 'REJECTED', 'COMPLETED', 'CANCELLED'].map(value => <option key={value}>{value}</option>)}</select></label></div>
    <QueryState pending={adoptions.isPending} error={adoptions.error} empty={adoptions.data?.items.length === 0} />
    <div className="table-scroll"><table><thead><tr><th>Animal</th><th>Adopter</th><th>Email</th><th>Status</th><th>Pledged</th><th>Actual net</th><th>Actions</th></tr></thead><tbody>{adoptions.data?.items.map(adoption => <tr key={adoption.id}><td>{adoption.animalName}</td><td>{adoption.adopterName}</td><td>{adoption.adopterEmail}</td><td>{adoption.status}</td><td>{amount(adoption.supportAmount)}</td><td>{amount(adoption.netCollected)}</td><td><Button variant="outline" onClick={() => setSelected(adoption.id)}>Review request</Button></td></tr>)}</tbody></table></div>
    <div className="pagination"><Button variant="outline" disabled={!page} onClick={() => setPage(value => value - 1)}>Previous</Button><span>Page {page + 1}</span><Button variant="outline" disabled={!adoptions.data || (page + 1) * 20 >= adoptions.data.totalElements} onClick={() => setPage(value => value + 1)}>Next</Button></div>
    {selected && <section className="panel"><h2>Request details</h2><QueryState pending={detail.isPending} error={detail.error} />{detail.data && <AdoptionReview key={detail.data.id + '-' + detail.data.version} adoption={detail.data} onSaved={refresh} />}</section>}
  </AccountLayout>;
}

function AdoptionReview({ adoption, onSaved }: { adoption: Adoption; onSaved: () => Promise<void> }) {
  const [next, setNext] = useState(adoption.status === 'PENDING' ? 'ACTIVE' : 'CANCELLED');const [note, setNote] = useState('');
  const [entry, setEntry] = useState(adoption.status === 'CANCELLED' ? 'REFUND' : 'COLLECTION');const [cash, setCash] = useState('');const [collection, setCollection] = useState('');
  const [busy, setBusy] = useState(false);const [error, setError] = useState('');
  const paymentOperation = useRef({ fingerprint: '', key: '' });
  return <><h3>{adoption.animalName}</h3><p>{adoption.status} · {adoption.durationMonths} months · Support pledged {amount(adoption.supportAmount)}</p><p>{text(adoption.notes)}</p>{error && <p role="alert" className="error-banner">{error}</p>}
    {['PENDING', 'ACTIVE'].includes(adoption.status) && <form className="record-form" onSubmit={async event => {
      event.preventDefault();setBusy(true);setError('');try { await http.patch(`/api/v1/admin/adoptions/${adoption.id}`, { status: next, note, version: adoption.version });await onSaved(); } catch (failure) { setError(apiError(failure)); } finally { setBusy(false); }
    }}><label>Decision<select value={next} onChange={event => setNext(event.target.value)}>{(adoption.status === 'PENDING' ? ['ACTIVE', 'REJECTED'] : ['CANCELLED', 'COMPLETED']).map(value => <option key={value}>{value}</option>)}</select></label><label>Review note<textarea value={note} onChange={event => setNote(event.target.value)} required maxLength={1000} /></label><div><Button disabled={busy}>Save decision</Button></div></form>}
    <h3>Actual cash ledger</h3>{adoption.payments?.map(payment => <p key={payment.id}>{text(payment.entryType)} · {amount(Number(payment.amount))} · {String(payment.id)}</p>)}
    {['ACTIVE', 'CANCELLED'].includes(adoption.status) && <form className="record-form" onSubmit={async event => {
      event.preventDefault();setBusy(true);setError('');const body = { entryType: entry, amount: Number(cash), collectionId: entry === 'REFUND' ? collection : null };const fingerprint = JSON.stringify(body);
      if (paymentOperation.current.fingerprint !== fingerprint) paymentOperation.current = { fingerprint, key: crypto.randomUUID() };
      try { await http.post(`/api/v1/admin/adoptions/${adoption.id}/payments`, body, { headers: { 'Idempotency-Key': paymentOperation.current.key } });await onSaved(); } catch (failure) { setError(apiError(failure)); } finally { setBusy(false); }
    }}><label>Cash entry<select value={entry} onChange={event => setEntry(event.target.value)}>{(adoption.status === 'ACTIVE' ? ['COLLECTION'] : ['REFUND']).map(value => <option key={value}>{value}</option>)}</select></label><label>Actual amount in INR<input type="number" min="0.01" max="9999999999.99" step="0.01" required value={cash} onChange={event => setCash(event.target.value)} /></label>
      {entry === 'REFUND' && <label>Original collection<select required value={collection} onChange={event => setCollection(event.target.value)}><option value="">Choose collection</option>{adoption.payments?.filter(payment => payment.entryType === 'COLLECTION').map(payment => <option key={payment.id} value={payment.id}>{String(payment.id)} · {amount(Number(payment.amount))}</option>)}</select></label>}
      <label className="checkbox-label wide-field"><input type="checkbox" required />I confirm this cash has actually been collected or refunded.</label><div><Button disabled={busy}>Record actual cash entry</Button></div>
    </form>}
  </>;
}
