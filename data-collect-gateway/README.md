## 简介
设计并实现 Go 高性能数据采集网关，通过协程池与批量压缩，单机稳定承载 10w+ QPS 上报流量。

## 功能
1. 接收数据
2. 数据清洗
3. 数据批量发送kafka
   1. 1000条/批次
   2. 200ms/批次
4. 数据发送失败计入日志

当前支持的埋点事件与 `DATA_QUERY_SERVICE_REDIS_CONTRACT.md` 保持一致：

- `user_register`：用户注册事件
- `user_login`：用户登录事件
- `conversation`：一次对话完成事件，需携带 `tokensUsed`

上报字段使用 `eventType`；为兼容旧数据，仍可用 `event="conversation"` 上报对话事件。

## 运行

默认配置会连接本机 Kafka：`localhost:9092`，topic 为 `data-collect-events`。

```powershell
go run .\cmd
```

## Docker 部署

这个网关很适合直接打成 Docker 镜像部署。当前仓库已经提供：

- `Dockerfile`：多阶段构建 Go 可执行文件
- `docker-compose.yml`：启动多容器演示栈，包含 `gateway`、`kafka`、`redis`

### 方式 1：手动构建镜像并运行

如果你的 Kafka 已经运行在本机 Docker，并通过宿主机 `9092` 端口暴露出来，容器内建议通过 `host.docker.internal:9092` 访问：

```powershell
docker build -t data-collect-gateway-go:latest .
docker run -d --name data-collect-gateway-go -p 8080:8080 -e GIN_MODE=release -e ENABLE_ACCESS_LOG=false -e HTTP_ADDR=:8080 -e KAFKA_BROKERS=host.docker.internal:9092 -e KAFKA_TOPIC=data-collect-events data-collect-gateway-go:latest
```

### 方式 2：使用 compose 启动

如果你希望像“微服务演示项目”那样，把多个组件分开容器部署并通过容器网络互相访问，推荐直接用 `docker compose`。

```powershell
docker compose up -d --build
```

查看日志：

```powershell
docker compose logs -f gateway
```

停止服务：

```powershell
docker compose down
```

当前 compose 会启动：

- `gateway`：Go 数据采集网关
- `kafka`：Kafka 单节点演示实例
- `kafka-init`：初始化 Kafka topic（自动创建 `data-collect-events`）
- `redis`：Redis 演示实例（当前 Go 网关尚未使用，后续 Spring / 统计服务可接入）

### compose 内部是如何互相访问的

`docker compose` 会为所有服务创建同一个默认网络，服务名会自动变成可解析的主机名：

- `gateway` 访问 Kafka：`kafka:29092`
- 未来 Spring 服务访问 Redis：`redis:6379`

也就是说，在 compose 网络内部：

- 不要再写 `localhost`
- 直接写服务名即可

例如当前网关在 compose 里使用：

- `KAFKA_BROKERS=kafka:29092`

而宿主机上如果你想直接访问 Kafka，则仍然走映射端口：

- `localhost:9092`

这也是为什么 compose 里的 Kafka 配置成了双 listener：

- 容器之间用 `kafka:29092`
- 宿主机工具用 `localhost:9092`

### 如果宿主机端口冲突

compose 支持通过环境变量改宿主机暴露端口，默认值如下：

- `GATEWAY_HOST_PORT=8080`
- `KAFKA_EXTERNAL_PORT=9092`
- `REDIS_HOST_PORT=6379`

例如本机端口被占用时：

```powershell
$env:GATEWAY_HOST_PORT='18080'
$env:KAFKA_EXTERNAL_PORT='19092'
$env:REDIS_HOST_PORT='16379'
docker compose up -d --build
```

此时访问地址分别变为：

- 网关：`http://localhost:18080`
- Kafka：`localhost:19092`
- Redis：`localhost:16379`

### 容器启动后验证

```powershell
Invoke-RestMethod -Method Get -Uri http://localhost:8080/health | ConvertTo-Json
Invoke-RestMethod -Method Get -Uri http://localhost:8080/stats | ConvertTo-Json
```

