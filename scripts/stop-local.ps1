param(
    [string]$EnvFile = (Join-Path (Split-Path -Parent $PSScriptRoot) ".env"),
    [switch]$WithFlink,
    [string]$FlinkComposeFile,
    [switch]$WithVolumes
)

$ErrorActionPreference = "Stop"
$Root = Split-Path -Parent $PSScriptRoot

function Import-DotEnv([string]$Path) {
    if (!(Test-Path $Path)) {
        return
    }

    Get-Content $Path | ForEach-Object {
        $line = $_.Trim()
        if (!$line -or $line.StartsWith("#")) {
            return
        }
        $parts = $line.Split("=", 2)
        if ($parts.Count -ne 2) {
            return
        }
        $name = $parts[0].Trim()
        $value = $parts[1].Trim().Trim('"').Trim("'")
        if ($name) {
            Set-Item -Path "Env:$name" -Value $value
        }
    }
}

function Set-DefaultEnv([string]$Name, [string]$Value) {
    $current = [Environment]::GetEnvironmentVariable($Name, "Process")
    if ([string]::IsNullOrWhiteSpace($current)) {
        Set-Item -Path "Env:$Name" -Value $Value
    }
}

Import-DotEnv $EnvFile
Set-DefaultEnv "COMPOSE_PROJECT_NAME" "agent-platform"
Set-DefaultEnv "FLINK_COMPOSE_FILE" (Join-Path $Root "realtime-compute-engine\docker-compose-flink.yml")
if ([string]::IsNullOrWhiteSpace($FlinkComposeFile)) {
    $FlinkComposeFile = $env:FLINK_COMPOSE_FILE
}

Push-Location $Root
try {
    if ($WithFlink -and ![string]::IsNullOrWhiteSpace($FlinkComposeFile) -and (Test-Path $FlinkComposeFile)) {
        docker compose -f $FlinkComposeFile down
        if ($WithVolumes) {
            docker compose -f $FlinkComposeFile down -v
        }
    }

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

