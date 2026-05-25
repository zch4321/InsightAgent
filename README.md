# 智能对话分析与实时数据洞察平台

这是一个围绕 LLM 对话场景做的微服务项目：一边提供用户注册、登录、多轮对话和历史会话管理，一边把对话过程中的埋点事件接入 Kafka，通过 Flink 实时计算 PV、Token 消耗、活跃用户等指标，最后写入 Redis 供数据查询服务读取。

项目重点不只是“调一个大模型接口”，而是把对话服务、用户体系、数据采集、实时计算和指标查询串成一条完整链路，比较适合作为后端 / 微服务 / 实时数据方向的简历项目。

## 项目解决的问题

LLM 应用上线以后，除了对话本身，还需要回答几个很实际的问题：

- 今天有多少次对话？哪些用户比较活跃？
- 每分钟 Token 消耗是多少，成本是否异常？
- 对话接口、用户服务和数据看板之间如何解耦？
- 埋点上报不能影响正常业务请求，应该怎么接？

这个项目的设计思路是：业务服务只负责产生事件，Go 网关负责高并发接入，Kafka 做削峰和解耦，Flink 做实时聚合，Redis 存放可快速查询的窗口结果。

## 总体架构

```text
						 ┌──────────────────────┐
						 │  Spring Cloud Gateway │
						 │  路由 / JWT 鉴权       │
						 └──────────┬───────────┘
									│
		  ┌─────────────────────────┼─────────────────────────┐
		  │                         │                         │
		  ▼                         ▼                         ▼
┌──────────────────┐      ┌──────────────────┐      ┌────────────────────┐
│  user-service    │      │  agent-service   │      │ data-query-service │
│  注册 / 登录 / JWT│      │  LLM 对话 / 历史 │      │ Redis 指标查询      │
│  用户配额管理     │      │  会话缓存 / 埋点 │      │ 实时趋势接口        │
└────────┬─────────┘      └────────┬─────────┘      └─────────▲──────────┘
		 │                         │                          │
		 │ 业务埋点                 │ 业务埋点                  │ 读取聚合结果
		 └──────────────┬──────────┘                          │
						▼                                     │
			  ┌──────────────────┐                            │
			  │ Go 采集网关       │                            │
			  │ Gin / 内存队列    │                            │
			  │ 批量写入 Kafka    │                            │
			  └────────┬─────────┘                            │
					   ▼                                      │
			  ┌──────────────────┐                            │
			  │ Kafka 4.2 KRaft  │                            │
			  │ data-collect-events                          │
			  └────────┬─────────┘                            │
					   ▼                                      │
			  ┌──────────────────┐                            │
			  │ Flink 实时计算    │                            │
			  │ 窗口聚合 / 水印   │                            │
			  └────────┬─────────┘                            │
					   ▼                                      │
			  ┌──────────────────┐                            │
			  │ Redis 7          │◄───────────────────────────┘
			  │ realtime:* 指标   │
			  └──────────────────┘

所有 Spring 服务通过 Nacos 注册发现；用户、会话等业务数据落 PostgreSQL。
```

## 模块说明

| 模块 | 说明 | 主要技术 |
| --- | --- | --- |
| `gateway` | 统一入口，负责路由转发、JWT 校验，并把用户信息透传给下游服务 | Spring Cloud Gateway WebFlux、Nacos、JJWT |
| `user-service` | 用户注册、登录、JWT 签发、用户信息查询、Token 配额更新 | Spring Boot、Spring Security、MyBatis、PostgreSQL |
| `agent-service` | 调用 DeepSeek 兼容 OpenAI 接口完成多轮对话，保存会话历史，并上报对话埋点 | Spring Boot、LangChain4j、MyBatis、Redis、PostgreSQL |
| `data-collect-gateway` | 独立 Go 服务，接收业务埋点，校验后进入内存队列，并按批次写入 Kafka | Go、Gin、kafka-go |
| `realtime-compute-engine` | 消费 Kafka 埋点流，按事件时间做窗口计算，将 PV、Token、活跃用户写入 Redis | Apache Flink、Kafka Connector、Redis Sink |
| `data-query-service` | 面向数据大屏的查询服务，从 Redis 读取实时指标并封装成接口 | Spring Boot、Redis、Nacos |
| `common` | 公共响应结构、埋点事件模型、安全 Header 常量 | Java 21 |

