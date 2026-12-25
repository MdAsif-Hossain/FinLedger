$ErrorActionPreference='Stop'
$root=Split-Path $PSScriptRoot -Parent
$data=[IO.Path]::GetFullPath((Join-Path $root '.local/native/data'))
if (Test-Path (Join-Path $root '.local/native/processes.json')) { throw 'Stop native services before resetting.' }
if (Test-Path (Join-Path $data 'postmaster.pid')) { throw 'Database appears to be running. Reset refused.' }
Write-Host "This deletes ONLY the disposable native demo cluster at $data."
if ((Read-Host 'Type DELETE FINLEDGER DEMO to continue') -ne 'DELETE FINLEDGER DEMO') { throw 'Reset cancelled.' }
$allowed=[IO.Path]::GetFullPath((Join-Path $root '.local/native/data'))
if ($data -ne $allowed -or !$data.StartsWith([IO.Path]::GetFullPath($root)+[IO.Path]::DirectorySeparatorChar)) { throw 'Unexpected reset target.' }
if (Test-Path $data) { Remove-Item -LiteralPath $data -Recurse -Force }
Write-Host 'Disposable native demo reset. Run start-native.ps1 to create a fresh seed.'
