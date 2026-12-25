$ErrorActionPreference = 'Stop'
$root = Split-Path $PSScriptRoot -Parent
$target = Join-Path $root '.env'
if (Test-Path $target) { throw '.env already exists. Existing credentials were preserved.' }
function New-LocalSecret {
    $bytes = New-Object byte[] 32
    $rng = [System.Security.Cryptography.RandomNumberGenerator]::Create()
    try { $rng.GetBytes($bytes) } finally { $rng.Dispose() }
    return ([BitConverter]::ToString($bytes)).Replace('-', '').ToLowerInvariant()
}
$content = Get-Content (Join-Path $root '.env.example') -Raw
foreach ($key in @('DB_PASSWORD', 'DB_MIGRATION_PASSWORD', 'RISK_TOKEN', 'DEMO_PASSWORD')) {
    $content = $content.Replace("$key=GENERATE_LOCALLY", "$key=$(New-LocalSecret)")
}
[IO.File]::WriteAllText($target, $content, (New-Object Text.UTF8Encoding($false)))
Write-Host 'Created ignored .env with generated local secrets.'
