import { useEffect, useRef, useState } from 'react';
import { useQuery } from '@tanstack/react-query';
import { Link } from 'react-router-dom';
import { SiteShell } from '@/components/shared/site-shell';
import { Button } from '@/components/ui/button';
import { useAuth } from '@/modules/auth/auth-provider';
import { apiError } from '@/modules/auth/session';
import { http } from '@/services/http';

interface Citation { id: string; title: string; url: string; excerpt: string }
interface Answer { text: string; language: string; status: string; sources: Citation[] }
interface Message { id: string; role: 'user' | 'assistant'; text: string; answer?: Answer }
const examples = ['Tell me about elephants.', 'ಟಿಕೆಟ್ ಬೆಲೆ ಎಷ್ಟು?', 'बाघ कहाँ रहते हैं?'];

export function AssistantPage() {
  const { session } = useAuth();
  const [messages, setMessages] = useState<Message[]>([]);
  const [question, setQuestion] = useState('');
  const [busy, setBusy] = useState(false);
  const [error, setError] = useState('');
  const [retry, setRetry] = useState('');
  const conversation = useRef(crypto.randomUUID());
  const generation = useRef(0);
  const request = useRef<AbortController | null>(null);
  const status = useQuery({ queryKey: ['assistant-status', session?.user.id], queryFn: async () =>
    (await http.get<{ configured: boolean; indexStatus: string }>('/api/v1/assistant/status')).data });

  useEffect(() => {
    generation.current++;
    request.current?.abort();
    conversation.current = crypto.randomUUID();
    setMessages([]); setQuestion(''); setError(''); setRetry(''); setBusy(false);
    return () => { generation.current++; request.current?.abort(); };
  }, [session?.user.id]);

  async function send(value: string, repeating = false) {
    const text = value.trim();
    if (!text || text.length > 800 || busy || !status.data?.configured) return;
    const current = generation.current;
    const controller = new AbortController(); request.current = controller;
    setBusy(true); setError(''); setRetry('');
    if (!repeating) {
      setMessages(previous => [...previous.slice(-19), { id: crypto.randomUUID(), role: 'user', text }]);
      setQuestion('');
    }
    try {
      const { data } = await http.post<Answer>('/api/v1/assistant/chat', {
        conversationId: conversation.current, question: text,
      }, { timeout: 45000, signal: controller.signal });
      if (current !== generation.current) return;
      setMessages(previous => [...previous.slice(-19), { id: crypto.randomUUID(), role: 'assistant', text: data.text, answer: data }]);
    } catch (failure) {
      if (current === generation.current && !controller.signal.aborted) { setError(apiError(failure)); setRetry(text); }
    } finally { if (current === generation.current) setBusy(false); }
  }
  async function clear() {
    const previous = conversation.current;
    generation.current++; request.current?.abort(); conversation.current = crypto.randomUUID();
    setMessages([]); setQuestion(''); setError(''); setRetry(''); setBusy(false);
    try { await http.delete(`/api/v1/assistant/conversations/${previous}`); }
    catch { setError('Chat was cleared on this page. Server memory will expire automatically.'); }
  }
  return <SiteShell><main id="main-content" className="content-width public-main assistant-page">
    <div className="page-heading"><div><h1>Zoo assistant</h1><p>Ask about animal knowledge and current published zoo information in English, हिन्दी or ಕನ್ನಡ.</p></div>
      <Button variant="outline" onClick={() => void clear()} disabled={!messages.length && !busy}>Clear chat</Button></div>
    {status.isPending && <p role="status">Checking assistant availability…</p>}
    {status.error && <p role="alert" className="error-banner">{apiError(status.error)} <button className="text-link" onClick={() => void status.refetch()}>Check again</button></p>}
    {status.data && !status.data.configured && <p role="status" className="assistance-note">The zoo assistant is awaiting provider configuration. The zoo team can enable it after selecting providers.</p>}
    <section className="panel assistant-conversation" aria-label="Zoo assistant conversation">
      {!messages.length && <div><h2>What would you like to discover?</h2><p>Answers use published sources. When information is unavailable, the assistant will say so.</p>
        <div className="action-row">{examples.map(example => <Button key={example} variant="outline" disabled={busy} onClick={() => setQuestion(example)}>{example}</Button>)}</div></div>}
      <div role="log" aria-live="polite" aria-relevant="additions" aria-label="Chat messages">
        {messages.map(message => <article key={message.id} className={`assistant-message assistant-message-${message.role}`} lang={message.answer?.language}>
          <strong>{message.role === 'user' ? 'You' : 'Zoo assistant'}</strong><p className="preserve-lines">{message.text}</p>
          {!!message.answer?.sources.length && <details><summary>Sources ({message.answer.sources.length})</summary><ul>
            {message.answer.sources.map((source, index) => <li key={`${source.id}-${index}`}><Link to={source.url}>{source.title}</Link><blockquote>{source.excerpt}</blockquote></li>)}
          </ul></details>}
        </article>)}
      </div>
      {busy && <p role="status">Finding sources and preparing your answer…</p>}
      {error && <div role="alert" className="error-banner"><p>{error}</p>{retry && <Button variant="outline" disabled={busy} onClick={() => void send(retry, true)}>Retry question</Button>}</div>}
      <form onSubmit={event => { event.preventDefault(); void send(question); }} className="assistant-composer">
        <label htmlFor="assistant-question">Your question</label>
        <textarea id="assistant-question" value={question} maxLength={800} rows={3} required disabled={busy}
          aria-describedby="assistant-input-help" onChange={event => setQuestion(event.target.value)}
          onKeyDown={event => { if (event.key === 'Enter' && !event.shiftKey && !event.nativeEvent.isComposing) { event.preventDefault(); event.currentTarget.form?.requestSubmit(); } }} />
        <small id="assistant-input-help">Up to 800 characters. Enter sends. Shift+Enter adds a line. Recent conversation stays available for 20 minutes of inactivity.</small>
        <div className="form-actions"><Button type="submit" disabled={busy || !question.trim() || !status.data?.configured}>{busy ? 'Preparing answer…' : 'Send question'}</Button></div>
      </form>
    </section>
  </main></SiteShell>;
}
