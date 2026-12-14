$ErrorActionPreference = 'Stop'
$root = Split-Path -Parent $PSScriptRoot
Push-Location $root
try {
    docker compose --env-file .env -f docker-compose.yml down
    if ($LASTEXITCODE -ne 0) { throw 'Docker Compose stop failed.' }
    Write-Host 'Containers stopped. The PostgreSQL named volume and data remain.'
} finally { Pop-Location }
