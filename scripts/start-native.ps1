param([Parameter(Mandatory=$true)][string]$PostgresBin, [int]$DatabasePort=55431)
$ErrorActionPreference='Stop'
$root=Split-Path $PSScriptRoot -Parent
. "$PSScriptRoot/load-env.ps1"
$local=Join-Path $root '.local/native'
$data=Join-Path $local 'data'
New-Item -ItemType Directory -Force $local | Out-Null
if (Test-Path "$local/processes.json") { throw 'Native process record already exists. Use stop-native.ps1 first.' }
if (!(Test-Path "$root/backend/target/finledger-0.1.0-SNAPSHOT.jar")) { throw 'Build the application first using the README instructions.' }
if ($env:DB_PASSWORD -notmatch '^[a-f0-9]{64}$') { throw 'Use setup-local.ps1 generated credentials.' }
function Check-Exit { if($LASTEXITCODE -ne 0) { throw "Command failed ($LASTEXITCODE). Inspect private logs." } }
$fresh=!(Test-Path "$data/PG_VERSION")
$env:PGPASSWORD=$env:DB_MIGRATION_PASSWORD
if ($fresh) {
    $passwordFile=Join-Path $local 'init-password'
    try {
        [IO.File]::WriteAllText($passwordFile,$env:DB_MIGRATION_PASSWORD)
        & "$PostgresBin/initdb.exe" -D $data -U finledger_owner -A scram-sha-256 --pwfile $passwordFile --encoding UTF8 --locale C | Out-Null
        Check-Exit
    } finally { Remove-Item -LiteralPath $passwordFile -ErrorAction SilentlyContinue }
}
$process=Start-Process "$PostgresBin/pg_ctl.exe" -ArgumentList @('-D',"`"$data`"",'-l',"`"$local/postgres.log`"",'-o',"`"-p $DatabasePort -h 127.0.0.1`"",'-w','start') -WindowStyle Hidden -PassThru -RedirectStandardOutput "$local/pg.out" -RedirectStandardError "$local/pg.err"
if (!$process.WaitForExit(30000)) { throw 'Database startup timed out.' }
& "$PostgresBin/pg_isready.exe" -h 127.0.0.1 -p $DatabasePort -U finledger_owner
Check-Exit
if ($fresh) {
    & "$PostgresBin/createdb.exe" -h 127.0.0.1 -p $DatabasePort -U finledger_owner finledger
    Check-Exit
    if ($env:DB_PASSWORD -notmatch '^[a-f0-9]{64}$') { throw 'Use setup-local.ps1 generated credentials.' }
    "CREATE ROLE finledger_app LOGIN PASSWORD '$env:DB_PASSWORD'; REVOKE CREATE ON SCHEMA public FROM PUBLIC; GRANT USAGE ON SCHEMA public TO finledger_app;" |
        & "$PostgresBin/psql.exe" -h 127.0.0.1 -p $DatabasePort -U finledger_owner -d finledger -v ON_ERROR_STOP=1 | Out-Null
    Check-Exit
}
$env:DB_URL="jdbc:postgresql://localhost:$DatabasePort/finledger"
$env:RISK_URL='http://127.0.0.1:18000'
$python=(Get-Command python).Source
if (Test-Path "$root/.local/venv/Scripts/python.exe") { $python="$root/.local/venv/Scripts/python.exe" }
$risk=Start-Process $python -ArgumentList @('-m','uvicorn','app.main:app','--host','127.0.0.1','--port','18000') -WorkingDirectory "$root/risk-service" -WindowStyle Hidden -PassThru -RedirectStandardOutput "$local/risk.log" -RedirectStandardError "$local/risk-error.log"
$app=Start-Process java -ArgumentList @('-jar',"`"$root/backend/target/finledger-0.1.0-SNAPSHOT.jar`"") -WindowStyle Hidden -PassThru -RedirectStandardOutput "$local/app.log" -RedirectStandardError "$local/app-error.log"
@{app=$app.Id;risk=$risk.Id;appStart=$app.StartTime.ToUniversalTime().ToString('o');riskStart=$risk.StartTime.ToUniversalTime().ToString('o');postgresBin=$PostgresBin;data=$data} | ConvertTo-Json | Set-Content "$local/processes.json"
try {
    $ready=$false
    for ($i=0; $i -lt 60; $i++) {
        if ($app.HasExited -or $risk.HasExited) { throw 'A service exited. Inspect the private native logs.' }
        try {
            $appHealth=Invoke-RestMethod "http://127.0.0.1:$env:PORT/api/v1/readiness" -TimeoutSec 2
            $riskHealth=Invoke-WebRequest 'http://127.0.0.1:18000/health' -UseBasicParsing -TimeoutSec 2
            if ($appHealth.status -eq 'UP' -and $riskHealth.StatusCode -eq 200) { $ready=$true; break }
        } catch { Start-Sleep -Milliseconds 500 }
    }
    if (!$ready) { throw 'Services did not become ready within the startup window.' }
} catch {
    & "$PSScriptRoot/stop-native.ps1"
    throw
}
Write-Host "Native services are ready. Open http://localhost:$env:PORT. Credentials remain in ignored .env."
