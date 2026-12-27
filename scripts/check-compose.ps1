param([string]$ComposeExecutable)
$ErrorActionPreference = 'Stop'
$root = Split-Path $PSScriptRoot -Parent
Push-Location $root
try {
    # Capture interpolated secrets in memory only; never print the resolved model.
    if ($ComposeExecutable) {
        $raw = & $ComposeExecutable config --format json
    } else {
        $raw = & docker compose config --format json
    }
    if ($LASTEXITCODE -ne 0) { throw 'Compose configuration could not be resolved.' }
    $model = ($raw -join "`n") | ConvertFrom-Json
    if (!$model.networks.local.internal) { throw 'Runtime network must be internal.' }
    $names = @($model.services.PSObject.Properties.Name | Sort-Object)
    if (($names -join ',') -ne 'app,db,risk') { throw 'Unexpected service inventory.' }
    foreach ($name in $names) {
        $service = $model.services.$name
        if ($service.privileged -or $service.network_mode -or $service.pid -or $service.devices -or $service.cap_add) {
            throw "Unsafe host access for $name."
        }
        if ((@($service.networks.PSObject.Properties.Name) -join ',') -ne 'local') {
            throw "Unexpected network for $name."
        }
        if (!$service.healthcheck.test) { throw "Missing health check for $name." }
        if ($service.image -and $service.image -notmatch '@sha256:[a-f0-9]{64}$') {
            throw "Unpinned image for $name."
        }
        if ($name -ne 'app' -and $service.ports) { throw 'Only the app may publish a port.' }
    }
    $ports = @($model.services.app.ports)
    if ($ports.Count -ne 1 -or $ports[0].host_ip -ne '127.0.0.1' -or $ports[0].target -ne 8080) {
        throw 'App must expose only its loopback HTTP port.'
    }
    foreach ($file in @('infra/app.Dockerfile', 'infra/risk.Dockerfile')) {
        foreach ($line in Get-Content $file) {
            if ($line -match '^FROM ' -and $line -notmatch '@sha256:[a-f0-9]{64}(\s|$)') {
                throw "Unpinned build image in $file."
            }
        }
    }
    Write-Host 'PASS Compose configuration policy. Container execution is a separate check.'
} finally { Pop-Location }
