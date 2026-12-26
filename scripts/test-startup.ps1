param([Parameter(Mandatory=$true)][string]$PostgresBin, [int]$DatabasePort = 55432, [int]$AppPort = 18080, [switch]$Api, [switch]$Browser, [switch]$Money, [string]$K6, [switch]$Restore)
$ErrorActionPreference = 'Stop'
$root = Split-Path $PSScriptRoot -Parent
$run = Join-Path $root ('.local/startup-' + [Guid]::NewGuid().ToString('N'))
New-Item -ItemType Directory -Path $run -Force | Out-Null
$data = Join-Path $run 'data'
$passwordFile = Join-Path $run 'password'
function Check-Exit { if ($LASTEXITCODE -ne 0) { throw "Process failed: $LASTEXITCODE" } }
function Start-Database {
    $process = Start-Process "$PostgresBin/pg_ctl.exe" -ArgumentList @('-D', "`"$data`"", '-l', "`"$run/postgres.log`"", '-o', "`"-p $DatabasePort -h 127.0.0.1`"", '-w', 'start') -WindowStyle Hidden -PassThru -RedirectStandardOutput "$run/pg-start.out" -RedirectStandardError "$run/pg-start.err"
    if (!$process.WaitForExit(30000)) { throw 'PostgreSQL start timed out.' }
    & "$PostgresBin/pg_isready.exe" -h 127.0.0.1 -p $DatabasePort -U finledger_owner | Out-Null
    Check-Exit
}
function New-Secret { return [Guid]::NewGuid().ToString('N') + [Guid]::NewGuid().ToString('N') }
$ownerPassword = New-Secret
$appPassword = New-Secret
[IO.File]::WriteAllText($passwordFile, $ownerPassword)
$app = $null
$riskProcess = $null
$started = $false
try {
    & "$PostgresBin/initdb.exe" -D $data -U finledger_owner -A scram-sha-256 --pwfile $passwordFile --encoding UTF8 --locale C | Out-Null
    Check-Exit
    Start-Database
    $started = $true
    $env:PGPASSWORD = $ownerPassword
    $env:PGHOST = '127.0.0.1'
    $env:PGPORT = "$DatabasePort"
    $env:PGUSER = 'finledger_owner'
    $env:PGDATABASE = 'finledger'
    $env:POSTGRES_BIN = $PostgresBin
    & "$PostgresBin/createdb.exe" -h 127.0.0.1 -p $DatabasePort -U finledger_owner finledger
    Check-Exit
    "CREATE ROLE finledger_app LOGIN PASSWORD '$appPassword'; REVOKE CREATE ON SCHEMA public FROM PUBLIC; GRANT USAGE ON SCHEMA public TO finledger_app;" |
        & "$PostgresBin/psql.exe" -h 127.0.0.1 -p $DatabasePort -U finledger_owner -d finledger -v ON_ERROR_STOP=1 | Out-Null
    Check-Exit
    $env:DB_URL = "jdbc:postgresql://localhost:$DatabasePort/finledger"
    $env:DB_PASSWORD = $appPassword
    $env:DB_MIGRATION_PASSWORD = $ownerPassword
    $env:PORT = "$AppPort"
    $env:SERVER_SERVLET_SESSION_TIMEOUT = '1m'
    $env:DEMO_PASSWORD = New-Secret
    $env:RISK_TOKEN = New-Secret
    $env:RISK_URL = 'http://127.0.0.1:18001'
    $riskPython = (Get-Command python).Source
    if (Test-Path "$root/.local/venv/Scripts/python.exe") { $riskPython = "$root/.local/venv/Scripts/python.exe" }
    $riskProcess = Start-Process $riskPython -ArgumentList @('-m', 'uvicorn', 'app.main:app', '--host', '127.0.0.1', '--port', '18001') -WorkingDirectory "$root/risk-service" -WindowStyle Hidden -PassThru -RedirectStandardOutput "$run/risk.log" -RedirectStandardError "$run/risk-error.log"
    $env:TEST_RISK_PID = "$($riskProcess.Id)"
    $env:TEST_RISK_PYTHON = $riskPython
    $app = Start-Process java -ArgumentList @('-jar', "`"$root/backend/target/finledger-0.1.0-SNAPSHOT.jar`"") -WindowStyle Hidden -PassThru -RedirectStandardOutput "$run/app.log" -RedirectStandardError "$run/app-error.log"
    $ready = $false
    for ($i = 0; $i -lt 60; $i++) {
        if ($app.HasExited) { throw 'Application exited. Inspect private startup logs.' }
        try {
            $result = Invoke-RestMethod "http://127.0.0.1:$AppPort/api/v1/readiness"
            if ($result.status -eq 'UP') { $ready = $true; break }
        } catch { Start-Sleep -Milliseconds 500 }
    }
    if (!$ready) { throw 'Readiness did not become UP.' }
    $page = Invoke-WebRequest "http://127.0.0.1:$AppPort/" -UseBasicParsing
    if ($page.Content -notmatch '<div id="root">') { throw 'Packaged React shell missing.' }
    if ($Api) {
        $env:TEST_BASE_URL = "http://127.0.0.1:$AppPort"
        python "$root/tests/api/test_expiry.py" start "$run/expiry.json"
        Check-Exit
        python "$root/tests/api/test_accounts.py"
        Check-Exit
    }
    if ($Browser) {
        $env:TEST_BASE_URL = "http://127.0.0.1:$AppPort"
        Push-Location "$root/web"
        try { npx.cmd playwright test; Check-Exit } finally { Pop-Location }
    }
    if ($Money) {
        $env:TEST_BASE_URL = "http://127.0.0.1:$AppPort"
        python "$root/tests/api/test_transfers.py"
        Check-Exit
        python "$root/tests/api/test_reconciliation.py"
        Check-Exit
        python "$root/tests/api/test_risk_outage.py"
        Check-Exit
    }
    if ($K6) {
        $env:TEST_BASE_URL = "http://127.0.0.1:$AppPort"
        $env:LOAD_FIXTURES = "$run/load-fixtures.json"
        python "$root/tests/k6/prepare.py" seed $env:LOAD_FIXTURES
        Check-Exit
        & $K6 run --summary-export "$run/load-summary.json" "$root/tests/k6/ledger.js"
        $loadExit = $LASTEXITCODE
        python "$root/tests/k6/prepare.py" verify $env:LOAD_FIXTURES
        Check-Exit
        Write-Host "Load report: $run/load-summary.json"
        if ($loadExit -ne 0) { throw "Load checks failed (exit $loadExit); invariant check still ran." }
    }
    if ($Api) { python "$root/tests/api/test_expiry.py" verify "$run/expiry.json"; Check-Exit }
    if ($Restore) {
        python "$root/tests/api/query_plan_probe.py" "$run/query-plan.txt"
        Check-Exit
        python "$root/tests/api/restore_probe.py" $run
        Check-Exit
    }
    $before = & "$PostgresBin/psql.exe" -h 127.0.0.1 -p $DatabasePort -U finledger_owner -d finledger -Atc 'SELECT installed_at FROM installation'
    Check-Exit
    & "$PostgresBin/pg_ctl.exe" -D $data -m fast -w stop | Out-Null
    Check-Exit
    $started = $false
    try { Invoke-WebRequest "http://127.0.0.1:$AppPort/api/v1/readiness" -UseBasicParsing | Out-Null; throw 'Expected 503 during database outage.' }
    catch { if ($null -eq $_.Exception.Response -or [int]$_.Exception.Response.StatusCode -ne 503) { throw } }
    Start-Database
    $started = $true
    $recovered = $false
    for ($i = 0; $i -lt 15; $i++) {
        try {
            $result = Invoke-RestMethod "http://127.0.0.1:$AppPort/api/v1/readiness"
            if ($result.status -eq 'UP') { $recovered = $true; break }
        } catch { Start-Sleep -Milliseconds 500 }
    }
    if (!$recovered) { throw 'Readiness failed to recover within the bounded reconnect window.' }
    $after = & "$PostgresBin/psql.exe" -h 127.0.0.1 -p $DatabasePort -U finledger_owner -d finledger -Atc 'SELECT installed_at FROM installation'
    Check-Exit
    if ($before -ne $after) { throw 'Installation changed across restart.' }
    Write-Host 'PASS T01 native: packaged shell, migration, database outage 503, recovery 200, preserved installation.'
} finally {
    if ($null -ne $app -and !$app.HasExited) { Stop-Process -Id $app.Id }
    if ($null -ne $riskProcess -and !$riskProcess.HasExited) { Stop-Process -Id $riskProcess.Id }
    if ($started) { & "$PostgresBin/pg_ctl.exe" -D $data -m fast -w stop | Out-Null }
    Remove-Item Env:PGPASSWORD,Env:DB_PASSWORD,Env:DB_MIGRATION_PASSWORD,Env:DEMO_PASSWORD -ErrorAction SilentlyContinue
    Remove-Item -LiteralPath $passwordFile -ErrorAction SilentlyContinue
}
