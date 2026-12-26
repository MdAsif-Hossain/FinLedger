import { useEffect, useState } from 'react';
import { Workspace } from './Workspace';

export function App() {
  const [showReadiness, setShowReadiness] = useState(false);
  return <>{showReadiness ? <Readiness/> : <Workspace/>}<footer><button onClick={() => setShowReadiness(value => !value)}>{showReadiness ? 'Back to workspace' : 'Service status'}</button></footer></>;
}

export function Readiness() {
  const [status, setStatus] = useState<'loading' | 'UP' | 'DOWN'>('loading');
  const [attempt, setAttempt] = useState(0);
  useEffect(() => {
    const controller = new AbortController();
    const timeout = setTimeout(() => controller.abort(), 5000);
    let active = true;
    setStatus('loading');
    fetch('/api/v1/readiness', { signal: controller.signal, cache: 'no-store' })
      .then(async response => {
        const data: unknown = await response.json();
        if (active) setStatus(response.ok && typeof data === 'object' && data !== null &&
          'status' in data && data.status === 'UP' ? 'UP' : 'DOWN');
      })
      .catch(() => { if (active) setStatus('DOWN'); })
      .finally(() => clearTimeout(timeout));
    return () => { active = false; clearTimeout(timeout); controller.abort(); };
  }, [attempt]);
  return <><header><strong>FinLedger</strong><span>Sandbox · simulated EUR</span></header>
    <main><p className="eyebrow">Local development</p><h1>A clear record of every transfer.</h1>
      <section aria-labelledby="readiness"><h2 id="readiness">Service readiness</h2>
        <p role="status">{status === 'loading' ? 'Checking the database…' : status === 'UP' ?
          'Ready · database connected' : 'Unavailable · database connection could not be confirmed'}</p>
        <button onClick={() => setAttempt(value => value + 1)} disabled={status === 'loading'}>Check again</button>
      </section><p>In development. No real money moves through this application.</p>
    </main></>;
}
