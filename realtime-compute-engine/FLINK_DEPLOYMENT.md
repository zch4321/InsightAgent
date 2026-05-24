# Flink 计算作业本地 Docker 部署说明

本文档说明如何在本地用 Docker 启动 Flink standalone 集群，并提交 `live-insight-processor` 作业。

## 1. 部署结论

是的，这部分建议这样部署：

1. 使用 Docker 启动 Flink JobManager + TaskManager。
2. 使用 Maven 打包本项目生成 fat jar。
3. 将 jar 提交到 Flink 集群运行。
4. Flink 作业从 Kafka 读取 `data-collect-events`，将聚合指标写入 Redis。

本仓库已提供：

```text
docker-compose-flink.yml
```

它只启动 Flink，不包含 Kafka、Redis、Go 采集网关。Kafka/Redis 可以继续使用你已有的 `docker-compose-go.yml` 或其他本地服务。

> 重要：`docker compose -f docker-compose-flink.yml up -d` 只会启动 Flink 集群，不会自动运行计算作业。启动后还必须执行第 5 节的 `flink run` 或 `scripts/submit-flink-job.ps1` 提交 jar。

## 2. 架构关系

```text
Go 采集网关 -> Kafka(data-collect-events) -> Flink Job -> Redis(realtime:*) -> data-query-service
```

Flink 部署后需要能访问：

| 依赖 | 推荐地址 |
|---|---|
| Kafka 与 Flink 在同一个 Docker 网络 | `kafka:29092` |
| Redis 与 Flink 在同一个 Docker 网络 | `redis:6379` |
| Kafka 暴露在宿主机，且 advertised listener 支持宿主机访问 | `host.docker.internal:9092` |
| Redis 暴露在宿主机 | `host.docker.internal:6379` |

> 推荐方式：让 Flink、Kafka、Redis 处于同一个 Docker 网络，然后 Flink 使用 `kafka:29092` 和 `redis:6379`。

## 3. 第一步：打包 Flink 作业

在项目根目录执行：

```powershell
mvn clean package
```

成功后会生成：

```text
target/live-insight-processor-1.0-SNAPSHOT.jar
```

当前项目编译目标是 Java 17，用于匹配常用 Flink Docker Java17 镜像。

## 4. 第二步：启动 Flink Docker

在项目根目录执行：

```powershell
docker compose -f docker-compose-flink.yml up -d
```

查看容器：

```powershell
docker compose -f docker-compose-flink.yml ps
```

Flink Web UI：

```text
http://localhost:18081
```

> 这里宿主机端口使用 `18081`，避免和 PRD 中 `user-service` 的 `8081` 冲突。

## 5. 第三步：提交 jar

本仓库的 `docker-compose-flink.yml` 已经把宿主机 `./target` 目录挂载到容器内：

```text
/opt/flink/usrlib
```

因此打包后不需要手动上传 jar，可以直接在 JobManager 容器中提交。

### 5.0 一键提交脚本

推荐直接使用脚本提交：

```powershell
.\scripts\submit-flink-job.ps1 `
  -KafkaBootstrapServers kafka:29092 `
  -RedisHost redis `
  -KafkaStartingOffset latest
```

如果 Kafka 中已经有历史测试数据，希望从头消费一次，使用：

```powershell
.\scripts\submit-flink-job.ps1 `
  -KafkaBootstrapServers kafka:29092 `
  -RedisHost redis `
  -KafkaStartingOffset earliest
```

提交后检查：

```powershell
docker exec flink-jobmanager flink list
```

如果显示 `No running jobs.`，说明只是 Flink 集群启动了，但作业还没有提交或已经失败退出。

### 5.1 推荐：Kafka/Redis 与 Flink 在同一 Docker 网络

如果 Kafka 容器名是 `kafka`，Redis 容器名是 `redis`，并且 Flink 能和它们互相访问，执行：

```powershell
docker exec -it flink-jobmanager flink run -d `
  -c org.zch.RealtimePVJob `
  /opt/flink/usrlib/live-insight-processor-1.0-SNAPSHOT.jar `
  --kafka.bootstrap.servers kafka:29092 `
  --kafka.topic data-collect-events `
  --redis.host redis `
  --redis.port 6379
```

### 5.2 备选：Kafka/Redis 通过宿主机访问

如果 Kafka、Redis 暴露在宿主机端口上，可以尝试：

```powershell
docker exec -it flink-jobmanager flink run -d `
  -c org.zch.RealtimePVJob `
  /opt/flink/usrlib/live-insight-processor-1.0-SNAPSHOT.jar `
  --kafka.bootstrap.servers host.docker.internal:9092 `
  --kafka.topic data-collect-events `
  --redis.host host.docker.internal `
  --redis.port 6379
```

注意：Kafka 是否能用 `host.docker.internal:9092`，取决于 Kafka 的 `advertised.listeners` 配置。如果 Flink 日志里出现连接 `localhost:9092` 失败，说明 Kafka 广播地址不适合容器访问，应该改用同 Docker 网络内的 `kafka:29092`。

## 6. 如果需要手动上传 jar

一般不需要，因为当前 Compose 已挂载 `./target`。

如果你不想挂载目录，也可以用 `docker cp`：

```powershell
docker cp target/live-insight-processor-1.0-SNAPSHOT.jar flink-jobmanager:/opt/flink/usrlib/live-insight-processor-1.0-SNAPSHOT.jar
```

然后再执行 `flink run`。

## 7. 查看作业状态

查看 Flink 作业列表：

```powershell
docker exec -it flink-jobmanager flink list
```

查看容器日志：

```powershell
docker logs -f flink-jobmanager
```

```powershell
docker logs -f flink-taskmanager
```

也可以打开：

```text
http://localhost:18081
```

在 Flink Web UI 中查看 Job 状态、吞吐、失败信息和 Checkpoint。

## 8. 端到端验证

### 8.1 发送测试事件

如果 Go 采集网关暴露在宿主机 `18080`：

```powershell
$ts = [DateTimeOffset]::UtcNow.ToUnixTimeMilliseconds()
$body = "[{`"source`":`"agent-service`",`"userId`":`"u1`",`"eventType`":`"conversation`",`"tokensUsed`":12,`"timestamp`":$ts},{`"source`":`"agent-service`",`"userId`":`"u2`",`"eventType`":`"conversation`",`"tokensUsed`":20,`"timestamp`":$($ts + 1000)}]"
Invoke-RestMethod -Method Post -Uri 'http://localhost:18080/report' -ContentType 'application/json' -Body $body
```

### 8.2 等待窗口结束

PV 和 Token 是 1 分钟窗口，UV 和活跃用户是 5 分钟窗口。

因为使用事件时间 + 5 秒 Watermark，窗口不会在事件到达瞬间立刻写 Redis。测试时建议持续发送几条当前时间事件，或者等待窗口结束后再查 Redis。

### 8.3 检查 Redis

如果 Redis 在宿主机：

```powershell
redis-cli keys "realtime:*"
```

如果 Redis 在 Docker 容器中：

```powershell
docker exec -it redis redis-cli keys "realtime:*"
```

查看具体值：

```powershell
redis-cli get "realtime:pv:<windowEnd>"
redis-cli get "realtime:tokens:<windowEnd>"
redis-cli get "realtime:uv:<windowEnd>"
redis-cli smembers "realtime:active-users:<windowEnd>"
```

## 9. 停止 Flink

```powershell
docker compose -f docker-compose-flink.yml down
```

## 10. data-query-service 对接文档

Redis key、类型、TTL、查询策略见：

```text
DATA_QUERY_SERVICE_REDIS_CONTRACT.md
```

