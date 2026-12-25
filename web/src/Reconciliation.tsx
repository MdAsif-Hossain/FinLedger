import { FormEvent, useState } from 'react';
import { api } from './api';
type ExceptionRow = {reference: string; category: string; expectedAmount: string | null; receivedAmount: string | null; transferId: string | null};
type Report = {id: string; digest: string; reference_count: number; matched_count: number; exception_count: number; exceptions: ExceptionRow[]};
const guidance: Record<string, string> = {
  AMOUNT_MISMATCH: 'Compare the original receipt with the statement amount. Ask for a corrected statement if its amount is wrong.',
  MISSING_EXTERNAL: 'Check the statement booking window and whether the processor omitted this reference.',
  UNKNOWN_EXTERNAL: 'Verify the external reference and booking window. No internal posting exists for this item.',
  DUPLICATE_EXTERNAL: 'Ask the statement provider to resolve the repeated reference. It is classified once.',
};
export function Reconciliation({csrf, inspect}: {csrf: string; inspect: (id: string) => void}) {
  const [report, setReport] = useState<Report | null>(null);
  const [filter, setFilter] = useState('ALL');
  const [error, setError] = useState('');
  const [busy, setBusy] = useState(false);
  async function upload(event: FormEvent<HTMLFormElement>) {
    event.preventDefault(); setError(''); setBusy(true);
    const form = new FormData(event.currentTarget);
    form.set('start', `${form.get('start')}T00:00:00Z`);
    form.set('end', `${form.get('end')}T00:00:00Z`);
    try {
      const result = await api<{id: string}>('/operations/reconciliations', { method: 'POST', headers: {'X-CSRF-TOKEN':csrf}, body:form });
      setReport(await api<Report>(`/operations/reconciliations/${result.id}`));
    } catch(e) { setError((e as Error).message); }
    finally { setBusy(false); }
  }
  return <section id="reconciliation"><h2>Reconcile a statement</h2><p>Compare independent records. Importing a statement never changes balances.</p>
    <form onSubmit={upload}><label>Statement CSV<input name="file" type="file" accept=".csv,text/csv" required/></label>
      <label>Booking window start (UTC)<input name="start" type="date" defaultValue="2026-01-02" required/></label>
      <label>Booking window end, exclusive (UTC)<input name="end" type="date" defaultValue="2026-01-03" required/></label>
      <button disabled={busy}>{busy ? 'Comparing…' : 'Import statement'}</button></form>
    {error && <p role="alert" className="error">{error}</p>}
    {report && <><h3>Statement report</h3><p role="status">{report.reference_count} references · {report.matched_count} matched · {report.exception_count} exceptions</p>
      <p className="reference">Report {report.id}</p><details><summary>Source digest</summary><p className="reference">{report.digest}</p></details>
      <label>Exception filter<select value={filter} onChange={e => setFilter(e.target.value)}><option value="ALL">All exceptions</option>{Object.keys(guidance).map(category => <option key={category}>{category}</option>)}</select></label>
      {report.exceptions.filter(row => filter === 'ALL' || row.category === filter).map(row => <article key={row.reference} className="exception"><h4>{row.reference} · {row.category}</h4>
        <dl><dt>Internal amount</dt><dd>{row.expectedAmount === null ? 'No internal item' : `€${row.expectedAmount}`}</dd><dt>Statement amount</dt><dd>{row.receivedAmount === null ? 'Not supplied' : `€${row.receivedAmount}`}</dd></dl>
        <p>{guidance[row.category]}</p>{row.transferId && <button onClick={() => inspect(row.transferId!)}>Open internal {row.reference}</button>}
      </article>)}
    </>}
  </section>;
}
