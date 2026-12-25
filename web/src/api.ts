export class ApiError extends Error {
  constructor(public status: number, public code: string, message: string) { super(message); }
}
export async function api<T>(path: string, options: RequestInit = {}): Promise<T> {
  const response = await fetch(`/api/v1${path}`, { ...options, cache: 'no-store' });
  if (!response.ok) {
    let problem: {code?: string; detail?: string} = {};
    try { problem = await response.json(); } catch { /* Status remains authoritative. */ }
    throw new ApiError(response.status, problem.code ?? 'REQUEST_FAILED', problem.detail ?? (response.status === 401 ? 'Your session expired. Sign in again.' : `Request failed (${response.status}).`));
  }
  return response.json() as Promise<T>;
}
export function command<T>(path: string, body: unknown, csrf: string, key: string) {
  return api<T>(path, { method: 'POST', headers: { 'Content-Type': 'application/json', 'X-CSRF-TOKEN': csrf, 'Idempotency-Key': key }, body: JSON.stringify(body) });
}
export type Receipt = { id: string; reference: string; status: string; amount: string; currency: string };
export type Detail = Receipt & { originalTransferId: string | null; createdAt: string; postedAt: string | null; reversals: {id: string}[]; risk: {result: string; score: number | null; reason_codes: string}[]; timeline: {action: string; outcome: string; occurred_at: string}[] };
export type Account = {id: string; alias: string; balance: string; currency: string};
