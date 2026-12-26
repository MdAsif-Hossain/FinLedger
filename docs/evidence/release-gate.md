# Engineering gate: in progress

The gate has **not passed**. No v1.0 tag or final showcase is produced.
Last full clean-checkout native behavior checkpoint: 58037e1 (Java 21).
Subsequent Java 25 source snapshot: Java tests, real HTTP financial/reconciliation
scenarios, risk outage recovery, actual idle expiry, query-plan probe, restore and
database interruption passed. Exact-revision full rerun remains required.
Checkpoint `d2abfe3` additionally passed native start/stop and 12 browser journeys,
including clearing analyst data after server-side session invalidation. Startup
uses IPv4 for readiness to avoid Windows localhost IPv6 fallback timeouts.

## Verified checkpoint behavior

- Java: 5 unit/architecture/client-contract tests.
- Python: 13 health/rule/validation tests; Ruff passed.
- UI: lint, strict TypeScript, production bundle, 2 component tests and generated
  API type drift check passed.
- Native HTTP: 2 authentication/account scenarios, 9 financial scenarios,
  2 reconciliation scenarios, real risk-stop/recovery probe and database outage
  recovery. Races use independent sessions and a synchronized start.
- Browser: 10 desktop/phone journeys, including commit-then-abort, reload and
  same-key replay, held transfer approval, reversal, and exception investigation.
- k6: the clean-checkout 35-second run passed 632 checks with no unexpected HTTP
  errors; 622 business operations. Post-run journal/projection/uniqueness checks
  passed. See [measured load report](load-58037e1.md).
- Restore into a separate database preserved journal counts, sums and reconstructed
  balances. Activity used its index with 10,000 additional entries.

## Open gate work

- Spring Boot 4.2.1 migration resolved the initial Java scan findings: 105 Maven
  dependencies, zero OSV findings. npm and Python scans also reported no known
  vulnerabilities; recheck the final revision.
- Full regression on the final exact revision, second clean checkout, native
  start/stop instructions and published query-plan evidence.
- Manual accessibility, focus return and 200% zoom review.
- Docker/Compose and actual outbound-disabled runtime execution. Docker is absent;
  `wsl --status` returned `REGDB_E_CLASSNOTREG`. Native execution is verified.
- CI workflow expansion/validation and hosted allowance verification. No hosted
  run is claimed; workflow dispatch is manual to avoid unverified charges.
- Remaining specification details such as richer activity filters, activity-to-receipt
  navigation, metric assertion coverage, and selected frontend framework conventions.

Private continuity is in ignored `.local/PROGRESS.md`. This public record contains
only technical status. Failed attempts are preserved in checkpoint notes.