> 如果你只是单独运行网关容器、Kafka 还是宿主机上的独立容器，那么继续使用 `host.docker.internal:9092` 没问题；如果你把它们都放进同一个 compose，就应该改成服务名访问，例如 `kafka:29092`。

可用环境变量：

| 变量 | 默认值 | 说明 |
| --- | --- | --- |
| `GIN_MODE` | `release` | Gin 运行模式，支持 `debug` / `release` / `test` |
| `ENABLE_ACCESS_LOG` | `false` | 是否启用每请求访问日志，压测时建议关闭 |
| `HTTP_ADDR` | `:8080` | HTTP 服务监听地址 |
| `KAFKA_BROKERS` | `localhost:9092` | Kafka broker，多个用英文逗号分隔 |
| `KAFKA_TOPIC` | `data-collect-events` | Kafka topic |
| `BATCH_SIZE` | `1000` | 满多少条触发一次发送 |
| `BATCH_TIMEOUT` | `200ms` | 距离上次 flush 到达该时间后触发发送 |
| `QUEUE_SIZE` | `100000` | HTTP 接收后的内存队列长度 |
| `KAFKA_SEND_TIMEOUT` | `10s` | 单次 Kafka 批量发送超时时间 |
| `SHUTDOWN_TIMEOUT` | `10s` | 优雅关闭等待时间 |

发送测试请求：

```powershell
Invoke-RestMethod -Method Post -Uri http://localhost:8080/report -ContentType 'application/json' -Body '{"source":"agent-service","userId":"u1","eventType":"conversation","tokensUsed":150,"model":"deepseek-v4-flash","responseTime":860,"timestamp":1710000000000}'
```

注册/登录事件示例：

```powershell
Invoke-RestMethod -Method Post -Uri http://localhost:8080/report -ContentType 'application/json' -Body '{"source":"user-service","userId":"u1","eventType":"user_register","timestamp":1710000000000}'
Invoke-RestMethod -Method Post -Uri http://localhost:8080/report -ContentType 'application/json' -Body '{"source":"user-service","userId":"u1","eventType":"user_login","timestamp":1710000000000}'
```

健康检查：

```powershell
Invoke-RestMethod -Method Get -Uri http://localhost:8080/health | ConvertTo-Json
```

运行时统计：

```powershell
Invoke-RestMethod -Method Get -Uri http://localhost:8080/stats | ConvertTo-Json
```

`/stats` 会返回：

- 接收请求数
- 成功入队数
- JSON 绑定失败数
- 校验失败数
- 队列已满次数
- Kafka 批次尝试/成功/失败数
- Kafka 消息尝试/成功/失败数
- 当前队列长度、容量、使用率
- 当前仍在队列或发送中的 `inFlight` 数量

## 压测

项目自带一个最小压测工具，可直接压 `POST /report`。默认会随机发送当前支持的 `user_register`、`user_login`、`conversation` 事件；如需固定请求体，可通过 `-payload` 指定。

```powershell
go run .\cmd\loadtest -url http://localhost:8080/report -duration 10s -concurrency 200
```

压测输出包含：

- 实际请求数
- 实际 QPS
- 2xx 成功率
- 各状态码分布
- 平均延迟、P50、P95、P99、最大延迟

建议按阶梯方式压测，例如：

```powershell
go run .\cmd\loadtest -url http://localhost:8080/report -duration 15s -concurrency 100
go run .\cmd\loadtest -url http://localhost:8080/report -duration 15s -concurrency 500
go run .\cmd\loadtest -url http://localhost:8080/report -duration 15s -concurrency 1000
```

如果要验证 `10w QPS`，不要只看接口返回成功，还需要同时确认：

1. 压测期间 `503` 没有明显增长
2. Kafka topic offset 持续增长
3. 服务 CPU、内存、网络没有打满后抖动
4. P95 / P99 延迟仍在可接受范围内

仅在本机单机回环压测时，压测机本身往往会先成为瓶颈。要证明“单机稳定承载 10w+ QPS”，更稳妥的做法是将压测客户端与网关服务分开部署，再结合 Kafka offset 和机器资源使用情况一起判断。

