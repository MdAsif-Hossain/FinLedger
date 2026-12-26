# Engineering gate: in progress

The gate has **not passed**. No v1.0 tag or final showcase is produced.
Last full native behavior checkpoint: 1177e4b (before subsequent hardening changes).

## Verified checkpoint behavior

- Java: 5 unit/architecture/client-contract tests.
- Python: 13 health/rule/validation tests; Ruff passed.
- UI: lint, strict TypeScript, production bundle, 2 component tests and generated
  API type drift check passed.
- Native HTTP: 2 authentication/account scenarios, 7 financial scenarios,
  2 reconciliation scenarios, real risk-stop/recovery probe and database outage
  recovery. Races use independent sessions and a synchronized start.
- Browser: 10 desktop/phone journeys, including commit-then-abort, reload and
  same-key replay, held transfer approval, reversal, and exception investigation.
- k6: corrected 35-second local run passed 584 checks with no unexpected HTTP
  errors; 574 business operations. Post-run journal/projection/uniqueness checks
  passed. This was a source snapshot, not a final release benchmark.

## Open gate work

- Java dependency scan identified advisories in the initial Spring Boot 3.5 stack;
  migration and rescan are underway. npm and Python scans report no known
  vulnerabilities after updates, subject to rechecking the final revision.
- Full regression on the final exact revision, second clean checkout, native
  start/stop instructions, restore rehearsal and query-plan evidence.
- More complete session-expiry, multi-page activity and review-ordering coverage;
  manual accessibility, focus return and 200% zoom review.
- Docker/Compose and actual outbound-disabled runtime execution. Docker is absent;
  `wsl --status` returned `REGDB_E_CLASSNOTREG`. Native execution is verified.
- CI workflow expansion/validation and hosted allowance verification. No hosted
  run is claimed; workflow dispatch is manual to avoid unverified charges.
- Remaining specification details such as richer activity filters, linked receipt
  navigation, complete metrics, and selected frontend framework conventions.

Private continuity is in ignored `.local/PROGRESS.md`. This public record contains
only technical status. Failed attempts are preserved in checkpoint notes.
