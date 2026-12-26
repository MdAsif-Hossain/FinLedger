import { useEffect, useState } from 'react';
import { api, ApiError, command, Detail, Receipt } from './api';
import { ReceiptView } from './Payments';
import { Reconciliation } from './Reconciliation';
import { Audit } from './Audit';
import { TransferHistory } from './TransferHistory';

type PendingOperation = {path: string; body: Record<string, string>; key: string};
export function Operations({csrf, userId}: {csrf: string; userId: string}) {
  const storage = `finledger:${userId}:operation`;
  const [pending, setPending] = useState<PendingOperation | null>(() => {
    try { return JSON.parse(sessionStorage.getItem(storage) ?? 'null') as PendingOperation | null; } catch { return null; }
  });
  const [queue, setQueue] = useState<(Receipt & {reasonCodes: string})[]>([]);
  const [queueLoading, setQueueLoading] = useState(true);
  const [metrics, setMetrics] = useState<{reviewBacklog: number; riskUnavailable: number; reconciliationExceptions: number} | null>(null);
  const [detail, setDetail] = useState<Detail | null>(null);
  const [amount, setAmount] = useState('');
  const [reason, setReason] = useState('REVIEW_ACCEPTED');
  const [error, setError] = useState('');
  const [busy, setBusy] = useState(false);
  const [attempt, setAttempt] = useState(0);
  const [confirmReverse, setConfirmReverse] = useState(false);
  useEffect(() => {
    let active = true;
    setQueueLoading(true);
    Promise.all([api<(Receipt & {reasonCodes: string})[]>('/operations/reviews'), api<{reviewBacklog:number; riskUnavailable:number; reconciliationExceptions:number}>('/operations/metrics')])
      .then(([reviews, currentMetrics]) => { if (active) { setQueue(reviews); setMetrics(currentMetrics); } })
      .catch((e: Error) => { if (active) setError(e.message); })
      .finally(() => { if(active) setQueueLoading(false); });
    return () => { active = false; };
  }, [attempt]);
  async function inspect(id: string) {
    setError(''); setBusy(true); setDetail(null); setConfirmReverse(false); setAmount('');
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
    <button disabled={busy || queueLoading} onClick={() => {setError(''); setAttempt(x => x + 1);}}>Refresh operations</button>
    {metrics && <section aria-label="Operational counts"><h2>Operational counts</h2><dl><dt>Awaiting review</dt><dd>{metrics.reviewBacklog}</dd><dt>Unavailable risk assessments recorded</dt><dd>{metrics.riskUnavailable}</dd><dt>Statement exceptions recorded</dt><dd>{metrics.reconciliationExceptions}</dd></dl><p>Database counts at the last refresh. Historical counts include resolved cases.</p></section>}
    <section id="reviews"><h2>Pending review</h2>{queueLoading && <p role="status">Loading review queue…</p>}{!queueLoading && !queue.length && !error && <p>No transfers are waiting for review.</p>}
      <ul className="activity">{queue.map(item => <li key={item.id}><div><strong>€{item.amount}</strong><p>{item.reasonCodes}</p></div><button disabled={busy} onClick={() => inspect(item.id)}>Review {item.reference}</button></li>)}</ul>
    </section>
    {detail && <section><ReceiptView detail={detail} onOpen={inspect} busy={busy}/>
      {detail.status === 'PENDING_REVIEW' && <><label>Confirm amount in EUR<input value={amount} onChange={e => setAmount(e.target.value)} inputMode="decimal"/></label>
        <label>Reason<select value={reason} onChange={e => setReason(e.target.value)}><option>REVIEW_ACCEPTED</option><option>REVIEW_DECLINED</option><option>CUSTOMER_REQUEST</option></select></label>
        <div className="actions"><button disabled={busy || amount !== detail.amount || reason === 'REVIEW_DECLINED'} onClick={() => act('APPROVE')}>Approve transfer</button><button disabled={busy || amount !== detail.amount || reason === 'REVIEW_ACCEPTED'} onClick={() => act('REJECT')}>Reject transfer</button></div></>}
      {detail.status === 'POSTED' && !detail.originalTransferId && !detail.reversals.length && <>{confirmReverse ? <><p>Return the full €{detail.amount}. This creates a separate correction and preserves the original.</p><button disabled={busy} onClick={() => act('REVERSE')}>Confirm full reversal</button></> : <button disabled={busy} onClick={() => setConfirmReverse(true)}>Reverse transfer</button>}</>}
    </section>}
    <TransferHistory refresh={attempt} onOpen={inspect}/>
    <Reconciliation csrf={csrf} inspect={inspect}/>
    <Audit inspect={inspect}/>
  </>;
}
