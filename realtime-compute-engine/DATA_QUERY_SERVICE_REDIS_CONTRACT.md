# data-query-service Redis 指标对接文档

本文档描述当前 `live-insight-processor`（Flink 作业）会从 Kafka 埋点中识别哪些事件，以及会持久化哪些 Redis 指标，供 `data-query-service` 开发查询接口使用。

## 1. 结论速览

### 1.1 当前埋点事件名称

业务侧当前规划上报 3 类埋点事件，字段名为 `eventType`：

| eventType | 来源服务 | 含义 | 当前 Flink 是否计算 |
|---|---|---|---|
| `user_register` | `user-service` | 用户注册事件 | 否，仅进入 Kafka 原始事件流 |
| `user_login` | `user-service` | 用户登录事件 | 否，仅进入 Kafka 原始事件流 |
| `conversation` | `agent-service` | 一次对话完成事件 | 是，计算 PV、Token、UV、活跃用户 |

> 兼容说明：当前 Flink 代码也兼容旧字段 `event = "conversation"`，但新服务开发请统一使用 `eventType`。

### 1.2 当前 Flink 持久化到 Redis 的指标数量

当前 Flink **不会把原始事件逐条持久化到 Redis**，只会持久化聚合后的实时指标。

当前一共持久化 **4 类 Redis 指标**：

| 指标 | Redis Key 模板 | Redis 类型 | 窗口 | 来源事件 |
|---|---|---|---|---|
| 当前分钟对话量 PV | `realtime:pv:{windowEnd}` | String | 1 分钟滚动窗口 | `conversation` |
| 当前分钟 Token 消耗 | `realtime:tokens:{windowEnd}` | String | 1 分钟滚动窗口 | `conversation` |
| 最近 5 分钟 UV | `realtime:uv:{windowEnd}` | String | 5 分钟滚动窗口 | `conversation` |
| 最近 5 分钟活跃用户 | `realtime:active-users:{windowEnd}` | Set | 5 分钟滚动窗口 | `conversation` |

换句话说：

- **事件名称有 3 个**：`user_register`、`user_login`、`conversation`。
- **当前会被 Flink 计算并写入 Redis 的事件只有 1 个**：`conversation`。
- **当前 Redis 中持久化的指标有 4 类**：`pv`、`tokens`、`uv`、`active-users`。

## 2. Kafka 原始事件格式

Kafka Topic：

```text
data-collect-events
```

标准事件示例：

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

字段说明：

| 字段 | 类型 | 必填 | 说明 |
|---|---:|---:|---|
| `source` | string | 建议 | 来源服务，例如 `agent-service`、`user-service` |
| `userId` | string | 是 | 用户 ID；UV 和活跃用户依赖此字段 |
| `eventType` | string | 是 | 事件名称，当前见第 1.1 节 |
| `tokensUsed` | number | `conversation` 必填 | 本次对话消耗 Token 数；负数会按 0 处理 |
| `model` | string | 否 | 模型名称，例如 `deepseek-v4-flash`；当前 Flink 不聚合该字段 |
| `responseTime` | number | 否 | 响应耗时，单位 ms；当前 Flink 不聚合该字段 |
| `timestamp` | number | 是 | 事件时间戳，Unix epoch milliseconds |

## 3. Redis 指标详情

### 3.1 `realtime:pv:{windowEnd}`

含义：1 分钟窗口内的全局对话次数。

示例：

```text
Key:   realtime:pv:1716900060000
Type:  String
Value: 42
```

查询命令：

```redis
GET realtime:pv:1716900060000
```

`data-query-service` 建议返回：

```json
{
  "windowEnd": 1716900060000,
  "value": 42
}
```

### 3.2 `realtime:tokens:{windowEnd}`

含义：1 分钟窗口内的 Token 消耗总量。

示例：

```text
Key:   realtime:tokens:1716900060000
Type:  String
Value: 12050
```

查询命令：

```redis
GET realtime:tokens:1716900060000
```

`data-query-service` 建议返回：

```json
{
  "windowEnd": 1716900060000,
  "value": 12050
}
```

### 3.3 `realtime:uv:{windowEnd}`

含义：5 分钟窗口内的独立用户数。

示例：

```text
Key:   realtime:uv:1716900300000
Type:  String
Value: 18
```

查询命令：

```redis
GET realtime:uv:1716900300000
```

`data-query-service` 建议返回：

```json
{
  "windowEnd": 1716900300000,
  "value": 18
}
```

### 3.4 `realtime:active-users:{windowEnd}`

含义：5 分钟窗口内的活跃用户 ID 集合。

示例：

```text
Key:   realtime:active-users:1716900300000
Type:  Set
Value: ["u123", "u456", "u789"]
```

查询命令：

```redis
SMEMBERS realtime:active-users:1716900300000
```

`data-query-service` 建议返回：

```json
{
  "windowEnd": 1716900300000,
  "users": ["u123", "u456", "u789"]
}
```

## 4. `windowEnd` 规则

