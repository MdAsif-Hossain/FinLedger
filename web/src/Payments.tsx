import { FormEvent, useEffect, useRef, useState } from 'react';
import { Account, api, ApiError, command, Detail, Receipt } from './api';
import { formatCents } from './money';
type Draft = { fromAccountId: string; toAccountId: string; amount: string; currency: 'EUR' };
type Pending = { key: string; draft: Draft };
const cents = (amount: string) => BigInt(amount.replace('.', ''));

export function Payments({ accounts, csrf, userId, changed }: {accounts: Account[]; csrf: string; userId: string; changed: () => void}) {
  const storage = `finledger:${userId}:pending`;
  const [pending, setPending] = useState<Pending | null>(() => {
    try { return JSON.parse(sessionStorage.getItem(storage) ?? 'null') as Pending | null; } catch { return null; }
  });
  const [review, setReview] = useState<Draft | null>(null);
  const [receipt, setReceipt] = useState<Detail | null>(null);
  const [error, setError] = useState('');
  const [busy, setBusy] = useState(false);
  const [replay, setReplay] = useState(false);
  useEffect(() => {
    const id = sessionStorage.getItem(`${storage}:receipt`);
    if (!id || pending) return;
    let active = true;
    api<Detail>(`/transfers/${encodeURIComponent(id)}`).then(detail => { if (active) setReceipt(detail); })
      .catch((e: Error) => { if (active) setError(e.message); });
    return () => { active = false; };
  }, [storage]);
  async function show(id: string) {
    const detail = await api<Detail>(`/transfers/${id}`);
    sessionStorage.setItem(`${storage}:receipt`, id);
    setReceipt(detail); setPending(null); setReview(null); sessionStorage.removeItem(storage); changed();
  }
  async function openLinked(id: string) {
    setBusy(true); setError(''); setReplay(false);
    try { await show(id); } catch(e) { setError((e as Error).message); }
    finally { setBusy(false); }
  }
  async function submit(request: Pending, retry = false) {
    setBusy(true); setError('');
    try {
      sessionStorage.setItem(storage, JSON.stringify(request)); setPending(request);
      const result = await command<Receipt>('/transfers', request.draft, csrf, request.key);
      setReplay(retry); await show(result.id);
    } catch (e) {
      const failure = e as Error;
      if (e instanceof ApiError && [400, 403, 409, 422].includes(e.status)) {
        setError(failure.message); setPending(null); sessionStorage.removeItem(storage);
      } else setError("We couldn't confirm the transfer. Check its status or retry safely.");
    } finally { setBusy(false); }
  }
  async function check() {
    if (!pending) return;
    setBusy(true); setError('');
    try {
      const result = await api<{id: string}>('/transfer-requests/current', { headers: { 'Idempotency-Key': pending.key } });
      setReplay(true); await show(result.id);
    } catch (e) { setError(e instanceof ApiError && e.status === 404 ? 'No committed result is visible yet. Keep this request and retry safely.' : (e as Error).message); }
    finally { setBusy(false); }
  }
  function prepare(event: FormEvent<HTMLFormElement>) {
    event.preventDefault(); setError('');
    const form = new FormData(event.currentTarget);
    const draft: Draft = { fromAccountId: String(form.get('from')), toAccountId: String(form.get('to')), amount: String(form.get('amount')), currency: 'EUR' };
    if (!/^(?:0|[1-9][0-9]{0,4})\.[0-9]{2}$/.test(draft.amount) || cents(draft.amount) < 1n || cents(draft.amount) > 1000000n) { setError('Enter an amount from 0.01 to 10000.00 with exactly two decimal places.'); return; }
    if (draft.fromAccountId === draft.toAccountId) { setError('Choose two different accounts.'); return; }
    setReview(draft);
  }
  const source = review && accounts.find(account => account.id === review.fromAccountId);
  return <section id="transfer" aria-label="New transfer"><h2>New transfer</h2>
    {error && <p role="alert" className="error">{error}</p>}
    {receipt ? <><ReceiptView detail={receipt} onOpen={openLinked} busy={busy}/>{replay && <p role="status">This transfer was already recorded. No additional money moved.</p>}<button disabled={busy} onClick={() => { setReceipt(null); setReplay(false); sessionStorage.removeItem(`${storage}:receipt`); }}>Start another transfer</button></> :
      pending ? <><p role="status">A transfer request needs confirmation. Its original key is retained across reloads.</p><p>€{pending.draft.amount}</p><div className="actions"><button disabled={busy} onClick={check}>Check transfer</button><button disabled={busy} onClick={() => submit(pending, true)}>Retry safely</button></div></> :
      review ? <><h3>Review transfer</h3><p>€{review.amount} from {source?.alias} to {accounts.find(a => a.id === review.toAccountId)?.alias}.</p>
        {source && <p>Balance after posting: €{formatCents(cents(source.balance) - cents(review.amount))} (subject to server validation)</p>}
        <div className="actions"><button disabled={busy} onClick={() => submit({key: crypto.randomUUID(), draft: review})}>Confirm transfer</button><button disabled={busy} onClick={() => setReview(null)}>Edit transfer</button></div></> :
      <form onSubmit={prepare}><label>From account<select name="from">{accounts.map(a => <option key={a.id} value={a.id}>{a.alias} · €{a.balance}</option>)}</select></label>
        <label>To account<select name="to" defaultValue={accounts[1]?.id}>{accounts.map(a => <option key={a.id} value={a.id}>{a.alias}</option>)}</select></label>
        <label>Amount in EUR<input name="amount" inputMode="decimal" required placeholder="75.00" autoComplete="off" maxLength={8}/></label>
        <button disabled={busy || accounts.length < 2}>Review transfer</button></form>}
  </section>;
}

