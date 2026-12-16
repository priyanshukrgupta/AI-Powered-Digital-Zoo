import { act, render, screen, waitFor } from '@testing-library/react';
import userEvent from '@testing-library/user-event';
import { MemoryRouter } from 'react-router-dom';
import { afterEach, beforeEach, expect, it, vi } from 'vitest';
import { AppProviders } from '@/app/providers';
import { setSession, type User } from '@/modules/auth/session';
import { http } from '@/services/http';
import { IdentificationPage, preparePhoto } from './identification-page';

const visitor: User = { id: 'identification-visitor', email: 'visitor@example.test', displayName: 'Visitor', phone: null, preferredLanguage: 'en', status: 'ACTIVE', roles: ['VISITOR'], permissions: [], directPermissions: [], version: 0 };
const accepted = { outcome: 'IDENTIFIED', category: 'lion', zooStatus: 'NOT_REQUESTED', label: 'Lion', message: 'This is a category prediction, not an individual identity.', species: [], animals: [] };
const zooResult = { status: 'AVAILABLE', species: [{ id: 'species', commonName: 'Lion', scientificName: 'Panthera leo' }], animals: [{ id: 'catalogue-id', name: 'Catalogue Lion', commonName: 'Lion', scientificName: 'Panthera leo', enclosureName: 'Lion enclosure', locationName: 'North habitat', locationId: 'location' }], educationStatus: 'AVAILABLE', education: [{ animalId: 'catalogue-id', title: 'Our lion', description: 'Published zoo education about this animal.' }] };
const generalResult = { status: 'AVAILABLE', category: 'lion', title: 'Lion', text: 'A controlled general reference description, independent of zoo records.', sourceName: 'Wikipedia', sourceUrl: 'https://en.wikipedia.org/wiki/Lion', license: 'Creative Commons Attribution-Share Alike 4.0', licenseUrl: 'https://creativecommons.org/licenses/by-sa/4.0/deed.en', attribution: 'Wikipedia contributors. Plain-text introductory excerpt.', revisionId: 12345, revisionAt: '2026-12-14T00:00:00Z', retrievedAt: '2026-12-15T00:00:00Z', cached: true };
const availability = { installed: true, busy: false, supportedCategories: ['Lion', 'Tiger', 'Elephant', 'Macaw', 'Cattle', 'Zebra', 'Bear', 'Crocodilian', 'Ostrich'], maxBytes: 5242880 };
function lookup(url: string) { return { data: url.includes('/general/') ? generalResult : url.includes('/zoo/') ? zooResult : availability }; }
const file = () => new File(['test fixture bytes'], 'lion.jpg', { type: 'image/jpeg' });
const createDescriptor = Object.getOwnPropertyDescriptor(URL, 'createObjectURL');
const revokeDescriptor = Object.getOwnPropertyDescriptor(URL, 'revokeObjectURL');
const mediaDescriptor = Object.getOwnPropertyDescriptor(navigator, 'mediaDevices');
const stop = vi.fn();
const media = vi.fn();
function app() { return render(<AppProviders bootstrapSession={false}><MemoryRouter><IdentificationPage /></MemoryRouter></AppProviders>); }
beforeEach(() => {
  setSession({ user: visitor, accessToken: 'fixture-token', expiresAt: Date.now() + 600000 });
  vi.spyOn(http, 'get').mockImplementation(async url => lookup(String(url)));
  Object.defineProperty(URL, 'createObjectURL', { configurable: true, value: vi.fn(() => 'blob:fixture-photo') });
  Object.defineProperty(URL, 'revokeObjectURL', { configurable: true, value: vi.fn() });
  Object.defineProperty(navigator, 'mediaDevices', { configurable: true, value: { getUserMedia: media } });
  media.mockReset(); stop.mockReset(); media.mockResolvedValue({ getTracks: () => [{ stop }] });
  vi.stubGlobal('isSecureContext', true); vi.stubGlobal('createImageBitmap', undefined);
});
afterEach(() => {
  vi.restoreAllMocks(); vi.unstubAllGlobals(); setSession(null);
  if (createDescriptor) Object.defineProperty(URL, 'createObjectURL', createDescriptor); else Reflect.deleteProperty(URL, 'createObjectURL');
  if (revokeDescriptor) Object.defineProperty(URL, 'revokeObjectURL', revokeDescriptor); else Reflect.deleteProperty(URL, 'revokeObjectURL');
  if (mediaDescriptor) Object.defineProperty(navigator, 'mediaDevices', mediaDescriptor); else Reflect.deleteProperty(navigator, 'mediaDevices');
});
it('uploads a transient photo and shows category prediction, scientific catalogue details and animal links', async () => {
  const post = vi.spyOn(http, 'post').mockResolvedValue({ data: accepted }); const view = app();
  expect(media).not.toHaveBeenCalled();
  await userEvent.upload(screen.getByLabelText(/JPEG or PNG photo/), file());
  await screen.findByAltText('Selected animal photo for identification');
  await userEvent.click(screen.getByRole('button', { name: 'Identify animal' }));
  expect(await screen.findByRole('heading', { name: 'Prediction: Lion' })).toBeInTheDocument();
  expect((await screen.findAllByText('Panthera leo')).length).toBeGreaterThan(0);
  expect(await screen.findByRole('link', { name: 'Catalogue Lion' })).toHaveAttribute('href', '/animals/catalogue-id');
  expect(await screen.findByRole('heading', { name: 'About this animal' })).toBeInTheDocument();
  expect(screen.getByRole('heading', { name: 'In our zoo' })).toBeInTheDocument();
  expect(screen.getByText('Published zoo education about this animal.')).toBeInTheDocument();
  expect(screen.getByRole('link', { name: 'Source: Wikipedia' })).toHaveAttribute('rel', 'noopener noreferrer');
  expect(post).toHaveBeenCalledWith('/api/v1/identification', expect.any(FormData), expect.objectContaining({ timeout: 20000, signal: expect.any(AbortSignal) }));
  const sent = post.mock.calls[0][1] as FormData; expect(sent.get('file')).toBeInstanceOf(File);
  const revoke = vi.mocked(URL.revokeObjectURL); view.unmount(); expect(revoke).toHaveBeenCalledWith('blob:fixture-photo');
});
it('keeps upload available after camera permission is denied', async () => {
  media.mockRejectedValue(new DOMException('Permission denied', 'NotAllowedError')); app();
  await userEvent.click(screen.getByRole('button', { name: 'Start camera' }));
  expect(await screen.findByRole('alert')).toHaveTextContent('Camera permission was denied');
  await userEvent.upload(screen.getByLabelText(/JPEG or PNG photo/), file());
  expect(await screen.findByRole('button', { name: 'Identify animal' })).toBeEnabled();
});
it('captures only on demand without microphone and stops camera tracks after snapshot', async () => {
  vi.spyOn(HTMLCanvasElement.prototype, 'getContext').mockReturnValue({ drawImage: vi.fn() } as unknown as CanvasRenderingContext2D);
  vi.spyOn(HTMLCanvasElement.prototype, 'toBlob').mockImplementation(callback => callback(new Blob(['snapshot'], { type: 'image/jpeg' })));
  app(); await userEvent.click(screen.getByRole('button', { name: 'Start camera' }));
  const preview = await screen.findByLabelText('Camera preview');
  Object.defineProperties(preview, { videoWidth: { value: 640 }, videoHeight: { value: 480 } });
  expect(media).toHaveBeenCalledWith(expect.objectContaining({ audio: false, video: expect.objectContaining({ facingMode: { ideal: 'environment' } }) }));
  await userEvent.click(screen.getByRole('button', { name: 'Capture snapshot' }));
  expect(await screen.findByAltText('Selected animal photo for identification')).toBeInTheDocument();
  expect(stop).toHaveBeenCalledTimes(1); expect(screen.queryByLabelText('Camera preview')).not.toBeInTheDocument();
});
it('stops streams opened after navigation and cleans up a running preview', async () => {
  let resolve!: (value: unknown) => void; media.mockImplementation(() => new Promise(done => { resolve = done; }));
  const view = app(); await userEvent.click(screen.getByRole('button', { name: 'Start camera' })); view.unmount();
  await act(async () => resolve({ getTracks: () => [{ stop }] })); expect(stop).toHaveBeenCalledTimes(1);
});
it('releases active camera when stopped and photo preview when removed', async () => {
  app(); await userEvent.click(screen.getByRole('button', { name: 'Start camera' })); await screen.findByLabelText('Camera preview');
  await userEvent.click(screen.getByRole('button', { name: 'Stop camera' })); expect(stop).toHaveBeenCalledTimes(1);
  await userEvent.upload(screen.getByLabelText(/JPEG or PNG photo/), file()); await screen.findByAltText('Selected animal photo for identification');
  await userEvent.click(screen.getByRole('button', { name: 'Remove photo' }));
  expect(screen.queryByAltText('Selected animal photo for identification')).not.toBeInTheDocument();
  expect(URL.revokeObjectURL).toHaveBeenCalledWith('blob:fixture-photo');
});
it('shows uncertainty and safe provider failures with a retry using the retained photo', async () => {
  const post = vi.spyOn(http, 'post').mockRejectedValueOnce({ isAxiosError: true, response: { data: { detail: 'Identification is busy. Please retry shortly.' } } }).mockResolvedValue({ data: { outcome: 'UNCERTAIN', label: '', message: 'Photograph one clearly visible animal.', species: [], animals: [] } });
  app(); await userEvent.upload(screen.getByLabelText(/JPEG or PNG photo/), file()); await screen.findByAltText('Selected animal photo for identification');
  await userEvent.click(screen.getByRole('button', { name: 'Identify animal' }));
  expect(await screen.findByRole('alert')).toHaveTextContent('Identification is busy');
  await userEvent.click(screen.getByRole('button', { name: 'Retry identification' }));
  expect(await screen.findByRole('heading', { name: 'Unable to identify confidently' })).toBeInTheDocument(); expect(post).toHaveBeenCalledTimes(2);
  expect(screen.queryByText('Explore matching zoo animals')).not.toBeInTheDocument();
});
it('shows unsupported results and missing-model state without pretending success', async () => {
  vi.spyOn(http, 'post').mockResolvedValue({ data: { outcome: 'UNSUPPORTED', label: '', message: 'Species not supported.', species: [], animals: [] } });
  app(); await userEvent.upload(screen.getByLabelText(/JPEG or PNG photo/), file()); await screen.findByAltText('Selected animal photo for identification');
  await userEvent.click(screen.getByRole('button', { name: 'Identify animal' }));
  expect(await screen.findByRole('heading', { name: 'Species not currently supported' })).toBeInTheDocument();
  expect(vi.mocked(http.get).mock.calls.some(call => String(call[0]).includes('/general/') || String(call[0]).includes('/zoo/'))).toBe(false);
});
it('handles insecure and unsupported camera environments without requesting access', async () => {
  vi.stubGlobal('isSecureContext', false); app();
  await userEvent.click(screen.getByRole('button', { name: 'Start camera' }));
  expect(await screen.findByRole('alert')).toHaveTextContent('localhost or HTTPS'); expect(media).not.toHaveBeenCalled();
});
it('disables inference when assets are missing but retains photo selection', async () => {
  vi.mocked(http.get).mockResolvedValue({ data: { installed: false, supportedCategories: [], busy: false } }); app();
  expect(await screen.findByText(/model is not installed/)).toBeInTheDocument();
  await userEvent.upload(screen.getByLabelText(/JPEG or PNG photo/), file());
  expect(await screen.findByRole('button', { name: 'Identify animal' })).toBeDisabled();
});
it('validates size and releases browser decoding resources during resizing', async () => {
  await expect(preparePhoto(new File(['x'], 'bad.gif', { type: 'image/gif' }))).rejects.toThrow('JPEG or PNG');
  await expect(preparePhoto(new File([new Uint8Array(5242881)], 'big.jpg', { type: 'image/jpeg' }))).rejects.toThrow('5 MiB');
  const close = vi.fn(); const bitmap = vi.fn().mockResolvedValue({ width: 2000, height: 1000, close }); vi.stubGlobal('createImageBitmap', bitmap);
  const drawImage = vi.fn(); vi.spyOn(HTMLCanvasElement.prototype, 'getContext').mockReturnValue({ drawImage, fillRect: vi.fn() } as unknown as CanvasRenderingContext2D);
  vi.spyOn(HTMLCanvasElement.prototype, 'toBlob').mockImplementation(callback => callback(new Blob(['prepared'], { type: 'image/jpeg' })));
  expect((await preparePhoto(file())).name).toBe('animal-photo.jpg'); expect(close).toHaveBeenCalledTimes(1);
  expect(bitmap).toHaveBeenCalledWith(expect.any(File), { imageOrientation: 'from-image' });
  expect(drawImage).toHaveBeenCalledWith(expect.anything(), 0, 0, 1600, 800);
});
it('clears the image and stops camera resources when the signed-in account changes', async () => {
  app(); await userEvent.click(screen.getByRole('button', { name: 'Start camera' })); await screen.findByLabelText('Camera preview');
  act(() => setSession({ user: { ...visitor, id: 'another-account' }, accessToken: 'other', expiresAt: Date.now() + 600000 }));
  await waitFor(() => expect(stop).toHaveBeenCalledTimes(1)); expect(screen.queryByLabelText('Camera preview')).not.toBeInTheDocument();
});

