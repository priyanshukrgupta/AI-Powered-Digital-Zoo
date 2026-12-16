import { useEffect, useRef, useState } from 'react';
import { useQuery } from '@tanstack/react-query';
import { Link } from 'react-router-dom';
import { Camera, ImagePlus, ScanSearch } from 'lucide-react';
import { SiteShell } from '@/components/shared/site-shell';
import { Button } from '@/components/ui/button';
import { useAuth } from '@/modules/auth/auth-provider';
import { apiError } from '@/modules/auth/session';
import { http } from '@/services/http';
import { IdentificationInformation } from './identification-information';

interface Availability { installed: boolean; busy: boolean; supportedCategories: string[]; maxBytes: number }
interface Result { outcome: 'IDENTIFIED' | 'UNCERTAIN' | 'UNSUPPORTED'; label: string; message: string; category: string; zooStatus: string;
  species: { id: string; commonName: string; scientificName: string }[];
  animals: { id: string; name: string; commonName: string; scientificName: string }[] }
const MAX_BYTES = 5 * 1024 * 1024;

/** Browser processing is an optimisation; the server independently validates the actual image. */
export async function preparePhoto(file: File): Promise<File> {
  if (!['image/jpeg', 'image/png'].includes(file.type) || !file.size || file.size > MAX_BYTES)
    throw new Error('Choose a JPEG or PNG photo up to 5 MiB.');
  if (typeof createImageBitmap !== 'function') return file;
  const bitmap = await createImageBitmap(file, { imageOrientation: 'from-image' });
  try {
    if (bitmap.width < 64 || bitmap.height < 64 || bitmap.width * bitmap.height > 12_000_000 || Math.max(bitmap.width, bitmap.height) > 8192)
      throw new Error('Choose a photo at least 64 pixels on each side and no larger than 12 megapixels or 8192 pixels per side.');
    const ratio = Math.min(1, 1600 / Math.max(bitmap.width, bitmap.height));
    const canvas = document.createElement('canvas');
    canvas.width = Math.round(bitmap.width * ratio); canvas.height = Math.round(bitmap.height * ratio);
    const context = canvas.getContext('2d');
    if (!context) return file;
    context.fillStyle = '#fff'; context.fillRect(0, 0, canvas.width, canvas.height);
    context.drawImage(bitmap, 0, 0, canvas.width, canvas.height);
    const blob = await new Promise<Blob | null>(resolve => canvas.toBlob(resolve, file.type, .92));
    if (!blob || blob.size > MAX_BYTES) throw new Error('The prepared photo is too large. Choose a smaller image.');
    return new File([blob], file.type === 'image/png' ? 'animal-photo.png' : 'animal-photo.jpg', { type: file.type });
  } finally { bitmap.close(); }
}

