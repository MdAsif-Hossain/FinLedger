import { FormEvent, useState } from 'react';
import { api } from './api';
type Event = {id: string; target: string; actor: string; action: string; outcome: string; reference: string; occurred_at: string; trace_id: string};
export function Audit({inspect}: {inspect: (id: string) => void}) {
  const [rows, setRows] = useState<Event[]>([]);
  const [reference, setReference] = useState('');
  const [error, setError] = useState('');
  const [searched, setSearched] = useState(false);
  const [offset, setOffset] = useState(0);
  const [busy, setBusy] = useState(false);
  async function load(event?: FormEvent, next = 0) {
    event?.preventDefault(); setError(''); setBusy(true);
    try { setRows(await api<Event[]>(`/operations/audit?reference=${encodeURIComponent(reference)}&offset=${next}`)); setOffset(next); setSearched(true); }
    catch(e) { setError((e as Error).message); }
    finally { setBusy(false); }
  }
  return <section id="audit"><h2>Audit trail</h2><form onSubmit={load}><label>Transfer reference<input disabled={busy} value={reference} onChange={event => setReference(event.target.value)} maxLength={80}/></label><button disabled={busy}>Search audit</button></form>
    {busy && <p role="status">Loading audit events…</p>}
    {error && <p role="alert">{error}</p>}{searched && !rows.length && <p>No audit events match this search.</p>}
    <ul className="activity">{rows.map(row => <li key={row.id}><div><strong>{row.action} · {row.outcome}</strong><p>{row.actor} · {new Date(row.occurred_at).toLocaleString('en-GB', {timeZone:'UTC'})} UTC</p><p className="reference">{row.reference}</p>{row.reference && <button disabled={busy} onClick={() => inspect(row.target)}>Open audit receipt {row.reference}</button>}<details><summary>Correlation ID</summary>{row.trace_id}</details></div></li>)}</ul>
    <div className="actions">{offset > 0 && <button disabled={busy} onClick={() => load(undefined, Math.max(0, offset - 20))}>Previous events</button>}{rows.length === 20 && <button disabled={busy} onClick={() => load(undefined, offset + 20)}>Next events</button>}</div>
  </section>;
}
