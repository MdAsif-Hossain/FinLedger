# Development conventions

Follow [plan.md](plan.md) in B0–B6 order. Use Java 25, exact decimal money, UTC,
parameterized SQL, same-origin sessions and deny-by-default authorization.
Controllers map HTTP; application services own transaction boundaries;
repositories own SQL; only the ledger module writes postings or projections.

Use `scripts/verify.ps1` for implemented checks and the README for setup.
Run one Java test with `backend/mvnw.cmd -Dtest=ReadinessControllerTest test`
from the backend directory. Run Python tests with `python -m pytest` from
`risk-service`; run component tests with `npm.cmd test` from `web`.

Each behavior change needs relevant verification. Financial invariants require
real PostgreSQL and independent connections for race tests. Never claim mocked
tests establish transaction safety. Record actual commands, failures, skipped
checks and the source revision; do not mark a plan checkbox without evidence.

Keep credentials, developer-specific paths, tool installations and private
progress logs in ignored local storage. Use fictional fixtures. No external
runtime APIs, telemetry, paid services or automatic cloud deployment.

Commit completed slices with behavior-focused messages. Preserve unrelated work.
Hosted CI is manual until its allowance is verified. Showcase documentation and
media are a separate task after the engineering gate passes.
