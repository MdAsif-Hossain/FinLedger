import { useEffect, useState } from 'react';
import { api, ApiError, command, Detail, Receipt } from './api';
import { ReceiptView } from './Payments';
import { Reconciliation } from './Reconciliation';
import { Audit } from './Audit';

type PendingOperation = {path: string; body: Record<string, string>; key: string};
export function Operations({csrf, userId}: {csrf: string; userId: string}) {
  const storage = `finledger:${userId}:operation`;
  const [pending, setPending] = useState<PendingOperation | null>(() => {
    try { return JSON.parse(sessionStorage.getItem(storage) ?? 'null') as PendingOperation | null; } catch { return null; }
  });
  const [queue, setQueue] = useState<(Receipt & {reasonCodes: string})[]>([]);
  const [transfers, setTransfers] = useState<Receipt[]>([]);
  const [detail, setDetail] = useState<Detail | null>(null);
  const [amount, setAmount] = useState('');
  const [reason, setReason] = useState('REVIEW_ACCEPTED');
  const [error, setError] = useState('');
  const [busy, setBusy] = useState(false);
  const [attempt, setAttempt] = useState(0);
  const [confirmReverse, setConfirmReverse] = useState(false);
  useEffect(() => {
    let active = true;
    Promise.all([api<(Receipt & {reasonCodes: string})[]>('/operations/reviews'), api<Receipt[]>('/transfers')])
      .then(([reviews, recent]) => { if (active) { setQueue(reviews); setTransfers(recent); } })
      .catch((e: Error) => { if (active) setError(e.message); });
    return () => { active = false; };
  }, [attempt]);
  async function inspect(id: string) {
    setError(''); setBusy(true); setConfirmReverse(false); setAmount('');
    try { setDetail(await api<Detail>(`/transfers/${id}`)); } catch(e) { setError((e as Error).message); }
    finally { setBusy(false); }
  }
  async function act(decision: string) {
    if (!detail) return;
    if (pending) { setError('Resolve the retained operation before starting another.'); return; }
    const operation: PendingOperation = decision === 'REVERSE' ? {path:`/transfers/${detail.id}/reversals`, body:{reasonCode:'CUSTOMER_REQUEST'}, key:crypto.randomUUID()} :
      {path:`/transfers/${detail.id}/decisions`, body:{decision, reasonCode:reason, confirmedAmount:amount}, key:crypto.randomUUID()};
    sessionStorage.setItem(storage, JSON.stringify(operation)); setPending(operation);
    await perform(operation);
  }
  async function perform(operation: PendingOperation) {
    setBusy(true); setError('');
    try {
      const result = await command<Receipt>(operation.path, operation.body, csrf, operation.key);
      sessionStorage.removeItem(storage); setPending(null);
      await inspect(result.id); setAttempt(x => x + 1);
    } catch(e) {
      setError((e as Error).message);
      if (e instanceof ApiError && [400,403,404,409,422].includes(e.status)) { sessionStorage.removeItem(storage); setPending(null); setAttempt(x => x + 1); }
    }
    finally { setBusy(false); }
  }
  return <><p className="eyebrow">Operations</p><h1>Review and investigate</h1>{error && <p role="alert" className="error">{error}</p>}
    {pending && <section><p role="status">An operation needs confirmation. Its original key is retained.</p><button disabled={busy} onClick={() => perform(pending)}>Retry operation safely</button></section>}
    <button disabled={busy} onClick={() => setAttempt(x => x + 1)}>Refresh operations</button>
    <section id="reviews"><h2>Pending review</h2>{!queue.length && <p>No transfers are waiting for review.</p>}
      <ul className="activity">{queue.map(item => <li key={item.id}><div><strong>€{item.amount}</strong><p>{item.reasonCodes}</p></div><button disabled={busy} onClick={() => inspect(item.id)}>Review {item.reference}</button></li>)}</ul>
    </section>
    {detail && <section><ReceiptView detail={detail} onOpen={inspect} busy={busy}/>
      {detail.status === 'PENDING_REVIEW' && <><label>Confirm amount in EUR<input value={amount} onChange={e => setAmount(e.target.value)} inputMode="decimal"/></label>
        <label>Reason<select value={reason} onChange={e => setReason(e.target.value)}><option>REVIEW_ACCEPTED</option><option>REVIEW_DECLINED</option><option>CUSTOMER_REQUEST</option></select></label>
        <div className="actions"><button disabled={busy || amount !== detail.amount} onClick={() => act('APPROVE')}>Approve transfer</button><button disabled={busy || amount !== detail.amount} onClick={() => act('REJECT')}>Reject transfer</button></div></>}
      {detail.status === 'POSTED' && !detail.originalTransferId && !detail.reversals.length && <>{confirmReverse ? <><p>Return the full €{detail.amount}. This creates a separate correction and preserves the original.</p><button disabled={busy} onClick={() => act('REVERSE')}>Confirm full reversal</button></> : <button disabled={busy} onClick={() => setConfirmReverse(true)}>Reverse transfer</button>}</>}
    </section>}
    <section><h2>Recent transfers</h2><ul className="activity">{transfers.map(item => <li key={item.id}><span>€{item.amount} · {item.status}</span><button disabled={busy} onClick={() => inspect(item.id)}>Open {item.reference}</button></li>)}</ul></section>
    <Reconciliation csrf={csrf} inspect={inspect}/>
    <Audit/>
  </>;
}
