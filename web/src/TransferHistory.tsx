import { useEffect, useRef, useState } from 'react';
import { api, type Detail, type Receipt } from './api';
import { ReceiptView } from './Payments';

type Row = Receipt & {createdAt: string};
type Filters = {status: string; from: string; to: string};
export function TransferHistory({refresh = 0, onOpen}: {refresh?: number; onOpen?: (id: string) => void}) {
  const [filters, setFilters] = useState<Filters>({status:'', from:'', to:''});
  const [rows, setRows] = useState<Row[]>([]);
  const [cursor, setCursor] = useState('');
  const [detail, setDetail] = useState<Detail | null>(null);
  const [busy, setBusy] = useState(false);
  const [error, setError] = useState('');
  const [updated, setUpdated] = useState('');
  const [attempt, setAttempt] = useState(0);
  const heading = useRef<HTMLHeadingElement>(null);
  useEffect(() => {
    let active = true;
    setBusy(true); setError(''); setCursor(''); setDetail(null);
    const params = new URLSearchParams({limit:'20'});
    for (const [key, value] of Object.entries(filters)) if(value) params.set(key, value);
    api<Row[]>(`/transfers?${params}`).then(items => {
      if (!active) return;
      setRows(items); const last = items.at(-1); setCursor(items.length === 20 && last ? `${last.createdAt}~${last.id}` : '');
      setUpdated(new Date().toISOString());
    }).catch((e: Error) => { if(active) setError(e.message); }).finally(() => { if(active) setBusy(false); });
    return () => { active = false; };
  }, [filters, refresh, attempt]);
  async function more() {
    setBusy(true); setError('');
    try {
      const params = new URLSearchParams({limit:'20', cursor});
      for(const [key,value] of Object.entries(filters)) if(value) params.set(key,value);
      const items = await api<Row[]>(`/transfers?${params}`);
      setRows(previous => [...previous, ...items]); const last = items.at(-1);
      setCursor(items.length === 20 && last ? `${last.createdAt}~${last.id}` : '');
    } catch(e) { setError((e as Error).message); } finally { setBusy(false); }
  }
  async function inspect(id: string) {
    if(onOpen) { onOpen(id); return; }
    setBusy(true); setError('');
    try { setDetail(await api<Detail>(`/transfers/${id}`)); }
    catch(e) { setError((e as Error).message); } finally { setBusy(false); }
  }
  return <section aria-label="Transfer history"><h2 ref={heading} tabIndex={-1}>Transfer history</h2>
    <form onSubmit={event => {event.preventDefault(); const data=new FormData(event.currentTarget); setFilters({status:String(data.get('status')),from:String(data.get('from')),to:String(data.get('to'))});}}>
      <label>Transfer status<select name="status" defaultValue=""><option value="">All statuses</option><option value="POSTED">Posted</option><option value="PENDING_REVIEW">Pending review</option><option value="REJECTED">Rejected</option></select></label>
      <label>Transfers from (UTC)<input name="from" type="date"/></label><label>Transfers through (UTC)<input name="to" type="date"/></label>
      <button disabled={busy}>Filter transfers</button><button type="button" disabled={busy} onClick={() => setAttempt(x => x+1)}>Refresh transfers</button>
    </form>
    {busy && <p role="status">Loading transfers…</p>}{error && <p role="alert">{error} Previously loaded results may be out of date.</p>}
    {updated && <p>Last updated <time>{new Date(updated).toLocaleString('en-GB', {timeZone:'UTC'})} UTC</time></p>}
    {detail && <><ReceiptView detail={detail} onOpen={inspect} busy={busy}/><button onClick={() => {setDetail(null); heading.current?.focus();}}>Back to transfer history</button></>}
    {!busy && !error && !rows.length && <p>No transfers match these filters.</p>}
    <ul className="activity">{rows.map(item => <li key={item.id}><span>€{item.amount} · {item.status.replaceAll('_',' ')}</span><button disabled={busy} onClick={() => inspect(item.id)}>Open {item.reference}</button></li>)}</ul>
    {cursor && <button disabled={busy} onClick={more}>Load more transfers</button>}
  </section>;
}
