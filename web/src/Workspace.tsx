import { FormEvent, useEffect, useRef, useState } from 'react';
import { Payments, ReceiptView } from './Payments';
import { Operations } from './Operations';
import { TransferHistory } from './TransferHistory';
import { api, type Account, type Detail } from './api';
import type { components } from './generated/api';

type User = { id: string; login: string; role: 'CUSTOMER' | 'ANALYST' };
type Session = { csrfToken: string; user: User | null };
type Entry = components['schemas']['Entry'];
type Page = { items: Entry[]; nextCursor: string };
const money = (value: string) => `€${value}`;

export function Workspace() {
  const [session, setSession] = useState<Session | null>(null);
  const [error, setError] = useState('');
  const [busy, setBusy] = useState(false);
  const [attempt, setAttempt] = useState(0);
  useEffect(() => {
    const expired = () => { setSession(null); setError('Your session has expired. Sign in again.'); setAttempt(x => x + 1); };
    window.addEventListener('finledger:session-expired', expired);
    return () => window.removeEventListener('finledger:session-expired', expired);
  }, []);
  useEffect(() => {
    let active = true;
    fetch('/api/v1/session', { cache: 'no-store' }).then(async response => {
      if (!response.ok) throw new Error('The server is unavailable. Try again.');
      const data: Session = await response.json();
      if (active) { setSession(data); setError(''); }
    }).catch((e: Error) => { if (active) setError(e.message); });
    return () => { active = false; };
  }, [attempt]);
  const refreshSession = async () => {
    const response = await fetch('/api/v1/session', { cache: 'no-store' });
    if (!response.ok) throw new Error('Unable to refresh your session. Reload to try again.');
    setSession(await response.json());
  };
  const expire = () => { setSession(null); setError('Your session has expired. Sign in again.'); setAttempt(x => x + 1); };
  async function login(event: FormEvent<HTMLFormElement>) {
    event.preventDefault();
    if (!session) return;
    setBusy(true); setError('');
    const form = new FormData(event.currentTarget);
    try {
      const response = await fetch('/api/v1/session', { method: 'POST', headers: { 'X-CSRF-TOKEN': session.csrfToken },
        body: new URLSearchParams({ username: String(form.get('username')), password: String(form.get('password')) }) });
      if (!response.ok) throw new Error(response.status === 401 ? 'The username or password is incorrect.' : 'Sign-in failed. Refresh and try again.');
      await refreshSession();
    } catch (e) { setError((e as Error).message); }
    finally { setBusy(false); }
  }
  async function logout() {
    if (!session) return;
    setBusy(true); setError('');
    try {
      const response = await fetch('/api/v1/session', { method: 'DELETE', headers: { 'X-CSRF-TOKEN': session.csrfToken } });
      if (!response.ok) throw new Error('Sign-out could not be confirmed. Try again.');
      sessionStorage.clear();
      setSession(null);
      await refreshSession();
    } catch (e) { setError((e as Error).message); }
    finally { setBusy(false); }
  }
  return <><a className="skip" href="#main">Skip to content</a><header><strong>FinLedger</strong><span>Sandbox · simulated EUR</span>
    {session?.user && <div>{session.user.login} <button onClick={logout} disabled={busy}>Sign out</button></div>}</header>
    {session?.user && <nav className="sidebar" aria-label="Workspace">{session.user.role === 'CUSTOMER' ? <><a href="#overview">Overview</a><a href="#transfer">New transfer</a><a href="#activity">Activity</a></> : <><a href="#reviews">Reviews</a><a href="#reconciliation">Reconciliation</a><a href="#audit">Audit</a></>}</nav>}
    <main id="main" className={session?.user ? 'signed-in' : ''}>{error && <p role="alert" className="error">{error}</p>}
      {!session ? <><p role="status">{error ? 'Connection unavailable' : 'Connecting…'}</p><button onClick={() => setAttempt(x => x + 1)}>Retry connection</button></> :
        !session.user ? <section><p className="eyebrow">Your local sandbox</p><h1>Sign in to FinLedger</h1>
          <p>Inspect accounts and follow the record of each simulated payment.</p>
          <form onSubmit={login}><label>Demo user<select name="username"><option value="mina">Mina · customer</option><option value="leo">Leo · customer</option><option value="sam">Sam · operations</option><option value="alex">Alex · operations</option></select></label>
          <label>Local demo password<input name="password" type="password" required autoComplete="current-password" maxLength={72}/></label>
          <p>Use the generated DEMO_PASSWORD from your local configuration.</p><button disabled={busy}>{busy ? 'Signing in…' : 'Sign in'}</button></form></section> :
          session.user.role === 'CUSTOMER' ? <Accounts key={session.user.id} onExpired={expire} csrf={session.csrfToken} userId={session.user.id}/> :
            <Operations key={session.user.id} csrf={session.csrfToken} userId={session.user.id}/>}
    </main></>;
}

