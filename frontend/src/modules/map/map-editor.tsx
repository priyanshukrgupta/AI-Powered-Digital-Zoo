import { useRef, useState } from 'react';
import { useQuery, useQueryClient } from '@tanstack/react-query';
import { Button } from '@/components/ui/button';
import { useAuth } from '@/modules/auth/auth-provider';
import { apiError } from '@/modules/auth/session';
import { QueryState, ResourcePage } from '@/modules/shared/resource-page';
import { catalog } from '@/modules/zoo/catalog-config';
import { http } from '@/services/http';

interface EditableLandmark {
  id: string; code: string; name: string; kind: string; x: number; y: number;
  description?: string; accessible: boolean; active: boolean; version: number;
}

export function MapPositionEditor() {
  const { session } = useAuth();
  const allowed = !!session?.user.roles.includes('ADMIN') && session.user.permissions.includes('map.manage');
  const landmarks = useQuery({ queryKey: ['map-editor-landmarks'], enabled: allowed, queryFn: async () => (await http.get<EditableLandmark[]>('/api/v1/map/locations')).data });
  const [draft, setDraft] = useState<EditableLandmark | null>(null);
  const [busy, setBusy] = useState(false);
  const [error, setError] = useState('');
  const [notice, setNotice] = useState('');
  const dragging = useRef<string | null>(null);
  const cache = useQueryClient();
  const original = landmarks.data?.find(node => node.id === draft?.id);
  const dirty = !!draft && !!original && (Number(draft.x) !== Number(original.x) || Number(draft.y) !== Number(original.y));
  if (!allowed) return null;

  function select(node: EditableLandmark) {
    if (dirty && draft?.id !== node.id && !window.confirm('Discard this unsaved landmark position?')) return;
    setDraft({ ...node, x: Number(node.x), y: Number(node.y) });setError('');setNotice('');
  }
  function position(x: number, y: number) {
    setDraft(value => value && { ...value, x: Math.round(Math.max(0, Math.min(100, x)) * 100) / 100, y: Math.round(Math.max(0, Math.min(100, y)) * 100) / 100 });
    setNotice('');
  }
  return <section className="panel map-position-editor"><h2>Arrange the zoo map</h2><p>Select a landmark, then drag its marker, use the arrow keys or enter coordinates. Save each position when ready.</p>
    <QueryState pending={landmarks.isPending} error={landmarks.error} empty={landmarks.data?.length === 0} />
    <div className="map-canvas"><svg viewBox="0 0 1000 720" role="group" aria-label="Zoo landmark position editor" onPointerMove={event => {
      if (!dragging.current || !draft || busy) return;
      const transform = event.currentTarget.getScreenCTM();if (!transform) return;
      const point = event.currentTarget.createSVGPoint();point.x = event.clientX;point.y = event.clientY;
      const local = point.matrixTransform(transform.inverse());position((local.x - 50) / 9, (local.y - 50) / 6.2);
    }} onPointerUp={() => { dragging.current = null; }} onPointerCancel={() => { dragging.current = null; }}>
      <rect width="1000" height="720" rx="20" fill="#f0f4e8" />
      {landmarks.data?.map(node => {
        const display = draft?.id === node.id ? draft : node;
        return <g key={node.id} transform={`translate(${Number(display.x) * 9 + 50},${Number(display.y) * 6.2 + 50})`} role="button" tabIndex={busy ? -1 : 0} aria-label={`Position ${node.name}`} aria-pressed={draft?.id === node.id} className="map-landmark" onClick={() => { if (!busy && draft?.id !== node.id) select(node); }} onPointerDown={event => {
          if (busy || (dirty && draft?.id !== node.id)) return;
          if (draft?.id !== node.id) select(node);
          dragging.current = node.id;event.currentTarget.setPointerCapture(event.pointerId);
        }} onKeyDown={event => {
          if (busy) return;
          if (event.key === 'Enter' || event.key === ' ') { event.preventDefault();if (draft?.id !== node.id) select(node);return; }
          if (draft?.id !== node.id || !['ArrowLeft', 'ArrowRight', 'ArrowUp', 'ArrowDown'].includes(event.key)) return;
          event.preventDefault();position(draft.x + (event.key === 'ArrowLeft' ? -1 : event.key === 'ArrowRight' ? 1 : 0), draft.y + (event.key === 'ArrowUp' ? -1 : event.key === 'ArrowDown' ? 1 : 0));
        }}><circle r={draft?.id === node.id ? 20 : 15} fill={draft?.id === node.id ? '#a66d2d' : '#315b3e'} stroke="#fff" strokeWidth="3" /><text y="36" textAnchor="middle" fill="#25432e" fontSize="15">{node.name}</text></g>;
      })}
    </svg></div>
    <label>Landmark to position<select value={draft?.id || ''} disabled={busy} onChange={event => { const node = landmarks.data?.find(value => value.id === event.target.value);if (node) select(node); }}><option value="">Choose landmark</option>{landmarks.data?.map(node => <option key={node.id} value={node.id}>{node.name}</option>)}</select></label>
    {draft && <form className="record-form" onSubmit={async event => {
      event.preventDefault();setBusy(true);setError('');setNotice('');
      try {
        const { data } = await http.put<EditableLandmark>(`/api/v1/map/locations/${draft.id}`, {
          code: draft.code,
          name: draft.name,
          kind: draft.kind,
          x: draft.x,
          y: draft.y,
          description: draft.description,
          accessible: draft.accessible,
          active: draft.active,
          version: draft.version,
        });
        setDraft({ ...data, x: Number(data.x), y: Number(data.y) });
        await Promise.all(['map-editor-landmarks', 'public', 'records', 'reference', 'discovery-zones'].map(key => cache.invalidateQueries({ queryKey: [key] })));
        setNotice('Landmark position saved.');
      } catch (failure) { setError(apiError(failure)); } finally { setBusy(false); }
    }}><label>Horizontal coordinate<input type="number" min="0" max="100" step="0.01" required disabled={busy} value={draft.x} onChange={event => position(Number(event.target.value), draft.y)} /></label><label>Vertical coordinate<input type="number" min="0" max="100" step="0.01" required disabled={busy} value={draft.y} onChange={event => position(draft.x, Number(event.target.value))} /></label><div className="action-row wide-field"><Button disabled={busy || !dirty}>Save landmark position</Button><Button type="button" variant="outline" disabled={busy} onClick={async () => { setDraft(null);setError('');setNotice('');await landmarks.refetch(); }}>Discard & reload</Button></div></form>}
    {error && <p role="alert" className="error-banner">{error}</p>}{notice && <p role="status" className="success-banner">{notice}</p>}
  </section>;
}

export function MapLandmarksPage() { return <ResourcePage config={catalog.landmarks}><MapPositionEditor /></ResourcePage>; }
