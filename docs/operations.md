# Operations and recovery

## Unknown payment outcome

Retain the actor's original key and payload. Use Check transfer or Retry safely.
A lookup miss can mean the first transaction is still running. Never replace the
key to resolve uncertainty. A replay returns the stored receipt; the UI then reads
the current resource. Analyst commands also retain their key across reloads.

## Database and risk outages

Database readiness returns 503 when PostgreSQL cannot answer. Preserve storage,
restore the service and check readiness plus journal/projection parity. The pool
reconnects within a bounded interval. Do not reset data to fix an outage.

The risk client has an 800 ms timeout and accepts local addresses only. Timeout,
invalid response or unknown rule version holds transfers without debit. Restart
risk, check its private health endpoint, then review pending records. Recovery
never auto-approves them. Analysts must confirm the exact amount and outcome.

## Statement investigation

Use UTF-8 CSV and the correct UTC half-open window. Samples use 2026-01-02 to
2026-01-03. Duplicates are classified before joining, once per reference. Compare
the two amounts, inspect the linked receipt and request corrected source records
where appropriate. Repeated digest/scope returns the existing report. Imports
never change balances. Malformed files are rejected as a whole.

## Observability

X-Correlation-ID links API responses, safe request logs and command audit events.
Logs include route category, status and duration, excluding bodies, account IDs,
cookies and secrets. Micrometer records HTTP durations with bounded labels.
Analyst-only `/api/v1/operations/metrics` reports review backlog, unavailable risk
assessments and reconciliation exception counts. Login and command limits are
120 and 1000 requests per remote address per minute. Full diagnostics are private.

## Deployment and rollback

Local execution is the target; no cloud resources are provisioned. Retain the last
verified artifact and a database backup before upgrade. Apply additive Flyway
migrations with the owner login, never the restricted application login.

Stop writes for a backup/restore rehearsal. Use `pg_dump -Fc`, restore with
`pg_restore` into separate disposable storage, then compare journal totals and
reconstructed balances. Restore evidence is tracked in the release gate.

Redeploy an older artifact only after checking schema compatibility. Never delete
entries or edit Flyway history to roll back. If compatibility is uncertain,
restore into isolated storage and investigate. Native stop preserves data; the
separate reset script requires explicit destructive confirmation.

## Isolation

Runtime needs only local PostgreSQL and Python. UI assets are bundled and fonts
are system fonts. Compose uses an internal network. Run
`./scripts/check-compose.ps1` before building; an optional `-ComposeExecutable`
accepts a standalone Compose binary. The check does not print resolved secrets.
The current host has no Docker engine and its WSL status probe times out;
configuration alone is not evidence of an executed network-isolation test.
See [container preflight evidence](evidence/container-preflight.md).
