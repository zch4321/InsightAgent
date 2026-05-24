param(
    [string]$EnvFile = (Join-Path (Split-Path -Parent $PSScriptRoot) ".env"),
    [switch]$SkipGoGateway,
    [switch]$WithFlink,
    [string]$FlinkComposeFile,
    [switch]$DockerSpring,
    [switch]$SkipSpring
)

$ErrorActionPreference = "Stop"
$Root = Split-Path -Parent $PSScriptRoot

function Import-DotEnv([string]$Path) {
    if (!(Test-Path $Path)) {
        Write-Host "No .env found at $Path, using script/application defaults. Copy .env.example to .env to customize." -ForegroundColor Yellow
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

function Escape-SingleQuote([string]$Value) {
    return $Value.Replace("'", "''")
}

function Start-SpringService([string]$Module, [string]$Title) {
    $command = @"
Set-Location '$((Escape-SingleQuote $Root))'
`$env:NACOS_SERVER_ADDR='$(Escape-SingleQuote $env:NACOS_SERVER_ADDR)'
`$env:DB_HOST='$(Escape-SingleQuote $env:DB_HOST)'
`$env:DB_USER='$(Escape-SingleQuote $env:DB_USER)'
`$env:DB_PASSWORD='$(Escape-SingleQuote $env:DB_PASSWORD)'
`$env:REDIS_HOST='$(Escape-SingleQuote $env:REDIS_HOST)'
`$env:REDIS_PORT='$(Escape-SingleQuote $env:REDIS_PORT)'
`$env:JWT_SECRET='$(Escape-SingleQuote $env:JWT_SECRET)'
`$env:INTERNAL_TOKEN='$(Escape-SingleQuote $env:INTERNAL_TOKEN)'
`$env:TRACKING_REPORT_URL='$(Escape-SingleQuote $env:TRACKING_REPORT_URL)'
mvn -pl $Module spring-boot:run
"@
    Write-Host "Starting $Module in a new PowerShell window..."
    Start-Process powershell.exe -ArgumentList @("-NoExit", "-Command", $command) -WindowStyle Normal | Out-Null
}

Import-DotEnv $EnvFile

Set-DefaultEnv "POSTGRES_DB" "agent_platform"
Set-DefaultEnv "COMPOSE_PROJECT_NAME" "agent-platform"
Set-DefaultEnv "POSTGRES_HOST_PORT" "5432"
Set-DefaultEnv "DB_HOST" "localhost"
Set-DefaultEnv "DB_USER" "postgres"
Set-DefaultEnv "DB_PASSWORD" "postgres"
Set-DefaultEnv "KAFKA_EXTERNAL_PORT" "9092"
Set-DefaultEnv "REDIS_HOST" "localhost"
Set-DefaultEnv "REDIS_HOST_PORT" "6379"
Set-DefaultEnv "REDIS_PORT" "6379"
Set-DefaultEnv "GATEWAY_HOST_PORT" "18080"
Set-DefaultEnv "NACOS_SERVER_ADDR" "localhost:8848"
Set-DefaultEnv "JWT_SECRET" "change-me-change-me-change-me-change-me"
Set-DefaultEnv "INTERNAL_TOKEN" "change-me-internal-token"
Set-DefaultEnv "TRACKING_REPORT_URL" "http://localhost:$env:GATEWAY_HOST_PORT/report"
Set-DefaultEnv "GO_GATEWAY_DOCKERFILE" "Dockerfile"
Set-DefaultEnv "GO_GATEWAY_PROJECT" (Join-Path $Root "data-collect-gateway")
Set-DefaultEnv "FLINK_COMPOSE_FILE" (Join-Path $Root "realtime-compute-engine\docker-compose-flink.yml")
if ([string]::IsNullOrWhiteSpace($FlinkComposeFile)) {
    $FlinkComposeFile = $env:FLINK_COMPOSE_FILE
}

Push-Location $Root
try {
    Write-Host "Starting Nacos and PostgreSQL..."
    docker compose -f docker-compose.yml up -d nacos postgres

    if ($SkipGoGateway) {
        Write-Host "Starting Kafka and Redis without Go gateway..."
        docker compose -f docker-compose-go.yml up -d kafka kafka-init redis
    } elseif ([string]::IsNullOrWhiteSpace($env:GO_GATEWAY_PROJECT)) {
        Write-Host "GO_GATEWAY_PROJECT is not set. Starting Kafka and Redis only; Go gateway will not be built." -ForegroundColor Yellow
        Write-Host "Set GO_GATEWAY_PROJECT in .env to the separate Go gateway project path, then rerun this script."
        docker compose -f docker-compose-go.yml up -d kafka kafka-init redis
    } else {
        Write-Host "Starting Kafka, Redis and Go data-collect gateway from $env:GO_GATEWAY_PROJECT..."
        docker compose -f docker-compose-go.yml --profile go-gateway up -d --build kafka kafka-init redis gateway
    }

    if ($WithFlink) {
        if ([string]::IsNullOrWhiteSpace($FlinkComposeFile)) {
            Write-Host "WithFlink was specified but FLINK_COMPOSE_FILE is not set. Skipping Flink." -ForegroundColor Yellow
        } elseif (!(Test-Path $FlinkComposeFile)) {
            Write-Host "Flink compose file not found: $FlinkComposeFile. Skipping Flink." -ForegroundColor Yellow
        } else {
            $FlinkProjectRoot = Split-Path -Parent $FlinkComposeFile
            $FlinkPom = Join-Path $FlinkProjectRoot "pom.xml"
            if (Test-Path $FlinkPom) {
                Write-Host "Building Flink job from $FlinkProjectRoot..."
                Push-Location $FlinkProjectRoot
                try {
                    mvn -q package -DskipTests
                } finally {
                    Pop-Location
                }
            }
            Write-Host "Starting Flink services from $FlinkComposeFile using COMPOSE_PROJECT_NAME=$env:COMPOSE_PROJECT_NAME..."
            if ([string]::IsNullOrWhiteSpace($env:FLINK_COMPOSE_PROFILES)) {
                docker compose -f $FlinkComposeFile up -d
            } else {
                docker compose -f $FlinkComposeFile --profile $env:FLINK_COMPOSE_PROFILES up -d
            }
        }
    }

    if (!$SkipSpring) {
        if ($DockerSpring) {
            Write-Host "Starting Spring services as Docker containers..."
            docker compose -f docker-compose.yml --profile spring-services up -d --build spring-gateway user-service agent-service data-query-service
        } else {
            Start-SpringService "user-service" "user-service"
            Start-SpringService "agent-service" "agent-service"
            Start-SpringService "data-query-service" "data-query-service"
            Start-SpringService "gateway" "gateway"
        }
    }

    Write-Host "Local startup commands submitted." -ForegroundColor Green
    Write-Host "Tracking report URL: $env:TRACKING_REPORT_URL"
} finally {
    Pop-Location
}