function Accounts({ onExpired, csrf, userId }: { onExpired: () => void; csrf: string; userId: string }) {
  const [accounts, setAccounts] = useState<Account[]>([]);
  const [selected, setSelected] = useState<Account | null>(null);
  const [entries, setEntries] = useState<Entry[]>([]);
  const [dates, setDates] = useState({from: '', to: ''});
  const [receipt, setReceipt] = useState<Detail | null>(null);
  const activityHeading = useRef<HTMLHeadingElement>(null);
  const [cursor, setCursor] = useState('');
  const [error, setError] = useState('');
  const [loading, setLoading] = useState(true);
  const [attempt, setAttempt] = useState(0);
  useEffect(() => {
    let active = true;
    setLoading(true); setError('');
    fetch('/api/v1/accounts', { cache: 'no-store' }).then(async response => {
      if (response.status === 401) { if (active) onExpired(); return; }
      if (!response.ok) throw new Error('Accounts could not be loaded. Try again.');
      const data: Account[] = await response.json();
      if (active) setAccounts(data);
    }).catch((e: Error) => { if (active) setError(e.message); }).finally(() => { if (active) setLoading(false); });
    return () => { active = false; };
  }, [attempt]);
  async function history(account: Account, next = '', range = dates) {
    setSelected(account); setReceipt(null); setLoading(true); setError('');
    if (!next) { setEntries([]); setCursor(''); }
    try {
      const params = new URLSearchParams({limit: '20'});
      if (next) params.set('cursor', next);
      if (range.from) params.set('from', range.from);
      if (range.to) params.set('to', range.to);
      const response = await fetch(`/api/v1/accounts/${account.id}/entries?${params}`, { cache: 'no-store' });
      if (response.status === 401) { onExpired(); return; }
      if (!response.ok) throw new Error('Activity could not be loaded. Select the account to retry.');
      const page: Page = await response.json();
      setEntries(previous => next ? [...previous, ...page.items] : page.items); setCursor(page.nextCursor);
    } catch (e) { setError((e as Error).message); }
    finally { setLoading(false); }
  }
  async function inspect(id: string) {
    setLoading(true); setError('');
    try { setReceipt(await api<Detail>(`/transfers/${id}`)); }
    catch(e) { setError((e as Error).message); }
    finally { setLoading(false); }
  }
  return <><p className="eyebrow" id="overview">Overview</p><h1>Your accounts</h1>
    {error && <p role="alert" className="error">{error}</p>}
    {loading && <p role="status">Loading…</p>}
    <div className="accounts">{accounts.map(account => <section key={account.id}><h2>{account.alias}</h2><p className="balance">{money(account.balance)}</p>
      <button disabled={loading} onClick={() => history(account)}>View {account.alias} activity</button></section>)}</div>
    {!loading && accounts.length === 0 && !error && <p>No customer accounts are available.</p>}
    <button disabled={loading} onClick={() => { setSelected(null); setAttempt(x => x + 1); }}>Refresh accounts</button>
    {accounts.length > 0 && <Payments accounts={accounts} csrf={csrf} userId={userId} changed={() => { setSelected(null); setAttempt(x => x + 1); }}/>}
    <TransferHistory refresh={attempt}/>
    <div id="activity">{!selected && <p>Select an account above to inspect its activity.</p>}</div>
    {selected && <section aria-label="Account activity"><h2 ref={activityHeading} tabIndex={-1}>{selected.alias} activity</h2>
      <form onSubmit={event => { event.preventDefault(); const data = new FormData(event.currentTarget); const range = {from: String(data.get('from')), to: String(data.get('to'))}; setDates(range); setReceipt(null); void history(selected, '', range); }}>
        <label>From date (UTC)<input name="from" type="date" defaultValue={dates.from}/></label>
        <label>Through date (UTC)<input name="to" type="date" defaultValue={dates.to}/></label>
        <button disabled={loading}>Filter activity</button>
      </form>
      <p>Posted ledger entries only. Dates include the whole UTC day.</p>
      {receipt && <><ReceiptView detail={receipt} onOpen={inspect} busy={loading}/><button onClick={() => { setReceipt(null); activityHeading.current?.focus(); }}>Back to activity</button></>}
      {!loading && !entries.length && !error && <p>No activity yet.</p>}
      <ul className="activity">{entries.map(entry => <li key={entry.id}><div><strong>{entry.reference}</strong><br/><time>{new Date(entry.createdAt).toLocaleString('en-GB', { timeZone: 'UTC' })} UTC</time>{entry.transferId && <button disabled={loading} onClick={() => inspect(entry.transferId!)}>Open activity receipt {entry.reference}</button>}</div><span className="amount">{money(entry.amount)}</span></li>)}</ul>
      {cursor && <button disabled={loading} onClick={() => history(selected, cursor)}>Load more activity</button>}
    </section>}</>;
}
