# FinLedger

In development. A local payment and reconciliation sandbox using simulated EUR.
The engineering specification is [plan.md](plan.md). Financial features are not yet implemented.
No paid APIs, cloud account, payment card, or real bank connection is required.

## Development setup

Prerequisites: OpenJDK 21, Node.js 24, Python 3.12 and Docker Desktop with Linux
containers (virtualization and WSL2 enabled). Use Docker Desktop only under an
applicable license. A native PostgreSQL 16 path is described in
[the local runbook](docs/local-development.md).

Run in PowerShell from the repository root:

```powershell
powershell -ExecutionPolicy Bypass -File scripts/setup-local.ps1
docker compose up --build -d
docker compose ps
# Open http://localhost:8080
docker compose logs --tail 100 app risk db
docker compose down
```

Only the application publishes a loopback host port. If 8080 is busy, set `PORT`
in `.env`. `docker compose down` preserves database storage. Do not remove volumes
to resolve an application error. There are no customer credentials at B0.

For local source checks, activate a Python virtual environment and install the
locked risk dependencies first. Keep environments and caches on your chosen
development drive; `.local/` is ignored.

```powershell
python -m venv .local/venv
.local/venv/Scripts/python.exe -m pip install --require-hashes -r risk-service/requirements.lock
$env:PATH = "$PWD/.local/venv/Scripts;$env:PATH"
powershell -ExecutionPolicy Bypass -File scripts/verify.ps1
# Single backend test:
cd backend
./mvnw.cmd '-Dtest=ReadinessControllerTest' test
```

The verification command currently covers the B0 source checks. Container,
database interruption and full release checks must pass before release.
No showcase or demonstration media has been produced.
