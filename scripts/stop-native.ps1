$ErrorActionPreference='Stop'
$root=Split-Path $PSScriptRoot -Parent
$record=Join-Path $root '.local/native/processes.json'
if (!(Test-Path $record)) { throw 'No native process record exists.' }
$state=Get-Content $record -Raw | ConvertFrom-Json
foreach ($name in @('app','risk')) {
    $process=Get-Process -Id $state.$name -ErrorAction SilentlyContinue
    $expected=$state.($name+'Start')
    if ($process -and $process.StartTime.ToUniversalTime().ToString('o') -eq $expected) { Stop-Process -Id $process.Id }
}
$expectedData=[IO.Path]::GetFullPath((Join-Path $root '.local/native/data'))
if ([IO.Path]::GetFullPath($state.data) -ne $expectedData) { throw 'Refusing to stop an unexpected database directory.' }
& "$($state.postgresBin)/pg_ctl.exe" -D $expectedData status | Out-Null
if ($LASTEXITCODE -eq 0) {
    & "$($state.postgresBin)/pg_ctl.exe" -D $expectedData -m fast -w stop
    if ($LASTEXITCODE -ne 0) { throw 'Database stop failed.' }
} elseif ($LASTEXITCODE -ne 3) { throw 'Cannot verify database process status.' }
Remove-Item -LiteralPath $record
Write-Host 'Native services stopped; all database files preserved.'