export function IdentificationPage() {
  const { session } = useAuth();
  const [photo, setPhoto] = useState<File | null>(null);
  const [preview, setPreview] = useState('');
  const [camera, setCamera] = useState(false);
  const [cameraPending, setCameraPending] = useState(false);
  const [preparing, setPreparing] = useState(false);
  const [busy, setBusy] = useState(false);
  const [error, setError] = useState('');
  const [result, setResult] = useState<Result | null>(null);
  const video = useRef<HTMLVideoElement>(null);
  const stream = useRef<MediaStream | null>(null);
  const generation = useRef(0);
  const selection = useRef(0);
  const request = useRef<AbortController | null>(null);
  const picker = useRef<HTMLInputElement>(null);
  const status = useQuery({ queryKey: ['identification-status', session?.user.id], retry: false,
    queryFn: async () => (await http.get<Availability>('/api/v1/identification/status')).data });

  function stopCamera() {
    generation.current++;
    stream.current?.getTracks().forEach(track => track.stop()); stream.current = null;
    if (video.current) video.current.srcObject = null;
    setCamera(false); setCameraPending(false);
  }
  useEffect(() => {
    return () => { generation.current++; selection.current++; request.current?.abort(); stream.current?.getTracks().forEach(track => track.stop()); stream.current = null; };
  }, [session?.user.id]);
  useEffect(() => {
    setPhoto(null); setResult(null); setError(''); setBusy(false); setPreparing(false); setCamera(false); setCameraPending(false);
  }, [session?.user.id]);
  useEffect(() => {
    if (!photo) { setPreview(''); return; }
    const url = URL.createObjectURL(photo); setPreview(url);
    return () => URL.revokeObjectURL(url);
  }, [photo]);
  useEffect(() => { if (camera && video.current) video.current.srcObject = stream.current; }, [camera]);

  async function choose(file: File) {
    stopCamera(); const current = ++selection.current; setPreparing(true); setError(''); setResult(null);
    try { const next = await preparePhoto(file); if (current === selection.current) setPhoto(next); }
    catch (failure) { if (current === selection.current) setError(failure instanceof Error ? failure.message : 'This image could not be read. Choose another photo.'); }
    finally { if (current === selection.current) setPreparing(false); }
  }
  async function startCamera() {
    stopCamera(); setError(''); setResult(null);
    if (!window.isSecureContext) { setError('Camera access requires localhost or HTTPS. You can still upload a photo.'); return; }
    if (!navigator.mediaDevices?.getUserMedia) { setError('This browser has no camera support. Please upload a photo.'); return; }
    const current = generation.current; setCameraPending(true);
    try {
      const next = await navigator.mediaDevices.getUserMedia({ audio: false, video: { facingMode: { ideal: 'environment' }, width: { ideal: 1280 }, height: { ideal: 720 } } });
      if (current !== generation.current) { next.getTracks().forEach(track => track.stop()); return; }
      stream.current = next; setPhoto(null); setCamera(true);
    } catch (failure) {
      if (current !== generation.current) return;
      const name = failure instanceof DOMException ? failure.name : '';
      setError(name === 'NotAllowedError' || name === 'SecurityError'
        ? 'Camera permission was denied. Allow it in browser settings or upload a photo.'
        : name === 'NotFoundError' ? 'No camera was found. Please upload a photo.'
        : 'The camera could not be started. Close other camera apps or upload a photo.');
    } finally { if (current === generation.current) setCameraPending(false); }
  }
  async function capture() {
    const element = video.current;
    if (!element || !element.videoWidth || !element.videoHeight) { setError('The camera is not ready. Wait a moment and try again.'); return; }
    const current = generation.current;
    const ratio = Math.min(1, 1600 / Math.max(element.videoWidth, element.videoHeight));
    const canvas = document.createElement('canvas'); canvas.width = Math.round(element.videoWidth * ratio); canvas.height = Math.round(element.videoHeight * ratio);
    const context = canvas.getContext('2d');
    if (!context) { setError('Snapshots are unavailable in this browser. Please upload a photo.'); stopCamera(); return; }
    context.drawImage(element, 0, 0, canvas.width, canvas.height);
    const blob = await new Promise<Blob | null>(resolve => canvas.toBlob(resolve, 'image/jpeg', .92));
    if (current !== generation.current) return;
    stopCamera();
    if (!blob) { setError('The snapshot could not be captured. Please upload a photo.'); return; }
    await choose(new File([blob], 'animal-snapshot.jpg', { type: 'image/jpeg' }));
  }
  function remove() { selection.current++; request.current?.abort(); setBusy(false); setPhoto(null); setResult(null); setError(''); if (picker.current) picker.current.value = ''; }
  async function identify() {
    if (!photo || busy || preparing) return;
    const current = selection.current; const controller = new AbortController(); request.current = controller;
    setBusy(true); setError(''); setResult(null);
    const body = new FormData(); body.append('file', photo);
    try {
      const response = await http.post<Result>('/api/v1/identification', body, { signal: controller.signal, timeout: 20000 });
      if (current === selection.current && !controller.signal.aborted) setResult(response.data);
    } catch (failure) { if (current === selection.current && !controller.signal.aborted) setError(apiError(failure)); }
    finally { if (current === selection.current) setBusy(false); }
  }
  return <SiteShell><main id="main-content" className="content-width public-main identification-page">
    <div className="page-heading"><div><span className="eyebrow">DISCOVER WILDLIFE</span><h1>Identify an Animal</h1><p>Photograph one clearly visible animal in good light. Upload a photo or capture a single camera snapshot.</p></div><ScanSearch size={44} aria-hidden="true" /></div>
    <p className="assistance-note">Predictions recognise supported animal categories, not individual zoo animals or subspecies. Photos are processed locally on the zoo server, are not saved, and are not sent to an external AI provider.</p>
    {status.isPending && <p role="status">Checking identification availability…</p>}
    {status.error && <p role="alert" className="error-banner">{apiError(status.error)} <button className="text-link" onClick={() => void status.refetch()}>Check again</button></p>}
    {status.data && <p>Supported categories: {status.data.supportedCategories.join(', ')}. Predictions work independently of the zoo catalogue.</p>}
    {status.data && !status.data.installed && <p role="status" className="assistance-note">Identification is unavailable because its model is not installed. Please ask the zoo team or <Link to="/animals">explore the animal directory</Link>.</p>}
    <section className="panel" aria-labelledby="identification-photo-heading">
      <h2 id="identification-photo-heading">Choose your photo</h2>
      <label className="identification-file">JPEG or PNG photo (up to 5 MiB)<input ref={picker} type="file" accept="image/jpeg,image/png" disabled={busy || preparing} onChange={event => { const file = event.target.files?.[0]; if (file) void choose(file); event.target.value = ''; }} /></label>
      <div className="form-actions"><Button variant="outline" disabled={busy || preparing || cameraPending} onClick={() => void startCamera()}><Camera size={18} aria-hidden="true" />{photo ? 'Retake with camera' : 'Start camera'}</Button>
        {(camera || cameraPending) && <Button variant="outline" onClick={stopCamera}>Stop camera</Button>}</div>
      <small>Camera access normally requires localhost or HTTPS. Microphone access is never requested. Photo upload remains available.</small>
      {cameraPending && <p role="status">Waiting for camera permission…</p>}
      {camera && <div className="identification-preview"><video ref={video} autoPlay playsInline muted aria-label="Camera preview" /><Button onClick={() => void capture()}>Capture snapshot</Button></div>}
      {preparing && <p role="status">Preparing your photo…</p>}
      {preview && <figure className="identification-preview"><img src={preview} alt="Selected animal photo for identification" /><figcaption>Check that one animal is clearly visible. You can replace this photo using the chooser above.</figcaption></figure>}
      {photo && <div className="form-actions"><Button disabled={busy || preparing || !status.data?.installed} onClick={() => void identify()}><ImagePlus size={18} aria-hidden="true" />{busy ? 'Analysing photo…' : 'Identify animal'}</Button><Button variant="outline" disabled={busy} onClick={remove}>Remove photo</Button></div>}
      {busy && <p role="status">Analysing this snapshot. The first request may take a little longer while the model loads.</p>}
      {error && <div role="alert" className="error-banner"><p>{error}</p>{photo && <Button variant="outline" disabled={busy || preparing || !status.data?.installed} onClick={() => void identify()}>Retry identification</Button>}</div>}
    </section>
    {result && <section className="panel" aria-live="polite" aria-labelledby="identification-result-heading"><h2 id="identification-result-heading">{result.outcome === 'IDENTIFIED' ? `Prediction: ${result.label}` : result.outcome === 'UNSUPPORTED' ? 'Species not currently supported' : 'Unable to identify confidently'}</h2><p>{result.message}</p>
      <Link to="/animals">Explore the animal directory</Link></section>}
    {result?.outcome === 'IDENTIFIED' && result.category && <IdentificationInformation key={`${session?.user.id}:${result.category}`} category={result.category} accountId={session?.user.id || ''} />}
  </main></SiteShell>;
}
