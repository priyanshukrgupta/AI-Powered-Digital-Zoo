import { useState } from 'react';
import { useQuery, useQueryClient } from '@tanstack/react-query';
import { Button } from '@/components/ui/button';
import { apiError } from '@/modules/auth/session';
import { AnimalVideos } from '@/modules/visitor/discovery-pages';
import { http } from '@/services/http';

export function AnimalVideoEditor({ animalId }: { animalId: string }) {
  const [file, setFile] = useState<File | undefined>();const [title, setTitle] = useState('');
  const [error, setError] = useState('');const [notice, setNotice] = useState('');const [busy, setBusy] = useState(false);
  const cache = useQueryClient();
  const videos = useQuery({ queryKey: ['animal-videos', animalId], queryFn: async () => (await http.get<{ id: string; title: string }[]>(`/api/v1/animals/${animalId}/videos`)).data });
  return <section className="panel"><h2>Published animal videos</h2><p>Upload an MP4 or WebM clip under 25 MB. Published clips appear on the public animal profile and habitat-video page.</p>
    {error && <p role="alert" className="error-banner">{error}</p>}{notice && <p role="status" className="success-banner">{notice}</p>}
    <AnimalVideos animalId={animalId} />
    {videos.data?.map(video => <p key={video.id}><Button variant="outline" disabled={busy} onClick={async () => {
      if (!window.confirm(`Archive the public video “${video.title}”?`)) return;
      setBusy(true);setError('');try { await http.delete(`/api/v1/animals/${animalId}/videos/${video.id}`);await cache.invalidateQueries({ queryKey: ['animal-videos', animalId] }); } catch (failure) { setError(apiError(failure)); } finally { setBusy(false); }
    }}>Archive video · {video.title}</Button></p>)}
    <form className="record-form" onSubmit={async event => {
      event.preventDefault();if (!file) return;setError('');setNotice('');
      if (file.size > 25 * 1024 * 1024) { setError('Choose a video under 25 MB.');return; }
      setBusy(true);try {
        const body = new FormData();body.append('file', file);body.append('title', title);
        await http.post(`/api/v1/animals/${animalId}/videos`, body);setNotice('Video published.');setTitle('');setFile(undefined);
        await cache.invalidateQueries({ queryKey: ['animal-videos', animalId] });
      } catch (failure) { setError(apiError(failure)); } finally { setBusy(false); }
    }}><label>Video clip<input type="file" accept="video/mp4,video/webm" required onChange={event => setFile(event.target.files?.[0])} /></label><label>Video title<input required maxLength={180} value={title} onChange={event => setTitle(event.target.value)} /></label><div className="form-actions wide-field"><Button disabled={busy}>Publish video</Button></div></form>
  </section>;
}