async function identifyPhoto(label = 'Lion') {
  await userEvent.upload(screen.getByLabelText(/JPEG or PNG photo/), file());
  await screen.findByAltText('Selected animal photo for identification');
  await userEvent.click(screen.getByRole('button', { name: 'Identify animal' }));
  await screen.findByRole('heading', { name: `Prediction: ${label}` });
}
it('keeps a prediction and external description when no matching animal is listed', async () => {
  vi.spyOn(http, 'post').mockResolvedValue({ data: accepted });
  vi.mocked(http.get).mockImplementation(async url => String(url).includes('/zoo/') ? { data: { status: 'NO_MATCHES', animals: [], species: [], education: [] } } : lookup(String(url)));
  app(); await identifyPhoto();
  expect(await screen.findByText('No matching animal currently listed in this zoo.')).toBeInTheDocument();
  expect(await screen.findByText(generalResult.text)).toBeInTheDocument();
  expect(screen.getByRole('heading', { name: 'Prediction: Lion' })).toBeInTheDocument();
});
it('keeps independent zoo information available while general information loads and fails', async () => {
  const post = vi.spyOn(http, 'post').mockResolvedValue({ data: accepted });
  let fail!: (reason: unknown) => void;
  vi.mocked(http.get).mockImplementation(url => String(url).includes('/general/') ? new Promise((_resolve, reject) => { fail = reject; }) : Promise.resolve(lookup(String(url))));
  app(); await identifyPhoto();
  expect(await screen.findByRole('link', { name: 'Catalogue Lion' })).toBeInTheDocument();
  expect(screen.getByText('Loading sourced general information…')).toBeInTheDocument();
  expect(screen.getByRole('button', { name: 'Identify animal' })).toBeEnabled();
  await act(async () => fail(new Error('Provider unavailable')));
  expect(await screen.findByText('General information temporarily unavailable.')).toBeInTheDocument();
  expect(screen.getByRole('heading', { name: 'Prediction: Lion' })).toBeInTheDocument();expect(post).toHaveBeenCalledTimes(1);
});
it('keeps prediction and sourced general information when the zoo lookup fails', async () => {
  vi.spyOn(http, 'post').mockResolvedValue({ data: accepted });
  vi.mocked(http.get).mockImplementation(async url => { if (String(url).includes('/zoo/')) throw new Error('Database unavailable'); return lookup(String(url)); });
  app(); await identifyPhoto();
  expect(await screen.findByText('Zoo information temporarily unavailable.')).toBeInTheDocument();
  expect(await screen.findByText(generalResult.text)).toBeInTheDocument();
  expect(screen.queryByText('No matching animal currently listed in this zoo.')).not.toBeInTheDocument();
});
it('retries only general information and labels stale source text without rendering HTML', async () => {
  const post = vi.spyOn(http, 'post').mockResolvedValue({ data: accepted });let attempts = 0;
  vi.mocked(http.get).mockImplementation(async url => String(url).includes('/general/')
    ? { data: ++attempts === 1 ? { status: 'UNAVAILABLE' } : { ...generalResult, status: 'STALE', text: '<script>untrusted reference text</script>' } }
    : lookup(String(url)));
  app(); await identifyPhoto(); await userEvent.click(await screen.findByRole('button', { name: 'Retry general information' }));
  expect(await screen.findByText(/Previously cached description/)).toBeInTheDocument();
  expect(screen.getByText('<script>untrusted reference text</script>')).toBeInTheDocument();
  expect(document.querySelector('script')).toBeNull();expect(post).toHaveBeenCalledTimes(1);
  expect(screen.getByRole('link', { name: 'Creative Commons Attribution-Share Alike 4.0' })).toHaveAttribute('href', generalResult.licenseUrl);
});
it('does not request general or zoo descriptions for an uncertain prediction', async () => {
  vi.spyOn(http, 'post').mockResolvedValue({ data: { ...accepted, outcome: 'UNCERTAIN', category: '', label: '' } });
  app(); await userEvent.upload(screen.getByLabelText(/JPEG or PNG photo/), file()); await screen.findByAltText('Selected animal photo for identification');
  await userEvent.click(screen.getByRole('button', { name: 'Identify animal' }));
  await screen.findByRole('heading', { name: 'Unable to identify confidently' });
  expect(screen.queryByRole('heading', { name: 'About this animal' })).not.toBeInTheDocument();
  expect(vi.mocked(http.get).mock.calls.some(call => /\/(general|zoo)\//.test(String(call[0])))).toBe(false);
});

it('shows cattle from the expanded status list with a sourced description and no listed zoo match', async () => {
  vi.spyOn(http, 'post').mockResolvedValue({ data: { ...accepted, category: 'cattle', label: 'Cattle' } });
  vi.mocked(http.get).mockImplementation(async url => ({ data: String(url).includes('/general/')
    ? { ...generalResult, category: 'cattle', title: 'Cattle', sourceUrl: 'https://en.wikipedia.org/wiki/Cattle', text: 'Controlled sourced description for the predicted Cattle category.' }
    : String(url).includes('/zoo/') ? { status: 'NO_MATCHES', species: [], animals: [], education: [], educationStatus: 'NOT_APPLICABLE' } : availability }));
  app(); await identifyPhoto('Cattle');
  expect(await screen.findByRole('heading', { name: 'Prediction: Cattle' })).toBeInTheDocument();
  expect(await screen.findByText('No matching animal currently listed in this zoo.')).toBeInTheDocument();
  expect(await screen.findByText('Controlled sourced description for the predicted Cattle category.')).toBeInTheDocument();
  expect(screen.getByRole('link', { name: 'Source: Wikipedia' })).toHaveAttribute('href', 'https://en.wikipedia.org/wiki/Cattle');
  expect(screen.getByText(/Lion, Tiger, Elephant, Macaw, Cattle, Zebra, Bear, Crocodilian, Ostrich/)).toBeInTheDocument();
});

it('retains cattle and the no-match result when its general reference is unavailable', async () => {
  vi.spyOn(http, 'post').mockResolvedValue({ data: { ...accepted, category: 'cattle', label: 'Cattle' } });
  vi.mocked(http.get).mockImplementation(async url => ({ data: String(url).includes('/general/') ? { status: 'UNAVAILABLE' }
    : String(url).includes('/zoo/') ? { status: 'NO_MATCHES', species: [], animals: [], education: [], educationStatus: 'NOT_APPLICABLE' } : availability }));
  app(); await identifyPhoto('Cattle');
  expect(await screen.findByText('General information temporarily unavailable.')).toBeInTheDocument();
  expect(screen.getByRole('heading', { name: 'Prediction: Cattle' })).toBeInTheDocument();
  expect(await screen.findByText('No matching animal currently listed in this zoo.')).toBeInTheDocument();
});
