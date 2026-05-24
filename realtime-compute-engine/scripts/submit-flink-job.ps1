param(
    [string]$JobManagerContainer = "flink-jobmanager",
    [string]$JarPath = "/opt/flink/usrlib/live-insight-processor-1.0-SNAPSHOT.jar",
    [string]$KafkaBootstrapServers = "kafka:29092",
    [string]$KafkaTopic = "data-collect-events",
    [string]$KafkaGroupId = "live-insight-processor",
    [ValidateSet("latest", "earliest")]
    [string]$KafkaStartingOffset = "latest",
    [string]$RedisHost = "redis",
    [int]$RedisPort = 6379
)

$ErrorActionPreference = "Stop"

Write-Host "Checking Flink JobManager container: $JobManagerContainer"
docker exec $JobManagerContainer sh -c "test -f '$JarPath'"

Write-Host "Submitting Flink job..."
docker exec $JobManagerContainer flink run -d `
    -c org.zch.RealtimePVJob `
    $JarPath `
    --kafka.bootstrap.servers $KafkaBootstrapServers `
    --kafka.topic $KafkaTopic `
    --kafka.group.id $KafkaGroupId `
    --kafka.starting.offset $KafkaStartingOffset `
    --redis.host $RedisHost `
    --redis.port $RedisPort

Write-Host "Current Flink jobs:"
docker exec $JobManagerContainer flink list

