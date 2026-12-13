import { useState } from 'react';
import { useQuery, useQueryClient } from '@tanstack/react-query';
import { Link } from 'react-router-dom';
import { AccountLayout } from '@/modules/auth/account-pages';
import { apiError } from '@/modules/auth/session';
import { QueryState } from '@/modules/shared/resource-page';
import { Button } from '@/components/ui/button';
import { http } from '@/services/http';

interface KnowledgeDocument { id: string; title: string; url: string; language: string; group: string; revision: number; status: string; error: string }
interface KnowledgeState { configured: boolean; embeddingsConfigured?: boolean; status: string; documents: KnowledgeDocument[] }
export function KnowledgePage() {
  const [search, setSearch] = useState('');
  const [page, setPage] = useState(0);
  const [busy, setBusy] = useState(false);
  const [error, setError] = useState('');
  const [notice, setNotice] = useState('');
  const cache = useQueryClient();
  const query = useQuery({ queryKey: ['assistant-knowledge'], queryFn: async () =>
    (await http.get<KnowledgeState>('/api/v1/admin/assistant/knowledge')).data, refetchInterval: 10000 });
  const documents = query.data?.documents.filter(doc => `${doc.title} ${doc.group} ${doc.language} ${doc.status}`.toLowerCase().includes(search.toLowerCase())) || [];
  async function action(path: string, body: unknown, message: string) {
    setBusy(true); setError(''); setNotice('');
    try { await http.post(path, body); setNotice(message); await cache.invalidateQueries({ queryKey: ['assistant-knowledge'] }); }
    catch (failure) { setError(apiError(failure)); }
    finally { setBusy(false); }
  }
  return <AccountLayout><h1>Assistant knowledge</h1>
    <p>Publish animal education through the existing animal workspace. Indexing reads published content and public operational records. Changed sources become available after indexing.</p>
    <div className="action-row"><Link className="text-link" to="/workspace/animals">Open animal education editors</Link>
      <Button disabled={busy || !(query.data?.embeddingsConfigured ?? query.data?.configured)} onClick={() => void action('/api/v1/admin/assistant/index', {}, 'Indexing queued. Status refreshes automatically; processing starts on the next indexing interval.')}>Index updated knowledge</Button></div>
    {query.data && <p role="status">Chat {query.data.configured ? 'configured' : 'awaiting configuration'} · Embeddings {(query.data.embeddingsConfigured ?? query.data.configured) ? 'configured' : 'awaiting configuration'} · Processing {query.data.status}</p>}
    {notice && <p role="status" className="success-banner">{notice}</p>}
    {error && <p role="alert" className="error-banner">{error}</p>}
    <section className="panel"><label>Find knowledge documents<input type="search" value={search} maxLength={120} onChange={event => { setSearch(event.target.value); setPage(0); }} /></label>
      <QueryState pending={query.isPending} error={query.error} empty={query.isSuccess && !documents.length} />
      <div className="table-scroll"><table><thead><tr><th>Document</th><th>Language</th><th>Revision</th><th>Status</th><th>Action</th></tr></thead><tbody>
        {documents.slice(page * 20, (page + 1) * 20).map(doc => <tr key={doc.id}><td><Link to={doc.url}>{doc.title}</Link><small className="block">{doc.group}</small></td><td>{doc.language}</td><td>{doc.revision}</td><td>{doc.status}{doc.error && <small className="block">{doc.error}</small>}</td>
          <td><Button variant="outline" disabled={busy} onClick={() => {
            const excluded = doc.status !== 'EXCLUDED';
            if (excluded && !window.confirm('Remove this source from assistant retrieval? Its derived embeddings will be cleared.')) return;
            void action('/api/v1/admin/assistant/exclusion', { id: doc.id, excluded }, excluded ? 'Source excluded from assistant answers.' : 'Source restored and indexing queued.');
          }}>{doc.status === 'EXCLUDED' ? 'Restore & index' : 'Remove from assistant'}</Button></td></tr>)}
      </tbody></table></div>
      <div className="pagination"><Button variant="outline" disabled={!page} onClick={() => setPage(value => value - 1)}>Previous</Button><span>{documents.length} documents · Page {page + 1}</span><Button variant="outline" disabled={(page + 1) * 20 >= documents.length} onClick={() => setPage(value => value + 1)}>Next</Button></div>
    </section>
  </AccountLayout>;
}
