# FinLedger — payment processing and reconciliation sandbox

**Engineering specification · Java payment sandbox · Target release v1.0**

> A customer sends €75.00. The connection drops before the receipt arrives. They try again. Did they pay twice? FinLedger should let a reviewer answer that question from the receipt, the database entries and an automated test.

Build a working, polished financial sandbox with synthetic data. A reviewer should be able to understand the problem in one screen, run the demo from a clean checkout, and inspect the engineering decisions behind it. All tasks below are planned work. A checkmark requires evidence.

**Start here** → [Development workflow](#development-workflow) · [Build checklist](#build-checklist) · [Release gate](#release-gate) · [Post-build documentation and demo](#documentation-and-demo-production) · [After release](#after-release)

## Development workflow

**Scope update (2026-12-27).** The owner requested completion of the native application and UI before Docker and deployment. Native implementation and verification are complete at revision `196b662`; see [the engineering record](docs/evidence/release-gate.md). Container execution, offline-network proof, image rollback and hosted execution remain a separate next stage. Showcase work remains deferred.

Implement B0 through B6 in dependency order. Inspect the current code and existing tests first. Resume from the first unverified prerequisite. Preserve unrelated changes, fix confirmed defects and run regression checks before marking each slice complete. Continue through all independent tasks when a dependency is unavailable. Record skipped checks, reproducible failures and release blockers.

**Build first.** Complete B0–B6 and pass the engineering release gate. Keep only the technical notes needed to run, test and maintain the software. Stop at the verified build and report results. Defer the showcase README, screen recording, desktop and mobile screenshots, editing, captions and other presentation work to a separate task after the project is finished. Do not generate concept previews during development.

Use compatible local development tools and reusable workflows where available. Consult official sources for missing tooling, inspect scripts and dependencies, respect licenses and pin versions. Keep personal configuration, local tooling instructions and private work logs outside the published repository. Never expose credentials, private paths or personal information in the release bundle.

### Zero-cost operating rules

**Local v1.0 requires no paid application API, cloud account, domain or payment card.** Use existing hardware and network access. Do not purchase credits, switch to API billing or enable metered services.

| Area | Default implementation | Cost control |
|---|---|---|
| Application | OpenJDK 25, Spring Boot, local PostgreSQL, React, FastAPI | No hosted database, bank connection or commercial license key |
| Risk scoring | Local deterministic Python rules | No external scoring provider or API key |
| Identity and messaging | Seeded users, local sessions and on-screen receipts | No paid authentication, email or SMS gateway |
| Design | Locally bundled open-licensed fonts, Lucide icons and original components | No premium templates, image APIs or paid asset kits |
| Testing | Local Docker Desktop for eligible personal use, Playwright and local k6 | Skip hosted browser farms, hosted load testing and paid monitoring |
| CI | Run the complete suite locally. Prepare GitHub Actions using standard runners. | Enable hosted runs only within verified allowances. Avoid larger runners, unnecessary artifacts and paid overages. |
| Demo | Local Compose | No AWS provisioning, public hosting or domain purchase during the build |

Add a configuration check that local/demo profiles require only local service addresses and locally generated secrets. After downloading dependencies and images, verify the main demo with outbound internet disabled and local container networking available. Disable third-party analytics and remote font/CDN requests. Record any unavoidable external runtime dependency as a release blocker. Any optional paid replacement requires a separate explicit decision with expected recurring cost and a teardown procedure.

## Product boundaries

| User | Job to complete | Evidence of success |
|---|---|---|
| Customer | Send simulated euros between two authorized demo accounts and recover from a lost response | One receipt, a stable transfer ID and one debit |
| Operations analyst | Inspect a flagged transfer, decide it, reverse a posting and compare records with a supplied statement | An attributed decision, a linked correction and an exception report |
| Engineering reviewer | Reproduce a race, inspect the SQL and verify recovery | A runnable test, inspectable journal and short design note |

**Release scope.** One currency, internal transfers, seeded identities, one Java application, one PostgreSQL database and one small Python service. Include a responsive web app, OpenAPI, CI and a reproducible local demo. Use English throughout. Show “Sandbox · simulated EUR” on every screen.

**Deliberate limits.** No real deposits, cards, IBANs, KYC, public signup, exchange rates, interest, overdrafts or external payment networks. No claim of regulatory compliance, production readiness, measured fraud accuracy or bank-scale throughput. Defer Kafka, Redis, Kubernetes, additional databases and mobile apps until a specific problem justifies them. Certificates and cloud accounts are independent of release readiness.

## Build checklist

Work in dependency order. Each slice delivers behavior that can be demonstrated. Keep the application runnable between slices. The test IDs map to the [verification matrix](#verification-matrix).

### B0 — Make a clean checkout runnable

- [x] Create the repository structure below, Maven wrapper, npm lockfile, Python dependency lock, Compose health checks, sample configuration and a short PowerShell quickstart. Pin compatible stable versions and record them. Exclude real environment files, IDE output, keys and local databases.
- [x] Start PostgreSQL, serve the React shell through Spring in the packaged build and implement a minimal readiness check backed by a database query. Add the small FastAPI health endpoint. Wire lint, compile and a smoke test into CI. Include written local instructions for running a single test.
- [x] Create CONTRIBUTING.md with project conventions, commands, verification requirements and a link to this specification. Keep a local record of milestones, changed files, test results, unresolved risks and next steps. Record actual results only.

**Pass when** a clean clone starts following the README, the UI shows a real readiness state and the app reports database unavailability correctly. Verify T01.  

### B1 — Let a customer inspect an account

- [x] Create Flyway migrations for the core records and deterministic local fixtures. Record opening funds as balanced journal entries. Add session login, logout, role and ownership checks, account list and paginated activity.
- [x] Build the responsive shell, sign-in screen, customer overview and account history. Use real API data and implement empty, loading, expired-session and retry states. Keep the header balance and activity consistent after reload.
- [x] Add integration tests covering two customers, a reviewer and a hidden system account. Check that changing an account ID cannot expose someone else's activity.

**Pass when** the seeded customer sees the exact balances below, an unrelated customer cannot read them and the mobile view works without sideways page scrolling. Verify T02–T03.  

### B2 — Post a transfer and produce a receipt

- [x] Build the transfer form, review step and receipt. Validate both server and client. Implement the booking transaction and key reservation described below. Use the local deterministic risk service; controlled HTTP doubles are confined to automated tests.
- [x] Add the journal constraint, account locks, immutable postings, receipt lookup, audit trail and atomic rollback tests against real PostgreSQL. Never issue two requests to simulate a double-entry transaction.
- [x] Add a demonstration fixture that simulates losing the response **after commit** in a browser test. Retain the original key and request. Retry it and show the original receipt.

**Pass when** B2 can demonstrate the €75 story including reload and an unchanged second receipt. Verify T04–T08.  

### B3 — Prove safety under competition and corrections

- [x] Add independent-connection concurrency tests, synchronized starts and bounded timeouts. Fix race conditions in the database transaction, never with a JVM-wide lock or delayed UI button.
- [x] Implement a full reversal initiated by operations, with a reason code, a new balanced posting, a permanent link to the original and a unique constraint against a second reversal. Reject insufficient return funds.
- [x] Build the transfer detail timeline, linked receipt, audit view and reversal confirmation. Display original and correcting entries separately. Write a short note comparing the chosen lock strategy with one alternative.

**Pass when** retries, simultaneous withdrawals, an injected failure and repeated reversal requests all preserve the ledger. Verify T06–T11.  

### B4 — Add Python risk assessment and human review

- [x] Implement the private FastAPI contract, deterministic rules and Python tests below. Replace the development adapter in the complete demo. Reject unknown fields or invalid ranges at the boundary. Verify the Java client against the actual service.
- [x] Add the operations queue with reason codes, a decision panel and an immutable audit event. Hold flagged transfers without moving funds. Require the reviewer to confirm the amount and outcome. Recheck balances on approval.
- [x] Demonstrate a timeout using a controlled test double or by stopping the local risk container. Make the unavailable state visible. Restart and verify recovery. Provide no public endpoint for simulating failures.

**Pass when** a scored request posts, a flagged request waits, an unavailable service never silently approves, and two simultaneous decisions cannot post twice. Verify T12–T14.  

### B5 — Reconcile independent records

- [x] Build a simulated settlement statement importer for operators. Compare an independently authored fixture with the immutable postings, including reversals. Persist the report, counts, source digest and affected references.
- [x] Build the exception list with filters, the two amounts side by side, links to internal records and a reason for each discrepancy. Include an explanation of how to investigate. No balance adjustments from imports.
- [x] Ship a matching fixture, a deliberately mismatched fixture and a malformed fixture with expected results in tests. Verify the same import cannot duplicate exceptions.

**Pass when** a reviewer can find a missing item and explain a mismatch without reading source code. Verify T15–T16.  

### B6 — Polish the release and prove it

- [x] Complete the UI checklist, browser tests and accessibility review. Verify the full journey from fresh seed through the latest correction. Remove unfinished actions, sample metrics and temporary shortcuts.
- [x] Add health, operational metrics, structured logs, a reproducible load test, local verification reports, and a deployment and rollback note. Test setup from a second clean checkout.
- [x] Complete the native portion of the [release gate](#release-gate) and record the tested revision; container/deployment verification is the next stage. Stop before presentation work or publication.

**Pass when** all mandatory tests and the release gate pass. A live AWS deployment is optional. Verify T01–T19 again on the release candidate.  

## System design

```text
Customer and operations browser
        │ same origin, session cookie + CSRF token
        ▼
React + TypeScript UI ──────── /api/v1 ───────► Spring Boot
                                              ├─ Identity & access
                                              ├─ Accounts & transfers
                                              ├─ Ledger & reversals
                                              ├─ Operations & reconciliation
                                              ├─ Audit & observability
                                              │
                                              ├─ SQL transaction ─► PostgreSQL
                                              └─ bounded HTTP ────► FastAPI risk rules
                                                                    no ledger access
```

**Ownership.** Java decides permission, transfer state and every posting. PostgreSQL stores the authoritative journal, transactionally maintained balance projections and durable outcomes. Python scores a small synthetic request. It has no database credentials. React never computes an authoritative balance or makes an approval decision.

| Layer | Selected tools | Rationale |
|---|---|---|
| Backend | Java 25, Spring Boot, Maven, Spring Security, Bean Validation | Enterprise Java, explicit boundaries and reproducible builds |
| Persistence | PostgreSQL, Flyway, Spring JDBC with named parameters | Reviewable SQL, constraints and row locks for the critical path |
| Risk | Python, FastAPI, Pydantic, pytest | Small independent service with an explicit contract |
| UI | React, TypeScript strict mode, Vite, typed fetch, semantic HTML controls and local CSS | Typed API state, explicit session boundaries and accessible interactions; implementation decision in docs/adr/002-ui-state.md |
| Verification | JUnit, Testcontainers, MockMvc, Vitest, Testing Library, Playwright, k6 | Exercise real database behavior, browser flows and measurable load |
| Delivery | Docker Compose, GitHub Actions, Spring Boot Actuator, Micrometer | One-command demo, repeatable checks, health and metrics |

Use a modular monolith organized by business capability. Controllers validate and map HTTP requests. Application services orchestrate permissions and transactions. Domain types enforce money and state rules. Repositories own SQL. Keep package dependencies one-way. Only the ledger module may write entries or balance projections. Use a small architecture test to enforce that boundary. Record major decisions in short architecture decision records (ADRs) with context, options, choice and consequences.

### Repository layout

```text
plan.md                         living build checklist
CONTRIBUTING.md                 development and verification conventions
README.md                       minimal build and test instructions
backend/                        Maven wrapper, application, migrations, tests
  src/main/java/.../            identity, accounts, transfers, ledger,
                                risk, reconciliation, audit, common
  src/main/resources/db/migration/
risk-service/                   app, schemas, fixtures, tests, dependency lock
web/                            features, components, tokens, generated client
contracts/                      openapi.yaml, risk.openapi.json, examples
fixtures/                       deterministic demo and statement samples
tests/                          browser journeys, concurrency notes, k6 scripts
infra/                          container files, deployment and teardown notes
scripts/                        verify.ps1, seed-demo.ps1, reset-demo.ps1
docs/                           ADRs, ERD, sequence diagrams, runbooks
docs/evidence/                  measured test reports
docs/media/                     reserved for the post-build task only
compose.yaml
.env.example
.github/workflows/ci.yml
```

Use ordinary PowerShell on Windows. Docker Desktop with its Linux container backend is the default for Compose and Testcontainers. Document virtualization or WSL prerequisites explicitly. No Bash knowledge should be needed. If Docker is unavailable, document a native PostgreSQL development path. Run container-dependent tests in CI and mark them pending until they actually pass.

### Local developer contract

These are commands to implement during the build. They do not exist just because this plan lists them. Run from the repository root.

```powershell
Copy-Item .env.example .env     # first setup only, customize local values
docker compose up --build -d
docker compose ps
# Open http://localhost:8080 in a browser
./scripts/verify.ps1            # complete release verification
./scripts/verify.ps1 -Suite ledger
./scripts/verify.ps1 -Suite browser
docker compose down             # preserve local data
```

The quickstart must specify supported runtimes, how to create demo credentials, how to read logs, and how to handle busy ports. Keep destructive resets separate, interactive and restricted to a clearly identified disposable demo database. Never reset data automatically on startup. Package static assets into the Java image for the demo. Use Vite's API proxy in development. Only the web application needs a host port.

## Financial model and invariants

**Demo identities.** Mina owns Everyday (€1,000.00) and Reserve (€250.00). Leo owns a separate account (€400.00). Sam is an operations analyst with no customer accounts. A hidden funding account offsets the €1,650.00 opening allocation. Only that system account may be negative. Disable ordinary transfers to or from it. Seed IDs are stable within a fixture. Use fictional names and account aliases everywhere.

**Money.** Use EUR only. The wire format is a canonical decimal string such as `"75.00"`. Require exactly two fractional digits, no exponents, no signs and no whitespace. Require a positive amount of at most €10,000.00 per transfer for this demo. Use Java BigDecimal with explicit scale and exact arithmetic, and PostgreSQL NUMERIC(19,2). Validate before persistence so the database cannot silently round excess precision. No float or double calculations. Use UTC instants with offsets, deterministic ordering by timestamp and ID, and clear display timezones.

### Data dictionary

| Record | Essential fields and constraints |
|---|---|
| users | id, login unique, password_hash, role, enabled. Roles CUSTOMER and ANALYST are separate. |
| accounts | id, owner_id, alias, kind, currency, balance, status. Limit customer balances to zero or greater. |
| requests | actor_id, operation, key, canonical_request_hash, resource_id, original_status, response_snapshot. Unique on actor, operation and key. |
| transfers | id, public_reference unique, sender, recipient, amount, currency, status, created_by, created_at, posted_at, original_transfer_id unique when present. Sender and recipient must differ. |
| journal_batches | id, reference unique, type, transfer_id unique for transfer postings, booked_at. Opening allocations use dedicated batches. |
| entries | id, batch_id, account_id, signed_amount nonzero, currency, created_at. One entry per account per transfer batch. |
| risk_assessments | transfer_id unique, result, score if available, reason_codes, rule_version, assessed_at. Store unavailable distinctly. |
| decisions | transfer_id unique, analyst_id, decision, reason_code, decided_at. One terminal review decision. |
| audit_events | id, actor, action, target, outcome, trace_id, occurred_at. Append-only, safe structured fields. |
| reconciliation_runs / exceptions | run ID, batch scope, file digest, cutoff, totals, reference, discrepancy category, expected and received amounts. Unique import within scope by digest. |

Use foreign keys, check constraints and immutable history. Index account activity by account and descending time/ID, pending reviews by status and creation time, and postings by booking time/reference. Show one query plan with realistic seeded volume before justifying additional indexes. Use separate migration and application database roles. Deny edits and deletes to posted journal records and audit events in the app role.

### State and posting rules

- A clean request becomes **POSTED**. A flagged or unavailable risk result creates **PENDING_REVIEW**, with no balance change or reservation. A reviewer can approve to **POSTED** or reject to **REJECTED**. An approval that lacks funds returns a conflict and leaves the item pending for rejection or a later attempt.
- A successful full reversal produces a second **POSTED** transfer in the opposite direction. Keep the original posting intact. Derive its **Reversed** display status from the link. Forbid reversal of reversals, partial reversal and reversing an unposted item. Record who acted and why.
- Each posting creates two entries in one batch. Use negative outgoing and positive incoming amounts from the customer's balance perspective. Exactly two distinct accounts, one currency, equal absolute values, sum zero. Corrections and opening funding follow the same balance rule. This is a simplified signed ledger, without a full bank chart of accounts.
- Enforce cross-row checks at commit through a deferred constraint trigger on batches and entries, including a check for empty batches. Verify batch amounts and participants against the source transfer. Forbid adding entries to closed batches. Ensure customer account projections equal the sum of their entries. Reconstruct and verify projections in a separate read-only check.
- No approved action may debit an account that the actor lacks permission to use. Customers can transfer only between their own active demo accounts. Analysts can decide and reverse via dedicated audited commands. Operations cannot initiate ordinary customer transfers.

### How to handle a transfer

1. Authenticate, validate CSRF, check ownership and request format. Require an opaque UUID in `Idempotency-Key` for every transfer, decision and reversal. Canonicalize fields and include the target resource in the request hash. Authorize retries as well.
2. Check for an already committed key. Same payload returns the stored HTTP outcome and original receipt ID. A changed payload returns 409. The UI fetches the current resource after replay because its review status may have changed.
3. For a new transfer, call the risk service with a short bounded timeout **before** acquiring money locks. Concurrent duplicates may score twice. Only one committed result wins. Never make a network call inside the posting transaction.
4. In a short Java transactional service method, reserve the key using a unique insert with conflict handling. A losing transaction reads the committed outcome in a fresh statement under READ COMMITTED. If the winner rolled back, allow another attempt. Avoid process-local deduplication.
5. Lock any existing target transfer first for decisions and reversals. Then lock the involved account rows by ascending ID using SELECT FOR UPDATE. Every writer follows this order. Recheck ownership, state, available funds and account eligibility while locked. For a pending item perform no debit.
6. Write the transfer or decision, journal batch and entries where applicable, update both projected balances, append audit and risk evidence, and persist the canonical result in the same transaction. Return success only after commit. Configure rollback for all posting failures and verify it with an injected exception. Prevent Spring self-invocation from bypassing transaction boundaries.
7. Persist successful and pending command results. Business conflicts such as insufficient funds roll back the key reservation and return a stable error. A fresh deliberate action uses a new key. On transient database failure roll back completely and allow bounded retry with the original key. Never retry a changed payload under the same key.
8. The browser keeps a pending command's key and minimal synthetic payload in session storage until a definitive response or logout. Scope it to the signed-in user. After an ambiguous response offer **Check transfer** and **Retry safely** with the same key. A lookup miss may mean the first request is still running. Keep the original key and offer a same-key retry. Never generate a new payment automatically. Clear stale client data when signing out.

**Worked example.** On a clean seed, Mina submits €75.00 from Everyday to Reserve. The balances become €925.00 and €325.00. Losing the response and resending the same key leaves both unchanged. Reversing once restores €1,000.00 and €250.00. The transfer and its reversal remain visible as two linked batches with four entries, excluding the opening entries.

## API contracts

Use one reviewed OpenAPI specification for the Java API, typed web clients generated from it and CI contract checks. Maintain a checked-in export of the FastAPI spec and verify Java fixtures against it. Prefix public paths with `/api/v1`. Use opaque IDs and a safe problem-details response with HTTP status, stable code, plain-language detail, trace ID and optional field errors. Never leak stack traces.

| Method and path | Allowed actor | Contract |
|---|---|---|
| GET /session, POST /session, DELETE /session | Browser | Bootstrap auth and CSRF, log in, end session. Refresh CSRF after login/logout. |
| GET /accounts, GET /accounts/{id}/entries | Owner | Current balances and cursor-paginated entries including reference and running context |
| POST /transfers | Customer | Key required. Return 201 for posted or 202 for review. Supply Location and reference. |
| GET /transfer-requests/current | Customer | Supply the original Idempotency-Key header. Look up the committed transfer result for this actor only. Return the transfer ID or 404 if no committed result is visible. Disable caching. |
| GET /transfers, GET /transfers/{id} | Owner or authorized analyst | Paginated activity and detail with posting links and visible timeline. Scope queries by actor. |
| GET /operations/reviews | Analyst | Pending queue with risk reasons, time and amount |
| POST /transfers/{id}/decisions | Analyst | Key, APPROVE or REJECT, and bounded reason code. Return updated state. |
| POST /transfers/{id}/reversals | Analyst | Key and reason code. Create a linked inverse posting. |
| POST /operations/reconciliations | Analyst | Validated CSV fixture plus date scope. Return report ID or existing report for a repeated file. |
| GET /operations/reconciliations/{id} | Analyst | Counts, exception list and links to internal transfer details |
| GET /operations/audit | Analyst | Filter by transfer reference or trace ID. Paginate and redact. |
| POST /risk/score | Internal Java client only | Rule assessment over a minimized synthetic input |

Example wire request using illustrative IDs. The demo UI obtains real IDs from the seeded account list.

```http
POST /api/v1/transfers HTTP/1.1
Content-Type: application/json
Idempotency-Key: 63809331-7d65-4dfc-913b-ad7c1373375c
X-CSRF-TOKEN: <session-csrf-token>
Cookie: JSESSIONID=<demo-session>

{"fromAccountId":"10000000-0000-4000-8000-000000000001","toAccountId":"10000000-0000-4000-8000-000000000002","amount":"75.00","currency":"EUR"}
```

```json
{
  "id": "cf73a605-44f4-4cfa-8d23-0908cf666c21",
  "reference": "FL-EXAMPLE-075",
  "status": "POSTED",
  "amount": "75.00",
  "currency": "EUR"
}
```

Use 400 for malformed inputs, 401 for missing sessions, 403 for forbidden roles or invalid CSRF, 404 for objects outside the actor's view, 409 for conflicts, 422 for validly shaped requests violating domain limits, and 503 for temporary posting failures. Separate `KEY_REUSED`, `INSUFFICIENT_FUNDS` and `ALREADY_REVERSED` in the client. Limit page sizes and use stable cursors.

### The Python boundary

- Accept only amount in integer cents, currency and a count of recent outgoing transfers computed by Java. No name, account identifier, session token or access to funds. Treat velocity as an advisory snapshot.
- Use transparent demo rules. Add 60 points for at least €500.00 and 40 for at least three prior outgoing transfers within ten minutes. Cap at 100. Return score, reason codes and rule version. Java sends scores of 60 or more to review. These thresholds are illustrative, with no fraud prediction claim.
- Start with a configurable 800 ms overall timeout. On timeout, connection failure, malformed response, unknown rules version or unexpected status, mark risk unavailable and create a pending review. Keep a metric for fallback. A risk outage degrades scoring while the Java API remains ready to accept review-only requests. Reviewers can decide explicitly. No automatic approval on recovery.
- Test €499.99 and €500.00, count two and three, combined rules, malformed input and failure handling. Use a fixed clock in tests. Allow connection only on the private service network and authenticate the Java client with a runtime secret.

### Reconciliation fixture

Use a synthetic statement from an imagined payment processor. Freeze a UTC booking window in a dedicated fixture. Compare posted transfers and reversal postings individually by unique reference, currency and amount. Exclude internal funding entries and pending requests. Document the cutoff. Use a consistent database snapshot for the report.

| Reference | Internal EUR | CSV EUR | Expected result |
|---|---:|---:|---|
| FL-101 | 75.00 | 75.00 | Match |
| FL-102 | 20.00 | 19.00 | Amount mismatch |
| FL-103 | 40.00 | — | Missing externally |
| FL-104 | — | 12.00 | Unknown externally supplied reference |
| FL-105 | 10.00 | 10.00 twice | Duplicate external reference |

Expect five distinct references, one match and four exceptions. Classify duplicates before joining. Each reference contributes once to the classification count. Use fixed CSV headers, strict types, allowlisted references, UTF-8, a 1 MiB upload limit and a 5,000-row cap. Reject malformed files as a whole with row-specific errors. Never execute spreadsheet formulas. Keep this fixture independent from the customer walkthrough by seeding its postings in a separate closed date window on dedicated fixture accounts. Reconcile only that window. Fund those accounts with offsetting system postings outside the window and close out the balances afterward, so the main seed totals remain unchanged.

## Interface brief

Design a calm financial workspace that makes it easy to trace a payment. Give the **transfer receipt** the most attention. It should explain what happened, what changed, and what the customer can do next. Use original visual design, meaningful data and simple interactions.

### Layout and visual language

- Use a warm off-white canvas (#F6F7F5), white surfaces, deep ink (#142B35), muted slate (#526570), teal action color (#006B61), amber review text (#854D0E) and red error text (#B42318). Check actual contrast in every state. Use a simple custom ledger mark, a restrained wordmark and locally hosted Inter or a system sans stack. Use tabular numerals and right-align monetary columns.
- At 1440 px use a 224 px navigation rail, a main content area with a maximum width near 1200 px and 32 px gutters. Use an 8 px spacing scale, 12 px corner radius, thin borders and limited shadows. Aim for 32 px primary totals, 24 px titles, 16 px body and 14 px table text.
- At 390 px use a single column with 16 px gutters and a short bottom navigation. Turn activity rows into stacked summaries. Details open as full pages with accessible back navigation. Keep primary actions reachable above the keyboard. Test 320, 390, 768 and 1440 px widths.
- Use one primary action per view. Show a textual status with an icon. Use charts only for useful comparisons supported by actual data. Avoid decorative hero sections, excessive gradients, fake account trends, fabricated live counters and disabled placeholder navigation.

### Customer overview sketch

```text
FinLedger     Sandbox · simulated EUR                         Mina  ▾
────────────────────────────────────────────────────────────────────
Overview      Accounts                                  New transfer
Activity      Everyday                  Reserve
              €1,000.00                 €250.00

              Recent activity                              View all
              Date          Description         Status       Amount
              09:42 UTC     Opening allocation   Posted    +€250.00
              09:40 UTC     Opening allocation   Posted  +€1,000.00
```

| View | Essential interaction | Edge state to design |
|---|---|---|
| Demo entry | Choose a fictional user and sign in with local demo credentials. Show a concise scenario guide. | Invalid login, expired session and unavailable server |
| Overview and activity | Select an account, filter by status and date, open a receipt and return with filters preserved | No activity, failed refresh with last updated time |
| Transfer | Pick source and destination, enter EUR, inspect exact amount and projected balance, confirm once | Invalid amount, changed balance, lost response and retry |
| Receipt | Show amount, status, time, reference, timeline, copy action and linked correction. Separate original outcome from current status. | Pending review never says paid. A replay points to the original ID. |
| Review queue | Select pending item, inspect reasons, confirm decision and see who acted | Another analyst already acted, stale data or insufficient funds |
| Reconciliation | Import sample, review matched and exception counts, filter exceptions and compare both sides | Malformed row, repeated upload and unmatched external reference |
| Audit | Filter by reference and follow the linked posting and reversal | Empty search, restricted access and pagination |

Use persistent inline error text next to the relevant control. On uncertain responses, say “We couldn't confirm the transfer. Check its status or retry safely.” On replay, say “This transfer was already recorded. No additional money moved.” Show a payment timeline through labeled events, with no invented completion times. Never update balances optimistically.

**UI acceptance.** Keyboard-only operation, visible focus, sensible focus return, labeled inputs, accessible validation summary, status announcements, reduced motion, 200% zoom and contrast checks against WCAG 2.2 AA. Test with automated accessibility checks and a manual keyboard walkthrough. Test the overview, receipt, pending review and exception detail at desktop and mobile sizes. Remove clipping, text collisions and ambiguous states before release.

## Verification matrix

Run money tests against PostgreSQL with migrations and app-role permissions. Give every case fresh fixtures, a fixed clock where needed and deterministic assertions. Use the appropriate level of testing. A mocked repository cannot prove locking or rollback behavior.

| ID | Scenario | Required observable result |
|---|---|---|
| T01 | Clean startup and database interruption | Migrations run once, readiness reflects dependency failure and recovers without data loss |
| T02 | Sign in, logout, expire session, submit without CSRF | Correct authentication errors, no mutation, previous user's cached data cleared |
| T03 | Mina requests Leo's entries, customer opens analyst route | No data exposure or mutation. Also verify Leo cannot retrieve Mina’s result using her request key, and a lookup miss never changes the key |
| T04 | Valid €75 transfer | €925 and €325, one posting, two entries summing to zero, one durable reference |
| T05 | Zero, negative, extra precision, wrong currency, identical account or overdraft | Predictable error and unchanged ledger |
| T06 | Lose response after commit, retry sequentially and concurrently with the same key | One transfer, same ID and outcome, one debit. Include 20 simultaneous identical submissions |
| T07 | Reuse a committed key with a different amount | 409, unchanged totals and no second posting |
| T08 | Inject exception after first entry before commit | No partial posting, balance update or successful key. Same-key retry can complete |
| T09 | Two simultaneous €80 requests against €100, distinct keys, risk fixture returns low | Exactly one succeeds, other reports insufficient funds, €20 remains |
| T10 | Concurrent A→B and B→A transfers on independently committed test connections | Consistent lock order, no stuck worker, expected balances and zero net change |
| T11 | Reverse twice, reverse a reversal, attempt reversal with insufficient return funds | At most one linked inverse, original unchanged, rejected actions move no funds |
| T12 | Score boundaries, high score, service unavailable, invalid contract | Rule reasons visible, flagged and unavailable transfers held without debit |
| T13 | Two reviewers race to approve and reject the same pending transfer | One terminal decision, at most one posting. Losing decision reports conflict |
| T14 | Spend funds after review begins, then approve | Locked balance rechecked, no overdraft and no false approval |
| T15 | Run the independent reconciliation fixture twice | One stored report for that scope and digest, one match and four exceptions, unchanged ledger |
| T16 | Invalid CSV, duplicate reference, oversized file and unauthorized upload | Malformed or unauthorized requests rejected, valid duplicate reported once |
| T17 | Attempt unbalanced, empty or modified journal batch using app role | Database rejects invalid data. Rebuilt balances equal stored projections |
| T18 | Browser end-to-end journeys with keyboard and phone viewport | Happy path, ambiguous retry, held transfer, analyst decision and exception drill-down all usable |
| T19 | Local load run with controlled synthetic requests | Measured latency, outcome mix, throughput and post-run balance checks documented with context |

For T13 use two test analyst identities. Use real transaction boundaries for race tests, independent threads and connections, a start barrier and finite timeouts. Exercise both orderings for decisions. Test the approved and rejected paths individually too. Repeat race checks locally and include them in the CI workflow. Never hide flaky tests behind unreported retries. Ensure enough connections for the planned concurrency pattern.

### Security, telemetry and operations

- Use Spring Security server-side sessions and same-origin browser requests. Set HttpOnly and SameSite cookies, Secure for HTTPS, CSRF protection on mutations, session rotation on login and invalidation on logout. Use a framework-supported adaptive password encoder. Apply deny-by-default access, role checks and object-level authorization server-side.
- Keep secrets outside Git, set input and request size limits, use parameterized queries and sanitize logs. Rate-limit login and sensitive actions. Log correlation ID, outcome, duration and safe reason codes. Exclude secrets, cookies, CSRF tokens, raw bodies and sensitive account data. Restrict internal endpoints, metrics and full diagnostics.
- Track transfer outcomes, key replays, lock timeouts, review backlog, risk latency, unavailable assessments and reconciliation exceptions. Keep identifiers out of metric labels. Use sanitized logs for tracing a single request. Add a runbook for database outage, risk outage, unknown payment outcome and failed reconciliation.
- Build CI jobs for Java verification with PostgreSQL, Python lint and pytest, frontend lint and typecheck, component tests, contract drift, container build, browser journeys and dependency/secret scanning. Require successful local equivalents before release and report hosted status separately. Use minimal workflow permissions. Keep destructive actions and live deployments out of pull requests.
- For k6, run locally against owned synthetic fixtures only. Seed enough independent funded pairs and define how risk thresholds affect traffic. Separate read, successful write, duplicate retry and contention scenarios. Record environment, commit, warm-up, concurrency, duration, request counts, throughput, p50/p95/p99 and expected vs unexpected errors. Measure before setting latency thresholds. Verify the ledger after each run. Correctness failures block release even when latency looks good.

### Deployment choices

The default is a reproducible local write-enabled sandbox plus a public walkthrough and screenshots once approved. For an optional hosted demo, prefer read-only seeded views or isolated per-visitor sandboxes with automatic expiry, strict quotas and no shared analyst credentials. Keep test-only adapters and debug routes out of hosted builds.

For AWS experience, document an HTTPS load balancer, a container service for the packaged Java app, a private risk container, private PostgreSQL on RDS, managed secrets and logs. Draw trust boundaries and identify billable resources. Estimate regional costs including idle networking, storage, logs and backups before creating anything. Budget alerts are warnings. Set a teardown plan, use short-lived access, and verify deletion. A design diagram alone supports a design claim. Deployment claims require a real verified deployment.

Use backward-compatible migrations. Rehearse a clean restore to disposable storage, verify balances, and record how to redeploy the last working image against a compatible schema. Never correct history by deleting posted entries.

## Release gate

The completed checks below apply to the native application scope. They do not claim container or hosted execution.

**Build complete** means a reviewer can independently verify the following. Separate local verification from public distribution. Presentation assets are outside this gate. Track hosted CI and publication separately. Never mark external steps done without evidence.

- [x] B0–B6 implemented. T01–T19 passed on the recorded revision. All remaining defects and known limitations listed with impact. No unresolved money, access-control or data-loss defect.
- [x] Clean checkout verified with PowerShell instructions. One setup path, one test entry point, documented local seed and safe reset. Complete local checks green on the exact revision and CI workflow validated locally. Report hosted CI status separately. Test count is descriptive, never a substitute for the behavior matrix.
- [x] Verify key replay, review timeouts and session security against the implemented contracts.
- [x] Desktop and mobile layouts checked. Browser journeys pass. Forms, focus, error states and accessibility checked through the documented visual review, keyboard journeys and automated checks. No sample figures presented as measured results; coverage and limitations are recorded in docs/evidence/ui-review.md.
- [x] Produce one measured load report. Include the workload definition, failures and post-run invariant checks. Sanitize logs.
- [x] Prepare local release notes with the verified revision or source snapshot, known limitations, recorded command results and a proposed v1.0 tag. Confirm the demo works without a paid service or external API key.

- [ ] Deferred next stage: verify Docker builds, container network isolation, image/schema rollback compatibility, hosted allowances and any chosen deployment.

## Documentation and demo production

**Deferred until the project is finished.** Begin only as a separate post-build task. Record the actual running application and take all desktop and mobile screenshots from the same tested revision. Show live user actions and responses in the screen recording. Do not substitute animations, slides or mockups for real footage. Write the README, maintain the technical guides, run the application, capture real screenshots, record the browser, edit the footage, add English captions, export and inspect the final video. A script or concept animation alone cannot pass this release step. The owner controls publication. No paid tools or voice service required.

### README opening and reading order

Use this opening once the scenario passes in the running build. Before then mark the project in development and describe only verified behavior. Keep concept media visibly labeled and separate from release evidence.

```markdown
# FinLedger

**The transfer went through. The receipt never arrived. What happens when Mina tries again?**

FinLedger is a Java payment sandbox. Follow a simulated €75 transfer from a
dropped response to the original receipt and its two balanced ledger entries.

[![Watch the FinLedger demo showing a recovered €75 receipt](docs/media/cover.png)](docs/media/FinLedger-Demo.mp4)

[Watch the demo](docs/media/FinLedger-Demo.mp4) · [Read the transcript](docs/media/transcript.md) · [Run locally](#run-locally) · [Inspect the tests](#proof)

Simulated EUR only. No external bank connection.
```

1. **Lead with the result.** Use one tightly cropped, legible receipt image linked to the video. Retain the reference, amount, replay message and sandbox label. Keep the first screen clear of corporate logos, decorative badges, stock photos and long technology lists. Use a real CI badge only after its link resolves and matches the published branch.
2. **Tell the story visually.** Use three captioned stills with the same transfer ID through the uncertain response, recovered receipt and ledger. Add one operations example comparing €20 with €19. Put the complete desktop/mobile gallery in docs/gallery.md. Every image gets descriptive alt text and a link to its full-size version.
3. **Run locally.** Test the exact PowerShell commands on a fresh checkout. Document prerequisites, setup, seed users, URL, safe reset, test commands and how to trigger the controlled retry demo. State whether a step uses the test harness. Keep credentials out of screenshots and public examples.
4. **Proof.** Link each claim to its real test file, scenario ID and a report from the reviewed revision. Highlight T06, T09, T13 and T15. Show a compact architecture diagram and explain the two decisions that matter most — where the transaction commits and why an unavailable risk service leads to review.
5. **Go deeper.** Link to the API contract, entity diagram, decision records, load report, failure runbook, limitations and contribution instructions. Include the actual license if selected. Keep setup commands in one authoritative location. Verify every path and heading after rendering the Markdown.

### Captures and repeatability

- Implement `./scripts/capture-demo.ps1` using Playwright, a disposable seeded database, the real Java and Python services, and local FFmpeg. Provide a preflight check and exact setup commands. Keep the script separate from production configuration. Require an isolated demo profile. Never clear the developer's own database.
- Capture the same run at 1440 × 900 and 390 × 844. Save PNGs for overview, lost response, recovered receipt, ledger detail, review queue and reconciliation mismatch as `docs/media/screens/<scene>-desktop.png` and `<scene>-mobile.png`. Use a second seeded run for the other viewport. Wait for actual assertions, fonts and labels to settle. Keep controls, currency, status and references visible.
- For the lost response, intercept only the first real POST in the test browser, wait for the application's successful committed response, then drop delivery to the page. Never substitute a fabricated success. Verify the original reference against the retried result and count the postings. Use an isolated analyst session. Avoid exposing browser tools, real names, secrets or full session identifiers.
- Render a separate 16:9 poster from the strongest real receipt frame. Keep an unmodified screenshot beside any annotated crop. Use the same colors and typography as the app. Ignore raw recordings in Git. Record commit, fixture, viewport, tool versions, capture commands and evidence paths in docs/evidence/media.md.
- Update README, examples and diagrams whenever a contract or flow changes. Regenerate affected media from the release candidate. Fail the media check on missing files, broken links, stale fixtures, blank frames, unreadable text or concept assets passed off as real output.

### Finished walkthrough

Target a concise 90-second feature demo. Record at high resolution, export H.264 MP4 at 1920 × 1080 with broad playback compatibility and fast start. Use deliberate cuts, readable zooms and a steady cursor. Avoid idle waits and long intros. Keep narration optional. Burn in concise English captions clear of controls, export a matching WebVTT file and write an accessible transcript. The demo must make sense muted. Use no copyrighted music.

| Edit window | Capture from the running system | Caption or narration |
|---|---|---|
| 00–07 | Briefly show the recovered receipt, then return to Mina's two accounts | “If I retry a €75 transfer, will I pay twice?” |
| 07–21 | Confirm €75 from Everyday to Reserve. Drop the response in the harness. | “The database committed the transfer. The browser lost the reply.” |
| 21–35 | Retry, highlight the matching reference and reveal the two entries | “The same key returns the original receipt. One debit, one credit.” |
| 35–46 | Show the real T09 test result and balances | “Two €80 requests compete for €100. Only one succeeds.” |
| 46–61 | Submit €500, show pending funds, switch to Sam and approve | “The rule flags this transfer. Funds move only after approval.” |
| 61–71 | Reverse the €75 posting and open the original receipt | “A linked correction preserves the original history.” |
| 71–82 | Open FL-102 in the independent report and compare €20 with €19 | “This one-euro difference needs investigation. Importing the report leaves balances untouched.” |
| 82–90 | Finish on test evidence and the repository quickstart | “Run this sandbox locally with simulated euros.” |

**Final checks.** Export docs/media/FinLedger-Demo.mp4, cover.png, captions.vtt and transcript.md in the same media directory. Inspect duration, dimensions and codec with ffprobe, decode the whole file, inspect a frame from each scene and play both the linked and local copies when available. Check captions against the edit and watch for exposed tokens. Preview the README at narrow and wide widths. If the repository host cannot play the file inline, keep an explicit download link and transcript. After authorization, link a verified published asset if needed. Do not invent a public URL. Report exact missing evidence if capture cannot be completed. Keep the showcase checklist open until the actual media pass.

### Showcase and publication checks

- [ ] Verify the polished README, ERD, architecture and sequence diagrams, linked test evidence, finished screen recording, 12 screenshots, poster, timed captions, transcript and media manifest against the completed build.

- [ ] Review the repository for credentials and personal data. Verify hosted CI allowances. Check the complete recording, then publish only after approval. Test the released links in a signed-out browser.

## After release

**Optional expansion order.** First add an asynchronous receipt notification using a transactional outbox and deduplicating consumer. Introduce Kafka only when demonstrating a real replay or multi-consumer requirement. Add Redis only for a measured cache or distributed rate-limit need. Keep it outside authoritative balances. Explore a documented subset of ISO 20022 message mapping with fixtures if target roles call for it. Never claim standards certification from a demo.

## Quality review

Review the release diff for duplicate requests, partial rollback, unauthorized access, simultaneous writes, review timeouts, reconciliation errors and stale browser state. Verify setup and test commands against the tested revision. Reproduce defects and add regression coverage. Rerun the affected tests and the full local suite. List unresolved findings by severity, location, reproduction steps and impact. Preserve all failed and skipped checks in the report.

### Engineering references

| Topic | Read while building |
|---|---|
| Java and UI basics | [Dev.java tutorials](https://dev.java/learn/) · [React concepts](https://react.dev/learn) |
| Transaction correctness | [Spring rollback rules](https://docs.spring.io/spring-framework/reference/data-access/transaction/declarative/rolling-back.html) · [PostgreSQL locking](https://www.postgresql.org/docs/current/explicit-locking.html) |
| Access control | [Spring Security CSRF](https://docs.spring.io/spring-security/reference/servlet/exploits/csrf.html) · [OWASP authorization guidance](https://cheatsheetseries.owasp.org/cheatsheets/Authorization_Cheat_Sheet.html) |
| Service verification | [PostgreSQL Testcontainers](https://java.testcontainers.org/modules/databases/postgres/) · [FastAPI testing](https://fastapi.tiangolo.com/tutorial/testing/) |
| UI verification | [Playwright assertions](https://playwright.dev/docs/test-assertions) · [WCAG quick reference](https://www.w3.org/WAI/WCAG22/quickref/) |
| Operations | [Spring metrics](https://docs.spring.io/spring-boot/reference/actuator/metrics.html) · [k6 thresholds](https://grafana.com/docs/k6/latest/using-k6/thresholds/) · [AWS budget planning](https://docs.aws.amazon.com/cost-management/latest/userguide/budgets-managing-costs.html) |
| Usage and costs | [Docker Desktop licensing](https://docs.docker.com/subscription/desktop-license/) · [GitHub Actions billing](https://docs.github.com/en/billing/concepts/product-billing/github-actions) |
