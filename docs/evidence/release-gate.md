# Native application gate: passed

Verified revision: `196b662` on 2026-12-27 (Asia/Dhaka), from a separate checkout
pulled from GitHub. Application code is unchanged from `9a92103`; `196b662`
changes only the bulk query-plan fixture timeout. The final publication adds
technical evidence and checklist updates, without changing application code.

The application, UI and native engineering checks are complete for the agreed
local sandbox scope. **Docker, deployment, hosted CI execution and container
network-isolation checks are deferred at the owner's request.** This is not a
production or container-release claim. No v1.0 tag or showcase media was created.

## Verification record

| Area | Result and evidence |
|---|---|
| Java | 6 unit, architecture, risk-contract and request-boundary tests passed |
| Python | Ruff, 13 tests and live-service OpenAPI export drift check passed |
| Frontend | Lint, strict TypeScript, generated API drift, 3 component/formatting tests and production build passed |
| Sessions and access | 2 real HTTP account scenarios, real idle expiry, CSRF, role/ownership, session rotation/logout and correlation checks passed |
| Financial behavior | 12 scenarios passed: exact money, 20 concurrent identical requests, rollback, contention, opposite directions, reversals, review races, lock timeout/retry, filters and pagination |
| Reconciliation | 2 scenarios passed: independent fixtures, expected exceptions, digest reuse, malformed/oversized/unauthorized rejection and unchanged ledger |
| Browser | 14 desktop/phone journeys passed, including actual commit-then-drop for payments and review decisions, retained-key reload, receipt links, clipboard and service status |
| Recovery | Risk stop/restart, held-outcome persistence, database 503/recovery and preserved installation passed |
| Query plan | Date/cursor activity query used entries_activity with 10,000 added entries; [sanitized plan](query-plan-196b662.txt) |
| Restore | pg_dump/pg_restore into a separate database preserved journal counts/sums and reconstructed balances |
| Load | 547 checks passed, zero unexpected HTTP failures and all post-load invariants passed; [measured report](load-196b662.md) |
| CI syntax | Checksum-verified actionlint 1.7.12 passed; hosted jobs were not run |
| Dependency/privacy checks | npm and Python audits: zero known findings; OSV: 105 Maven dependencies, zero findings; tracked-file credential/path scan passed |

The entrypoint is `scripts/verify.ps1 -PostgresBin <postgres-bin> -K6 <k6.exe>`.
The final execution resumed its backend/risk and native phases after repairing an
incomplete Maven cache. Frontend checks had already passed on the same revision.
The resumed native call used `-Api -Browser -Money -Restore`, followed by a separate
fresh `-K6` harness. All phases above completed successfully; no test auto-retries
were enabled. Native setup/start/stop was also exercised against persistent demo
data, and stop preserved it. See the [single setup path](../../README.md#native-windows-setup).

T01-T19 are covered by the native scenarios in scripts/test-startup.ps1,
tests/api, tests/browser and tests/k6. Counts describe the checks; they do not
replace the behavior assertions or establish a security certification.

## Review and corrections

- A browser selector matched both receipt status and a new dropdown option. It was
  scoped to the receipt, and tests were rerun against fresh data.
- Native readiness switched to IPv4 to avoid localhost IPv6 fallback exceeding
  the probe timeout. Stop now handles an already-stopped recorded database.
- The large query fixture exceeded its original 60-second setup bound on a slower
  run. Only that fixture now has a 180-second process bound and 150-second database
  statement bound. Command, concurrency, HTTP and risk timeouts remain unchanged.
- An incomplete local Maven cache prevented startup. The pinned distribution was
  checksum-verified and restored; dependencies were downloaded again on the E drive.
- Negative projected cents, analyst session expiry, receipt reload and linked audit
  navigation received corrections and regression coverage.

The [UI review](ui-review.md) records actual visual and interaction coverage.
The smaller frontend dependency set is an explicit [implementation decision](../adr/002-ui-state.md),
not a claim that the initially proposed router/query/CSS libraries were installed.

## Local release notes and limits

The native sandbox provides account inspection, status/date-filtered transfer
history, safe commands/replays, ledger-backed receipts, analyst decisions,
immutable full reversals, statement reconciliation and attributed audit views.
There is no known unresolved money-integrity, access-control or data-loss finding
from these checks. The sandbox uses synthetic EUR and has no external bank,
paid service or application API-key dependency.

Limits remain deliberate: local shared demo identities, process-local rate limits
and counters, loopback HTTP by default, deterministic rules rather than a real
risk model, and a single-workspace UI. Dependency tooling emits non-failing
ESLint, Mockito/Java-agent and Starlette test-client deprecation notices. Scans
report current known findings, not proof that dependencies are vulnerability-free.

Proposed eventual tag: `v1.0.0`, after the deferred container/deployment gate is
reviewed. No tag or deployment was created. Container build, outbound-disabled
runtime, image rollback compatibility, hosted allowances and hosted CI results
must be recorded in that next stage. Showcase documentation and demonstration
media remain a separate deferred task.
