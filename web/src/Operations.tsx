import { useEffect, useState } from 'react';
import { api, command, Detail, Receipt } from './api';
import { ReceiptView } from './Payments';
import { Reconciliation } from './Reconciliation';

export function Operations({csrf}: {csrf: string}) {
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
    setBusy(true); setError('');
    try {
      const result = decision === 'REVERSE' ? await command<Receipt>(`/transfers/${detail.id}/reversals`, {reasonCode:'CUSTOMER_REQUEST'}, csrf, crypto.randomUUID()) :
        await command<Receipt>(`/transfers/${detail.id}/decisions`, {decision, reasonCode:reason, confirmedAmount:amount}, csrf, crypto.randomUUID());
      await inspect(result.id); setAttempt(x => x + 1);
    } catch(e) { setError((e as Error).message); }
    finally { setBusy(false); }
  }
  return <><p className="eyebrow">Operations</p><h1>Review and investigate</h1>{error && <p role="alert" className="error">{error}</p>}
    <button disabled={busy} onClick={() => setAttempt(x => x + 1)}>Refresh operations</button>
    <section><h2>Pending review</h2>{!queue.length && <p>No transfers are waiting for review.</p>}
      <ul className="activity">{queue.map(item => <li key={item.id}><div><strong>€{item.amount}</strong><p>{item.reasonCodes}</p></div><button disabled={busy} onClick={() => inspect(item.id)}>Review {item.reference}</button></li>)}</ul>
    </section>
    {detail && <section><ReceiptView detail={detail}/>
      {detail.status === 'PENDING_REVIEW' && <><label>Confirm amount in EUR<input value={amount} onChange={e => setAmount(e.target.value)} inputMode="decimal"/></label>
        <label>Reason<select value={reason} onChange={e => setReason(e.target.value)}><option>REVIEW_ACCEPTED</option><option>REVIEW_DECLINED</option><option>CUSTOMER_REQUEST</option></select></label>
        <div className="actions"><button disabled={busy || amount !== detail.amount} onClick={() => act('APPROVE')}>Approve transfer</button><button disabled={busy || amount !== detail.amount} onClick={() => act('REJECT')}>Reject transfer</button></div></>}
      {detail.status === 'POSTED' && !detail.originalTransferId && !detail.reversals.length && <>{confirmReverse ? <><p>Return the full €{detail.amount}. This creates a separate correction and preserves the original.</p><button disabled={busy} onClick={() => act('REVERSE')}>Confirm full reversal</button></> : <button disabled={busy} onClick={() => setConfirmReverse(true)}>Reverse transfer</button>}</>}
    </section>}
    <section><h2>Recent transfers</h2><ul className="activity">{transfers.map(item => <li key={item.id}><span>€{item.amount} · {item.status}</span><button disabled={busy} onClick={() => inspect(item.id)}>Open {item.reference}</button></li>)}</ul></section>
    <Reconciliation csrf={csrf} inspect={inspect}/>
  </>;
}