> 当前仓库以后端服务和实时数据链路为主，`frontend` 目录还没有放入前端实现；后端已经预留了用户端和管理端需要的接口。

## 技术栈

### 后端微服务

- Java 21
- Spring Boot 4.0.2
- Spring Cloud 2025.1.1
- Spring Cloud Alibaba 2025.1.0.0
- Spring Cloud Gateway WebFlux
- Nacos Discovery
- Spring Security、JJWT
- MyBatis、PostgreSQL
- Redis Cache / Redis 查询
- springdoc-openapi

### LLM 与对话能力

- LangChain4j 1.3.0
- DeepSeek OpenAI-compatible API
- 多轮会话上下文保存
- 会话历史 Redis 缓存 + PostgreSQL 持久化
- 对话完成后异步上报 `conversation` 埋点事件

### 数据采集与实时计算

- Go 1.25、Gin
- segmentio/kafka-go
- Apache Kafka 4.2.0（KRaft 单节点开发环境）
- Apache Flink 2.0.0
- 事件时间、水印、滚动窗口
- Redis 7 存储实时窗口结果

### 本地环境与部署

- Docker Compose 管理 Nacos、PostgreSQL、Kafka、Redis、Go 采集网关
- PowerShell 脚本一键拉起本地开发环境
- Spring 服务既可以本地 Maven 启动，也可以通过 Docker profile 启动

## 核心链路

### 1. 登录鉴权链路

1. 用户调用 `user-service` 注册或登录。
2. `user-service` 使用 BCrypt 存储密码哈希，登录成功后签发 JWT。
3. 请求进入 `gateway` 后，网关校验 JWT，并把 `X-User-Id`、`X-Username` 透传到下游服务。
4. 下游服务不再重复解析 Token，直接基于网关透传的用户信息处理业务。

### 2. 对话链路

1. 客户端调用 `/api/agent/chat`，请求经过 `gateway` 转发到 `agent-service`。
2. `agent-service` 根据 `conversationId` 读取历史消息，没有会话则创建新会话。
3. 通过 LangChain4j 调用 DeepSeek 模型，得到回复后更新会话消息。
4. 会话数据写入 PostgreSQL，并通过 Redis 缓存降低历史查询压力。
5. 对话结束后上报 `conversation` 埋点，包含用户、模型、耗时和 Token 消耗。

### 3. 实时指标链路

1. `user-service` 和 `agent-service` 将注册、登录、对话事件上报到 Go 采集网关。
2. Go 网关做 JSON 校验和字段清洗，写入内存队列；队列满时返回 `503`，避免拖垮服务本身。
3. 批处理器按 `1000 条` 或 `200ms` 触发一次 Kafka 写入。
4. Flink 消费 `data-collect-events`，只对 `conversation` 事件计算实时指标。
5. 计算结果写入 Redis，例如：
   - `realtime:pv:{windowEnd}`
   - `realtime:tokens:{windowEnd}`
   - `realtime:active-users:{windowEnd}`
6. `data-query-service` 从 Redis 读取最近窗口，提供给后续管理端大屏使用。

## 已实现接口概览

### 用户服务

| 方法 | 路径 | 说明 |
| --- | --- | --- |
| `POST` | `/api/user/register` | 用户注册 |
| `POST` | `/api/user/login` | 登录并返回 JWT |
| `GET` | `/api/user/profile` | 获取当前用户信息 |
| `PUT` | `/api/user/usage` | 内部接口，更新用户 Token 使用量 |

### Agent 服务

| 方法 | 路径 | 说明 |
| --- | --- | --- |
| `POST` | `/api/agent/chat` | 发起一轮对话 |
| `GET` | `/api/agent/conversation` | 查询当前用户会话列表 |

### 数据查询服务

| 方法 | 路径 | 说明 |
| --- | --- | --- |
| `GET` | `/api/data/realtime/pv` | 当前窗口对话量 |
| `GET` | `/api/data/realtime/uv` | 当前窗口活跃用户数 |
| `GET` | `/api/data/realtime/tokens` | 当前窗口 Token 消耗 |
| `GET` | `/api/data/realtime/active-users` | 最近窗口活跃用户列表 |
| `GET` | `/api/data/trends?type=conversation&range=30m` | 趋势数据 |

### Go 采集网关

