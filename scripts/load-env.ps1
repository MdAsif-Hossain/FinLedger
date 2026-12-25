$ErrorActionPreference = 'Stop'
$root = Split-Path $PSScriptRoot -Parent
$config = Join-Path $root '.env'
if (!(Test-Path $config)) { throw 'Run scripts/setup-local.ps1 first.' }
foreach ($line in Get-Content $config) {
    if (!$line.Trim() -or $line.TrimStart().StartsWith('#')) { continue }
    $parts = $line.Split('=', 2)
    if ($parts.Count -ne 2 -or $parts[0] -notmatch '^[A-Z_][A-Z0-9_]*$') { throw 'Invalid .env line.' }
    [Environment]::SetEnvironmentVariable($parts[0], $parts[1], 'Process')
}
foreach ($key in @('DB_PASSWORD','DB_MIGRATION_PASSWORD','RISK_TOKEN','DEMO_PASSWORD')) {
    $value = [Environment]::GetEnvironmentVariable($key, 'Process')
    if (!$value -or $value -eq 'GENERATE_LOCALLY') { throw "Generate local $key before starting." }
}
