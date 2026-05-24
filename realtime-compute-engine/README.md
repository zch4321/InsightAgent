## live-insight-processor 功能说明

> Flink Docker 本地部署请查看：[`FLINK_DEPLOYMENT.md`](./FLINK_DEPLOYMENT.md)

> `data-query-service` 开发对接请优先查看：[`DATA_QUERY_SERVICE_REDIS_CONTRACT.md`](./DATA_QUERY_SERVICE_REDIS_CONTRACT.md)

### 1. 整体定位
它是一个 **Flink DataStream 作业**，作为整个数据链路的“流式计算核心”，负责消费 Kafka 中的原始埋点事件，执行窗口聚合，并将实时指标结果写入 Redis，供下游查询服务使用。

### 2. 输入：Kafka 原始事件
- **Topic 名称**：`data-collect-events`
- **消息格式**：JSON 字符串，包含字段（举例）：
  ```json
  {
    "source": "agent-service",
    "userId": "u123",
    "eventType": "conversation",
    "tokensUsed": 150,
    "model": "deepseek-v4-flash",
    "responseTime": 860,
    "timestamp": 1716900000000
  }
  ```
- **兼容性**：仍兼容旧字段 `event = "conversation"`，但新链路应优先使用 PRD 里的 `eventType`。
- **消费模式**：默认从最新消息开始消费，也可通过 `--kafka.starting.offset earliest` 从最早消息消费，使用事件时间语义。

### 3. 核心计算逻辑
#### 3.1 数据解析
将 JSON 字符串解析为 JVM 对象（如 `Event`），提取 `event`、`timestamp` 等字段。

#### 3.2 提取时间戳和水位线
- 从事件的 `timestamp` 字段提取事件时间（毫秒）。
- 设置 **Watermark 策略**：允许最大乱序时间 5 秒（`BoundedOutOfOrderness`），用于处理网络延迟或 Kafka 分区乱序。

#### 3.3 指标计算（当前版本）
所有指标均过滤 `eventType = "conversation"` 的对话事件。

**指标 1：每分钟全局对话量（PV）**
- 将每条 conversation 事件计数为 `1`。
- 应用 **1 分钟滚动窗口**，得到该分钟对话总数。

**指标 2：每分钟 Token 消耗量**
- 提取 `tokensUsed` 字段，负数按 `0` 处理。
- 应用 **1 分钟滚动窗口**，得到该分钟 Token 总消耗。

**指标 3：最近 5 分钟独立用户数（UV）**
- 提取 `userId`，窗口内使用 Set 去重。
- 应用 **5 分钟滚动窗口**，输出去重用户数。

**指标 4：最近 5 分钟活跃用户列表**
- 与 UV 使用同一个 5 分钟窗口去重结果。
- 将窗口内活跃用户写入 Redis Set，供 `data-query-service` 查询。

### 4. 输出：写入 Redis
- **连接方式**：使用 Flink Redis Connector，连到本地或远程 Redis 实例。
- **写入策略**：
    - `realtime:pv:{windowEnd}`：String，1 分钟窗口对话量。
    - `realtime:tokens:{windowEnd}`：String，1 分钟窗口 Token 消耗量。
    - `realtime:uv:{windowEnd}`：String，5 分钟窗口独立用户数。
    - `realtime:active-users:{windowEnd}`：Set，5 分钟窗口活跃用户 ID。
    - **TTL**：1 分钟指标默认保留 180 秒，5 分钟指标默认保留 600 秒，可通过启动参数覆盖。
- **输出语义**：至少一次（At-Least-Once），无需强一致。

### 5. 故障恢复与状态管理
- **Checkpoint**：启用 Flink checkpoint，周期 10 秒，存储到本地文件系统或内存（本地调试用）。
- 这样作业异常重启后，可以从最近一次 checkpoint 恢复状态（例如窗口内当前未完成的聚合值），保证数据不丢、不重复计算。

### 6. 扩展规划（不一定要现在实现）
- 加入 CEP 规则检测，例如“10 秒内同一用户对话超过 10 次”发出告警到 `alert-events` Topic。
- 引入 Redis Sink 的批量写入优化，提高吞吐。
- 对 UV 使用 HyperLogLog 做近似去重，降低大窗口高并发场景下的状态体积。

### 7. 构建与提交
打包：
```powershell
mvn clean package
```

构建产物：
```text
target/live-insight-processor-1.0-SNAPSHOT.jar
```

宿主机 Flink standalone 示例：
```powershell
flink run -d -c org.zch.RealtimePVJob target/live-insight-processor-1.0-SNAPSHOT.jar `
  --kafka.bootstrap.servers localhost:9092 `
  --kafka.topic data-collect-events `
  --redis.host localhost `
  --redis.port 6379
```

Docker 网络内提交时通常使用：
```powershell
flink run -d -c org.zch.RealtimePVJob target/live-insight-processor-1.0-SNAPSHOT.jar `
  --kafka.bootstrap.servers kafka:29092 `
  --kafka.topic data-collect-events `
  --redis.host redis `
  --redis.port 6379
```

可选参数：
- `--kafka.group.id live-insight-processor`
- `--kafka.starting.offset latest|earliest`
- `--redis.one-minute.ttl.seconds 180`
- `--redis.five-minute.ttl.seconds 600`

### 8. 快速验证
向 Go 网关写入测试埋点后，等待窗口结束，再检查 Redis：
```powershell
$ts = [DateTimeOffset]::UtcNow.ToUnixTimeMilliseconds()
$body = "[{`"source`":`"agent-service`",`"userId`":`"u1`",`"eventType`":`"conversation`",`"tokensUsed`":12,`"timestamp`":$ts},{`"source`":`"agent-service`",`"userId`":`"u2`",`"eventType`":`"conversation`",`"tokensUsed`":20,`"timestamp`":$($ts + 1000)}]"
Invoke-RestMethod -Method Post -Uri 'http://localhost:18080/report' -ContentType 'application/json' -Body $body
redis-cli keys 'realtime:*'
```