export function ReceiptView({ detail, onOpen, busy = false }: {detail: Detail; onOpen: (id: string) => void; busy?: boolean}) {
  const [copied, setCopied] = useState(false);
  const heading = useRef<HTMLHeadingElement>(null);
  useEffect(() => { setCopied(false); heading.current?.focus(); }, [detail.id]);
  return <article aria-label="Transfer receipt" aria-busy={busy}><h3 ref={heading} tabIndex={-1}>Transfer receipt</h3><p className="balance">€{detail.amount}</p>
    <p><strong>{detail.status === 'PENDING_REVIEW' ? 'Pending review · no funds moved' : detail.status === 'REJECTED' ? 'Rejected · no funds moved' : 'Posted'}</strong></p>
    <p className="reference">{detail.reference}</p><button onClick={async () => { try { await navigator.clipboard.writeText(detail.reference); setCopied(true); } catch { setCopied(false); } }}>Copy reference</button>{copied && <span role="status"> Copied</span>}
    <p>Created {new Date(detail.createdAt).toLocaleString('en-GB', {timeZone:'UTC'})} UTC</p>
    {detail.risk.map((risk, index) => <p key={index}>Risk: {risk.result} {risk.reason_codes || 'No rule flags'}</p>)}
    <ol>{detail.timeline.map((event, index) => <li key={index}>{event.action} · {event.outcome} · {event.actor} · {new Date(event.occurred_at).toLocaleString('en-GB', {timeZone:'UTC'})} UTC</li>)}</ol>
    {detail.entries.length > 0 && <><h4>Ledger entries</h4><ul className="activity">{detail.entries.map((entry,index) => <li key={index}><span>{entry.accountAlias}</span><span className="amount">€{entry.amount}</span></li>)}</ul><p>These entries belong to this receipt. Corrections have separate receipts and entries.</p></>}
    {detail.originalTransferId && <div><p>Corrects transfer {detail.originalTransferId}</p><button disabled={busy} onClick={() => onOpen(detail.originalTransferId!)}>Open original receipt</button></div>}
    {detail.reversals.map(reversal => <div key={reversal.id}><p>Reversed by {reversal.id}. The original history is preserved.</p><button disabled={busy} onClick={() => onOpen(reversal.id)}>Open reversal receipt</button></div>)}
  </article>;
}
