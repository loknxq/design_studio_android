$ErrorActionPreference = 'Stop'
$root = Split-Path -Parent $PSScriptRoot
if (-not (Test-Path (Join-Path $root '.env'))) { & (Join-Path $PSScriptRoot 'init-env.ps1') }
Push-Location $root
try {
    docker compose --env-file .env -f docker-compose.yml up -d --build --wait --wait-timeout 300
    if ($LASTEXITCODE -ne 0) { throw 'Docker Compose failed. Inspect: docker compose logs backend postgres' }
    docker compose --env-file .env -f docker-compose.yml ps
    $line = Get-Content .env | Where-Object { $_ -match '^APP_PORT=' } | Select-Object -Last 1
    $port = if ($env:APP_PORT) { $env:APP_PORT } elseif ($line) { $line.Split('=', 2)[1].Trim() } else { '8085' }
    Write-Host "Ready: http://127.0.0.1:$port/"
    Write-Host 'Login values for admin, manager and viewer are in root .env.'
} finally { Pop-Location }
