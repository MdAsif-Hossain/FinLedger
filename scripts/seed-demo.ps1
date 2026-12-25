param([Parameter(Mandatory=$true)][string]$PostgresBin)
$ErrorActionPreference='Stop'
$root=Split-Path $PSScriptRoot -Parent
if (Test-Path (Join-Path $root '.local/native/data/PG_VERSION')) { throw 'Existing database preserved. Seeding is only allowed on a fresh cluster.' }
& "$PSScriptRoot/start-native.ps1" -PostgresBin $PostgresBin
