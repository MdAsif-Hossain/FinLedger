# FinLedger

Native application verified: a local payment and reconciliation sandbox using **simulated EUR**.
Transfers, safe retries, review, reversals and statement comparison are implemented.
See [engineering verification](docs/evidence/release-gate.md) for the tested
revision and results. Docker and deployment are the next stage; no
production-readiness or deployed-release claim.

No paid API, cloud account, payment card or bank connection is required.
The specification is [plan.md](plan.md). Showcase documentation and media are deferred.

## Native Windows setup

Use Java 25, Node 24, Python 3.12 and PostgreSQL 16 binaries. Keep the checkout
and new tools on your development drive. From PowerShell at the repository root:

```powershell
New-Item -ItemType Directory -Force .local/cache | Out-Null
$env:npm_config_cache = "$PWD/.local/cache/npm"
$env:PIP_CACHE_DIR = "$PWD/.local/cache/pip"
$env:MAVEN_USER_HOME = "$PWD/.local/cache/maven"
$env:MAVEN_OPTS = "-Dmaven.repo.local=$PWD/.local/cache/m2"
$env:PLAYWRIGHT_BROWSERS_PATH = "$PWD/.local/browsers"
python -m venv .local/venv
.local/venv/Scripts/python.exe -m pip install --require-hashes -r risk-service/requirements.lock
$env:PATH = "$PWD/.local/venv/Scripts;$env:PATH"
powershell -ExecutionPolicy Bypass -File scripts/setup-local.ps1
npm.cmd --prefix web ci --ignore-scripts
npm.cmd --prefix web run build
backend/mvnw.cmd -f backend/pom.xml package
# Replace the placeholder with your PostgreSQL bin directory:
powershell -ExecutionPolicy Bypass -File scripts/start-native.ps1 -PostgresBin '<postgres-bin>'
```

Open `http://localhost:8080`. Use `mina`, `leo`, `sam` or `alex` and the generated
`DEMO_PASSWORD` in ignored `.env`. Mina owns EUR 1,000.00 and EUR 250.00; Leo owns
EUR 400.00. Sam and Alex are analysts. All identities are fictional.
Logs are in `.local/native/`. Change `PORT` in `.env` if 8080 is occupied.

```powershell
powershell -ExecutionPolicy Bypass -File scripts/stop-native.ps1
# Explicit interactive deletion of ONLY the disposable native database:
powershell -ExecutionPolicy Bypass -File scripts/reset-demo.ps1
```

Startup preserves existing data; changing `.env` does not overwrite existing
passwords. Statement samples are in `fixtures/statements/`; use UTC window
2026-01-02 inclusive to 2026-01-03 exclusive.

## Verify

```powershell
Push-Location web
npx.cmd playwright install chromium
Pop-Location
powershell -ExecutionPolicy Bypass -File scripts/verify.ps1 -PostgresBin '<postgres-bin>' -K6 '<k6.exe>'
powershell -ExecutionPolicy Bypass -File scripts/verify.ps1 -Suite ledger -PostgresBin '<postgres-bin>'
powershell -ExecutionPolicy Bypass -File scripts/verify.ps1 -Suite browser -PostgresBin '<postgres-bin>'
backend/mvnw.cmd -f backend/pom.xml '-Dtest=MoneyTest' test
```

Tests create and stop a fresh disposable PostgreSQL cluster, using ports 55432,
18080 and 18001. Your persistent native demo uses 55431, 8080 and 18000.
Pass k6 to include the load run; omission is explicitly reported as skipped.

## Compose alternative

Requires Docker Desktop with a working Linux backend and an applicable license.
This path is prepared but remains unverified on the current host.

```powershell
docker compose up --build -d
docker compose ps
docker compose logs --tail 100 app risk db
docker compose down
```

Only the app publishes a loopback port. Database and risk use a private internal
network. `down` preserves storage. See [operations and recovery](docs/operations.md).
Hosted CI is manual until its allowance is verified.
