param(
    [switch]$WithVolumes
)

$ErrorActionPreference = "Stop"
$Root = Split-Path -Parent $PSScriptRoot

Push-Location $Root
try {
    docker compose -f docker-compose-go.yml --profile go-gateway down
    docker compose -f docker-compose.yml down

    if ($WithVolumes) {
        docker compose -f docker-compose-go.yml --profile go-gateway down -v
        docker compose -f docker-compose.yml down -v
    }

    Write-Host "Docker services stopped. Close Spring service PowerShell windows manually if they are still running." -ForegroundColor Green
} finally {
    Pop-Location
}

