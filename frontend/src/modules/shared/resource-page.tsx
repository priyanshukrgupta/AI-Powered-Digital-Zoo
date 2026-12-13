import { useEffect, useState, type ReactNode } from 'react';
import { useForm } from 'react-hook-form';
import { useQuery, useQueryClient } from '@tanstack/react-query';
import { z } from 'zod';
import { Link } from 'react-router-dom';
import { Plus, Search, X, ChevronLeft, ChevronRight, Pencil } from 'lucide-react';
import { AccountLayout } from '@/modules/auth/account-pages';
import { useAuth } from '@/modules/auth/auth-provider';
import { apiError } from '@/modules/auth/session';
import { http } from '@/services/http';
import { Button } from '@/components/ui/button';
import { loadReferenceOptions } from './reference-options';

export type Row = Record<string, unknown> & { id: string; version?: number };
export interface Page { items: Row[]; totalElements: number; page: number; size: number }
export interface Field { name: string; label: string; type?: 'text' | 'number' | 'date' | 'time' | 'datetime-local' | 'textarea' | 'select' | 'checkbox' | 'multiselect'; required?: boolean; max?: number; min?: number; options?: string[] | { value: string; label: string }[]; source?: string; sourceLabel?: string; initial?: string | number | boolean | string[]; step?: string; help?: string; empty?: { message: string; link?: { to: string; label: string } } }
export interface ResourceConfig { title: string; description: string; endpoint: string; readEndpoint?: string; permission?: string; columns: { key: string; label: string }[]; fields: Field[]; canEdit?: boolean; detail?: string; search?: boolean }
export const text = (value: unknown) => value == null ? '—' : typeof value === 'boolean' ? value ? 'Yes' : 'No' : String(value).replaceAll('_', ' ');
export function QueryState({ pending, error, empty }: { pending?: boolean; error?: unknown; empty?: boolean }) { return <>{pending && <p className="empty-state" role="status">Loading records…</p>}{error && <p className="error-banner" role="alert">{apiError(error)}</p>}{empty && !pending && !error && <div className="empty-state"><strong>No records yet</strong><p>Records will appear here when they are added.</p></div>}</>; }

