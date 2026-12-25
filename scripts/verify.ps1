param([ValidateSet('all', 'backend', 'web', 'risk', 'ledger', 'browser')][string]$Suite = 'all')
$ErrorActionPreference = 'Stop'
$root = Split-Path $PSScriptRoot -Parent
function Invoke-Checked([scriptblock]$Command) {
    & $Command
    if ($LASTEXITCODE -ne 0) { throw "Verification failed (exit $LASTEXITCODE)." }
}
if ($Suite -in @('ledger', 'browser')) { throw "$Suite verification is not implemented yet. Release gate remains blocked." }
Push-Location $root
try {
    if ($Suite -in @('all', 'web')) {
        Push-Location web
        try {
            Invoke-Checked { npm.cmd ci --ignore-scripts --no-fund }
            Invoke-Checked { npm.cmd run lint }
            Invoke-Checked { npm.cmd test }
            Invoke-Checked { npm.cmd run build }
        } finally { Pop-Location }
    }
    if ($Suite -in @('all', 'backend')) {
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
    }
    Write-Host 'Implemented checks passed. This is not yet the complete engineering release gate.'
} finally { Pop-Location }
