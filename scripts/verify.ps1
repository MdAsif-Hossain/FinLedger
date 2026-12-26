param([ValidateSet('all', 'backend', 'web', 'risk', 'ledger', 'browser')][string]$Suite = 'all', [string]$PostgresBin=$env:POSTGRES_BIN, [string]$K6)
$ErrorActionPreference = 'Stop'
$root = Split-Path $PSScriptRoot -Parent
function Invoke-Checked([scriptblock]$Command) {
    & $Command
    if ($LASTEXITCODE -ne 0) { throw "Verification failed (exit $LASTEXITCODE)." }
}
Push-Location $root
try {
    if ($Suite -in @('all', 'web', 'ledger', 'browser')) {
        Push-Location web
        try {
            Invoke-Checked { npm.cmd ci --ignore-scripts --no-fund }
            Invoke-Checked { npm.cmd run lint }
            Invoke-Checked { npm.cmd run check:api }
            Invoke-Checked { npm.cmd test }
            Invoke-Checked { npm.cmd run build }
        } finally { Pop-Location }
    }
    if ($Suite -in @('all', 'backend', 'ledger', 'browser')) {
        if (!(Test-Path web/dist/index.html)) { throw 'Build the web bundle first: npm.cmd --prefix web run build' }
        Push-Location backend
        try { Invoke-Checked { ./mvnw.cmd verify } } finally { Pop-Location }
    }
    if ($Suite -in @('all', 'risk')) {
        Push-Location risk-service
        try {
            Invoke-Checked { python -m ruff check . }
            Invoke-Checked { python -m pytest }
        } finally { Pop-Location }
        Invoke-Checked { python scripts/check-contracts.py }
    }
    if ($Suite -in @('all', 'ledger', 'browser')) {
        if (!$PostgresBin) { throw 'Pass -PostgresBin pointing to native PostgreSQL binaries for real database verification.' }
        $parameters=@{PostgresBin=$PostgresBin;Api=$true;Restore=$true}
        if ($Suite -in @('all','ledger')) { $parameters.Money=$true }
        if ($Suite -in @('all','browser')) { $parameters.Browser=$true }
        & "$PSScriptRoot/test-startup.ps1" @parameters
        if ($K6) { & "$PSScriptRoot/test-startup.ps1" -PostgresBin $PostgresBin -K6 $K6 }
        elseif ($Suite -eq 'all') { Write-Warning 'T19 skipped: pass -K6 for the required load run.' }
    }
    Write-Host 'Selected native checks passed. Consult docs/evidence/release-gate.md for remaining release blockers.'
} finally { Pop-Location }