function ReferenceField({ field, value, onChange }: { field: Field; value: unknown; onChange: (value: string | string[]) => void }) {
  const query = useQuery({ queryKey: ['reference', field.source], queryFn: () => loadReferenceOptions<Row>(field.source!), refetchOnWindowFocus: 'always' });
  return <>
    <select required={field.required} multiple={field.type === 'multiselect'} value={value as string | string[] || (field.type === 'multiselect' ? [] : '')} onChange={event => onChange(field.type === 'multiselect' ? Array.from(event.target.selectedOptions, option => option.value) : event.target.value)}>
      {field.type !== 'multiselect' && <option value="">Choose {field.label.toLowerCase()}</option>}
      {query.data?.map(row => <option key={row.id} value={row.id}>{text(row[field.sourceLabel || 'name'])}</option>)}
    </select>
    <QueryState pending={query.isPending} error={query.error} />
    {query.isSuccess && query.data.length === 0 && field.empty && <small role="status">
      {field.empty.message}{' '}
      {field.empty.link && <Link className="text-link" to={field.empty.link.to} target="_blank" rel="noopener noreferrer">{field.empty.link.label}</Link>}
    </small>}
  </>;
}
export function RecordForm({ fields, initial, onSubmit, onCancel, label = 'Save record' }: { fields: Field[]; initial?: Row; onSubmit: (values: Record<string, unknown>) => Promise<void>; onCancel?: () => void; label?: string }) {
  const { register, handleSubmit, reset, watch, setValue, formState } = useForm<Record<string, unknown>>(); const [error, setError] = useState('');
  useEffect(() => { reset(Object.fromEntries(fields.map(field => { let value = initial?.[field.name] ?? field.initial ?? (field.type === 'checkbox' ? false : field.type === 'multiselect' ? [] : ''); if (field.type === 'datetime-local' && value) { const date = new Date(String(value)); value = new Date(date.getTime() - date.getTimezoneOffset() * 60000).toISOString().slice(0, 16); } return [field.name, value]; }))); }, [fields, initial, reset]);
  return <form className="record-form" onSubmit={handleSubmit(async input => { setError(''); const shape: Record<string, z.ZodType> = {}; for (const field of fields) { let rule: z.ZodType; if (field.type === 'checkbox') rule = z.boolean(); else if (field.type === 'multiselect') rule = z.array(z.string()).max(100); else if (field.type === 'number') { let number = z.number().finite(); if (field.min != null) number = number.min(field.min); if (field.max != null) number = number.max(field.max); rule = field.required ? number : number.nullable(); } else { let string = z.string().trim().max(field.max ?? 10000); if (field.required) string = string.min(1, `${field.label} is required`); rule = !field.required && (field.type === 'date' || field.type === 'datetime-local' || !!field.source) ? string.nullable() : string; } shape[field.name] = rule; }
    const values = Object.fromEntries(fields.map(field => { let value = input[field.name]; if (field.type === 'number') value = value === '' || value == null ? null : Number(value); if (field.type === 'datetime-local' && value) value = new Date(String(value)).toISOString(); if ((field.type === 'date' || field.type === 'datetime-local' || (field.source && !field.required)) && !value) value = null; return [field.name, value]; }));
    const result = z.object(shape).safeParse(values); if (!result.success) { setError(result.error.issues.map(issue => `${issue.path.join('.')}: ${issue.message}`).join('; ')); return; }
    try { await onSubmit({ ...result.data, ...(initial?.version != null ? { version: initial.version } : {}) }); } catch (failure) { setError(apiError(failure)); }
  })}>
    {fields.map(field => <label key={field.name} className={field.type === 'textarea' ? 'wide-field' : ''}>
      <span>{field.label}{field.required && <span aria-hidden="true"> *</span>}</span>
      {field.source
        ? <ReferenceField field={field} value={watch(field.name)} onChange={value => setValue(field.name, value)} />
        : (field.type === 'select' || field.type === 'multiselect')
          ? <select {...register(field.name)} multiple={field.type === 'multiselect'} required={field.required}><option value="">Choose…</option>{field.options?.map(option => typeof option === 'string' ? <option key={option} value={option}>{text(option)}</option> : <option key={option.value} value={option.value}>{option.label}</option>)}</select>
          : field.type === 'textarea'
            ? <textarea {...register(field.name)} required={field.required} maxLength={field.max ?? 10000} rows={4} />
            : <input {...register(field.name)} type={field.type || 'text'} required={field.required} min={field.min} max={field.type === 'number' ? field.max : undefined} maxLength={field.type === 'number' ? undefined : field.max ?? 255} step={field.step || (field.type === 'number' ? 'any' : undefined)} />}
      {field.help && <small>{field.help}</small>}
    </label>)}
    {error && <p className="error-banner wide-field" role="alert">{error}</p>}<div className="form-actions wide-field"><Button disabled={formState.isSubmitting} type="submit">{formState.isSubmitting ? 'Saving…' : label}</Button>{onCancel && <Button variant="outline" type="button" onClick={onCancel}>Cancel</Button>}</div>
  </form>;
}
export function ResourcePage({ config, children }: { config: ResourceConfig; children?: ReactNode }) {
  const { session } = useAuth(); const cache = useQueryClient(); const [page, setPage] = useState(0); const [search, setSearch] = useState(''); const [editing, setEditing] = useState<Row | 'new' | null>(null); const [notice, setNotice] = useState(''); const [error, setError] = useState('');
  const canWrite = !config.permission || session?.user.permissions.includes(config.permission);
  const query = useQuery({ queryKey: ['records', config.endpoint, page, search, session?.user.id], queryFn: async () => { const { data } = await http.get(config.readEndpoint || config.endpoint, { params: { page, size: 20, ...(config.search !== false ? { search } : {}) } }); return (Array.isArray(data) ? { items: data, totalElements: data.length, page: 0, size: data.length } : data) as Page; } });
  async function edit(row: Row) { try { const { data } = await http.get(`${config.endpoint}/${row.id}`); setEditing(data); } catch (failure) { setError(apiError(failure)); } }
  return <AccountLayout><div className="page-heading"><div><span className="eyebrow">ZOO OPERATIONS</span><h1>{config.title}</h1><p className="page-description">{config.description}</p></div>{canWrite && <Button onClick={() => setEditing('new')}><Plus size={17} />Add record</Button>}</div>{notice && <p className="success-banner" role="status">{notice}</p>}{error && <p className="error-banner" role="alert">{error}</p>}
    {editing && <section className="panel editor-panel"><div className="page-heading"><h2>{editing === 'new' ? 'New record' : 'Edit record'}</h2><button aria-label="Close editor" onClick={() => setEditing(null)}><X /></button></div><RecordForm fields={config.fields} initial={editing === 'new' ? undefined : editing} onCancel={() => setEditing(null)} onSubmit={async values => { if (editing === 'new') await http.post(config.endpoint, values); else await http.put(`${config.endpoint}/${editing.id}`, values); setEditing(null); setNotice('Record saved.'); await cache.invalidateQueries({ queryKey: ['records'] }); await cache.invalidateQueries({ queryKey: ['reference'] }); }} /></section>}
    <section className="panel">{config.search !== false && <label className="search-field"><Search size={18} /><input aria-label={`Search ${config.title.toLowerCase()}`} placeholder={`Search ${config.title.toLowerCase()}…`} value={search} maxLength={120} onChange={event => { setSearch(event.target.value); setPage(0); }} /></label>}<QueryState pending={query.isPending} error={query.error} empty={query.data?.items.length === 0} />{query.data && query.data.items.length > 0 && <><div className="table-scroll"><table><thead><tr>{config.columns.map(column => <th key={column.key}>{column.label}</th>)}<th><span className="sr-only">Actions</span></th></tr></thead><tbody>{query.data.items.map(row => <tr key={row.id}>{config.columns.map(column => <td key={column.key}>{text(row[column.key])}</td>)}<td className="row-actions">{config.detail && <Link className="text-link" to={`${config.detail}/${row.id}`}>Details</Link>}{canWrite && config.canEdit !== false && <button aria-label={`Edit ${text(row.name || row.commonName || row.id)}`} onClick={() => void edit(row)}><Pencil size={16} /></button>}</td></tr>)}</tbody></table></div><div className="pagination"><span>{query.data.totalElements} records · Page {page + 1}</span><div><Button variant="outline" aria-label="Previous page" disabled={page === 0} onClick={() => setPage(page - 1)}><ChevronLeft size={17} /></Button><Button variant="outline" aria-label="Next page" disabled={(page + 1) * 20 >= query.data.totalElements} onClick={() => setPage(page + 1)}><ChevronRight size={17} /></Button></div></div></>}</section>{children}</AccountLayout>;
}