| 方法 | 路径 | 说明 |
| --- | --- | --- |
| `POST` | `/report` | 上报一条埋点事件 |
| `GET` | `/health` | 健康检查 |
| `GET` | `/stats` | 查看接收、入队、Kafka 写入等运行统计 |

## 本地运行

### 环境要求

- JDK 21
- Maven 3.9+
- Go 1.25+
- Docker / Docker Compose
- Windows PowerShell 5.1+（仓库脚本按 PowerShell 编写）

### 1. 准备配置

```powershell
Copy-Item .env.example .env
```

如果端口没有冲突，默认配置可以直接使用。常用端口如下：

| 组件 | 默认端口 |
| --- | --- |
| Spring Cloud Gateway | `8080` |
| user-service | `8081` |
| agent-service | `8082` |
| data-query-service | `8083` |
| Go 采集网关 | `18080` |
| Nacos | `8848` |
| Kafka | `9092` |
| Redis | `6379` |
| PostgreSQL | `5432` |

### 2. 启动基础环境和 Spring 服务

```powershell
.\scripts\start-local.ps1
```

这个脚本会启动 Nacos、PostgreSQL、Kafka、Redis、Go 采集网关，并在新的 PowerShell 窗口里分别启动 Spring 服务。

如果只想启动中间件，不启动 Spring 服务：

```powershell
.\scripts\start-local.ps1 -SkipSpring
```

如果希望 Spring 服务也以 Docker 容器方式启动：

```powershell
.\scripts\start-local.ps1 -DockerSpring
```

### 3. 可选：启动 Flink 环境

```powershell
.\scripts\start-local.ps1 -WithFlink
```

Flink 工程位于 `realtime-compute-engine`，也可以单独构建：

```powershell
Set-Location .\realtime-compute-engine
mvn package -DskipTests
```

### 4. 停止本地环境

```powershell
.\scripts\stop-local.ps1
```

如果启动时带了 Flink：

```powershell
.\scripts\stop-local.ps1 -WithFlink
```

## 简单验证

检查 Go 采集网关：

```powershell
Invoke-RestMethod -Method Get -Uri http://localhost:18080/health | ConvertTo-Json
Invoke-RestMethod -Method Get -Uri http://localhost:18080/stats | ConvertTo-Json
```

上报一条对话埋点：

```powershell
Invoke-RestMethod -Method Post -Uri http://localhost:18080/report -ContentType 'application/json' -Body '{"source":"agent-service","userId":"u1","eventType":"conversation","tokensUsed":150,"model":"deepseek-v4-flash","responseTime":860,"timestamp":1710000000000}'
```

构建后端父工程：

```powershell
mvn clean package -DskipTests
```

## 当前进度

- Spring Cloud 父工程和核心服务模块已搭好。
- `gateway` 已实现基于 JWT 的全局鉴权和服务路由。
- `user-service` 已接入 PostgreSQL，支持注册、登录、用户信息和用量更新。
- `agent-service` 已接入 LangChain4j + DeepSeek，支持多轮会话保存和埋点上报。
- `data-collect-gateway` 已实现容器化、健康检查、运行统计、内存队列和批量写 Kafka。
- `realtime-compute-engine` 已实现 Kafka 到 Redis 的基础实时计算链路。
- `data-query-service` 已按 Redis 指标 key 规范提供查询接口。
- 前端页面还未纳入当前仓库，后续可以基于现有接口补用户端聊天页和管理端数据大屏。

## 可以继续完善的方向

- `agent-service` 对话完成后联动 `user-service` 扣减 Token 配额。
- 增加 SSE / WebSocket 流式输出。
- 补齐端到端集成测试：登录、对话、埋点、Kafka、Flink、Redis、查询接口。
- 增加管理端大屏页面，接入 `/api/data/**` 指标接口。
- Flink 增加异常对话检测，例如短时间高频请求告警。

## 简历描述参考

> 智能对话分析与实时数据洞察平台：基于 Spring Cloud、Go、Kafka、Flink 和 Redis 构建的 LLM 对话微服务项目。负责设计并实现网关鉴权、用户服务、Agent 对话服务、Go 埋点采集网关和实时指标计算链路；通过 Kafka 解耦业务请求与数据处理，通过 Flink 窗口聚合生成对话量、Token 消耗、活跃用户等实时指标，并由 data-query-service 提供给数据大屏查询。