`windowEnd` 是 Flink 事件时间窗口结束时间，单位为毫秒。

当前窗口类型：

| 指标 | 窗口大小 | 示例 windowEnd |
|---|---:|---|
| PV | 1 分钟 | `10:01:00.000` 对应毫秒时间戳 |
| Token | 1 分钟 | `10:01:00.000` 对应毫秒时间戳 |
| UV | 5 分钟 | `10:05:00.000` 对应毫秒时间戳 |
| Active Users | 5 分钟 | `10:05:00.000` 对应毫秒时间戳 |

注意：

- Flink 使用事件时间，不是处理时间。
- Watermark 允许 5 秒乱序。
- 窗口结果通常会在窗口结束并等待 watermark 推进后写入 Redis。
- 查询“当前分钟”时，当前还未结束的窗口通常没有结果，建议查询最近一个已经完成的窗口。

## 5. TTL 规则

默认 TTL：

| 指标 | 默认 TTL | 启动参数 |
|---|---:|---|
| `realtime:pv:*` | 180 秒 | `--redis.one-minute.ttl.seconds` |
| `realtime:tokens:*` | 180 秒 | `--redis.one-minute.ttl.seconds` |
| `realtime:uv:*` | 600 秒 | `--redis.five-minute.ttl.seconds` |
| `realtime:active-users:*` | 600 秒 | `--redis.five-minute.ttl.seconds` |

如果 Redis key 不存在，`data-query-service` 应返回默认值：

| 接口 | 默认值 |
|---|---|
| `/api/data/realtime/pv` | `0` |
| `/api/data/realtime/tokens` | `0` |
| `/api/data/realtime/uv` | `0` |
| `/api/data/realtime/active-users` | `[]` |
| `/api/data/trends` | 缺失窗口补 `0` |

## 6. data-query-service 查询建议

### 6.1 查询最近 1 分钟指标

适用于：

- `/api/data/realtime/pv`
- `/api/data/realtime/tokens`

建议逻辑：

1. 获取当前时间 `nowMs`。
2. 计算最近几个已经结束的 1 分钟窗口结束时间。
3. 从近到远尝试查询：当前分钟结束点、上一分钟结束点、再上一分钟结束点。
4. 找到第一个存在的 key 就返回。
5. 都不存在则返回 `0`。

窗口结束时间计算示例：

```java
long minute = 60_000L;
long currentWindowEnd = ((nowMs / minute) + 1) * minute;
long lastCompletedWindowEnd = (nowMs / minute) * minute;
```

生产查询建议优先从 `lastCompletedWindowEnd` 开始向前找，因为 `currentWindowEnd` 对应的窗口可能尚未输出。

### 6.2 查询最近 5 分钟指标

适用于：

- `/api/data/realtime/uv`
- `/api/data/realtime/active-users`

建议逻辑与 1 分钟类似，但窗口步长是 5 分钟：

```java
long fiveMinutes = 5 * 60_000L;
long lastCompletedWindowEnd = (nowMs / fiveMinutes) * fiveMinutes;
```

### 6.3 查询趋势接口

适用于：

```text
GET /api/data/trends?type=conversation&range=30m
```

建议：

- `type=conversation` 查询 `realtime:pv:{windowEnd}`。
- 如果后续支持 `type=tokens`，查询 `realtime:tokens:{windowEnd}`。
- `range=30m` 表示查询最近 30 个 1 分钟窗口。
- 某个窗口 key 不存在时补 `0`。

返回示例：

```json
{
  "type": "conversation",
  "range": "30m",
  "points": [
    { "windowEnd": 1716900000000, "value": 12 },
    { "windowEnd": 1716900060000, "value": 15 },
    { "windowEnd": 1716900120000, "value": 0 }
  ]
}
```

## 7. 当前未持久化的内容

当前版本暂不持久化以下内容：

| 内容 | 当前状态 | 后续可扩展方向 |
|---|---|---|
| 原始事件明细 | 不写 Redis | 如需审计，保留在 Kafka 或写入 OLAP/对象存储 |
| `user_register` 指标 | 未计算 | 可增加注册数窗口指标，例如 `realtime:register:{windowEnd}` |
| `user_login` 指标 | 未计算 | 可增加登录数窗口指标，例如 `realtime:login:{windowEnd}` |
| 模型维度指标 | 未计算 | 可按 `model` 分组统计 Token/PV |
| 响应耗时指标 | 未计算 | 可增加平均耗时、P95/P99 延迟 |
| 异常对话告警 | 未实现 | 可用 Flink CEP 写入 `alert-events` 或 Redis List |

## 8. 本地 Redis 验证命令

查看所有实时指标 key：

```powershell
redis-cli keys "realtime:*"
```

查看最近某个 PV key：

```powershell
redis-cli get "realtime:pv:1716900060000"
```

查看最近某个活跃用户集合：

```powershell
redis-cli smembers "realtime:active-users:1716900300000"
```

查看 key 剩余 TTL：

```powershell
redis-cli ttl "realtime:pv:1716900060000"
```

