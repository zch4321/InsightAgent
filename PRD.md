# 产品需求文档（PRD）

## 项目名称：智能对话分析与实时数据洞察平台

**版本**：1.0  
**作者**：zch 
**日期**：2026-05-23

---

## 1. 文档概述

### 1.1 项目背景
随着大语言模型（LLM）在企业中的广泛应用，对智能对话服务的用户行为分析、服务性能监控和成本管理的需求日益迫切。本项目构建一个集 **LLM Agent 服务** 与 **实时数据洞察中台** 于一体的平台，既对外提供智能对话能力，又对内实现对话量、Token 消耗、用户活跃度等核心指标的实时计算与可视化。

### 1.2 项目目标
- 实现基于微服务架构的 LLM Agent 对话系统，支持用户认证、多轮对话与对话历史管理。
- 构建统一的数据采集网关，以高并发、低资源占用的方式收集业务埋点事件。
- 搭建实时流计算引擎，对原始埋点事件进行清洗、聚合与指标计算。
- 提供实时数据大屏，动态展示关键业务指标。
- 展示异构语言协作、微服务治理、大数据实时处理等工程化能力。

### 1.3 目标用户
- **C 端用户**：通过对话界面与 LLM Agent 交互。
- **平台管理员/运营人员**：通过管理端大屏监控服务运行状态与用户使用趋势。

### 1.4 技术栈概览
| 层次 | 技术 |
|------|------|
| 微服务框架 | Spring Cloud Gateway 4.3.x + Spring Cloud Alibaba 2025.1.x (Nacos, Sentinel, Feign) |
| 业务服务 | Spring Boot 3.5.x + Java 21 |
| 数据采集 | Go (Gin) |
| 消息队列 | Apache Kafka 4.2.0（KRaft，本地 Docker） |
| 实时计算 | Apache Flink (Java) |
| 缓存与查询 | Redis 7（Flink 指标写入与 data-query-service 查询共用同一实例，按 key 前缀隔离） |
| 前端（用户端） | Vue 3 + Vite + WebSocket |
| 前端（管理端） | Vue 3 + Vite + ECharts |
| 部署 | 本地开发使用 Docker Compose；生产环境优先 Kubernetes / Docker Swarm / 云托管中间件 |

---

## 2. 系统总体架构  

### 2.1 架构图（文字描述）
```
 ┌──────────────┐          ┌──────────────┐
 │ 用户端 Vue   │          │ 管理端 Vue   │
 │ Chat 界面    │          │ 数据大屏     │
 └──────┬───────┘          └──────┬───────┘
        │ WebSocket/HTTP          │ HTTP
        ▼                         ▼
 ┌─────────────────────────────────────────────┐
 │          Spring Cloud Gateway               │
 │   - 统一鉴权（JWT）                          │
 │   - 路由转发                                 │
 │   - Sentinel 限流（可选）                    │
 └──────┬────────────┬─────────────────────────┘
        │            │
        ▼            ▼
 ┌──────────────┐ ┌──────────────┐    ┌──────────────┐
 │ user-service │ │ agent-service│    │ data-query   │
 │              │ │              │    │ service      │
 │ - 注册/登录  │ │ - 对话接口   │    │ - 查询指标   │
 │ - JWT 签发   │ │ - LLM 调用   │    │ - 聚合多指标 │
 │ - 用户管理   │ │ - 会话记录   │    └──────┬───────┘
 └──────┬───────┘ └──────┬───────┘           │
        │                │                    │
        │                │ 异步埋点 HTTP        │
        │                │                    │
        │                ▼                    │
        │       ┌────────────────┐            │
        │       │  Go 数据采集   │            │
        │       │  网关 (Gin)    │            │
        │       └───────┬────────┘            │
        │               │ 批量写入            │
        │               ▼                     │
        │       ┌────────────────┐            │
        │       │    Kafka       │            │
        │       └───────┬────────┘            │
        │               │                     │
        │               ▼                     │
        │       ┌────────────────┐            │
        │       │    Flink       │            │
        │       │ 实时流计算     │            │
        │       └───────┬────────┘            │
        │               │ 写入结果            │
        │               ▼                     │
        │       ┌────────────────┐ ◄──────────┘
        │       │    Redis       │
        │       └────────────────┘
        │
        ◄─────── 所有服务注册到 Nacos ────────►
```

### 2.2 数据流说明
1. **业务请求流**：用户端 → Gateway → agent-service（或 user-service） → 返回响应。
2. **埋点数据流**：agent-service/user-service → Go 采集网关 → Kafka → Flink → Redis → data-query-service → 管理端大屏。
3. **Redis 共享策略**：MVP 阶段 Flink 写入指标与 `data-query-service` 查询使用同一个 Redis 实例；如后续 Gateway 需要 Token 黑名单、用户会话缓存等能力，可使用独立 key 前缀或 Redis DB，生产环境再按容量和 SLA 拆分实例。

---

## 3. 微服务模块详细功能需求

### 3.1 服务注册与配置中心（Nacos）
- **功能**：所有 Spring Boot 微服务实例启动时自动注册，通过服务名实现相互调用。
- **版本**：Nacos 2.x 单机模式（Docker 部署）。
- **配置管理**：各服务的 `application.yml` 核心配置可托管至 Nacos Config（可选，初期可本地配置）。

### 3.2 API 网关（Gateway）
- **功能**：
    - 统一入口（端口 8080），接收所有客户端请求。
    - JWT 鉴权：拦截除登录/注册外的所有请求，验证 JWT Token，解析用户信息后向服务下游传递（通过 Header 如 `X-User-Id`）。
    - 路由规则：
        - `/api/user/**` → `user-service`
        - `/api/agent/**` → `agent-service`
        - `/api/data/**` → `data-query-service`
    - 可选集成 Sentinel 实现限流（针对大屏高频查询或 Agent 接口）。
- **依赖**：`spring-cloud-starter-gateway` + `spring-cloud-starter-alibaba-nacos-discovery` + `spring-boot-starter-data-redis`（如需存 Token 黑名单）。

---

### 3.3 用户服务（user-service）
**职责**：用户身份管理、认证与配额控制。

#### 3.3.1 核心接口
| 方法 | 路径 | 说明 |
|------|------|------|
| POST | `/api/user/register` | 注册（用户名、密码） |
| POST | `/api/user/login` | 登录，返回 JWT access_token 和 refresh_token |
| GET | `/api/user/profile` | 获取当前用户信息（需携带 Token） |
| PUT | `/api/user/usage` | 更新用户已使用配额（agent-service 调用） |

#### 3.3.2 功能描述
- **注册与登录**：密码 BCrypt 加密存储，JWT 生成使用 HMAC-SHA256，access_token 有效期 2 小时。
- **用户信息**：包括用户名、用户 ID、配额上限（如月 Token 使用量上限）、已使用量。
- **内部调用接口**：`PUT /api/user/usage` 用于 agent-service 在每次对话完成后异步更新用户消耗的 Token 数（需 Feign 调用，携带内部认证 Header）。

#### 3.3.3 埋点需求
- 每次用户注册、登录事件，异步发送埋点到 Go 网关：
    - `eventType`: `"user_register"` / `"user_login"`
    - `userId`, `timestamp`

---

### 3.4 Agent 服务（agent-service）
**职责**：处理用户对话，调用 LLM 接口，管理会话历史，驱动埋点数据上报。

#### 3.4.1 核心接口
| 方法 | 路径 | 说明 |
|------|------|------|
| POST | `/api/agent/chat` | 发送对话消息，返回 LLM 回复 |
| GET | `/api/agent/history` | 获取当前用户的对话历史（分页） |
| GET | `/api/agent/conversation/{conversationId}` | 获取特定会话的完整消息 |

#### 3.4.2 功能描述
- **对话处理**：
    - 接收用户消息（`message` 字段），校验 Token 有效性（可从 Gateway 透传的用户 ID 获取用户信息）。
    - 使用Langchain4j调用llm（演示项目，可以只实现调用deepseek-v4-flash），进行对话，包含rag，工具调用
    - 返回模型响应，并持久化消息（PostgreSQL）。
    - **埋点上报**：每次对话完成后（无论成功或失败），异步发送埋点到 Go 网关：
        - `eventType`: `"conversation"`
        - `userId`, `tokensUsed`（总消耗 Token 数，含输入+输出）, `model`, `responseTime`（ms）, `timestamp`
- **历史管理**：
    - 按用户 ID 查询历史对话记录，支持分页。
    - 每条消息包含：角色（user/assistant）、内容、时间戳。
- **内部调用**：
    - 对话结束后通过 Feign 调用 `user-service` 的 `PUT /api/user/usage` 更新用户 Token 用量。
    - 若用户配额已超限，应返回错误信息，阻止对话继续。

#### 3.4.3 埋点可靠性
- 异步发送埋点使用非阻塞 HTTP 调用，设置超时（如 1 秒）。
- 若发送失败，需记录日志并**可考虑本地文件缓存 + 重试**（MVP 阶段可简化，仅记日志）。

---

### 3.5 数据查询服务（data-query-service）
**职责**：为管理端大屏提供聚合后的实时指标 API。

#### 3.5.1 核心接口
| 方法 | 路径 | 说明 |
|------|------|------|
| GET | `/api/data/realtime/pv` | 当前分钟全局对话量（PV） |
| GET | `/api/data/realtime/uv` | 最近 5 分钟独立用户数（UV） |
| GET | `/api/data/realtime/tokens` | 当前分钟 Token 消耗总量 |
| GET | `/api/data/realtime/active-users` | 最近 5 分钟活跃用户列表 |
| GET | `/api/data/trends?type=conversation&range=30m`| 近 30 分钟对话趋势（时序数据） |

#### 3.5.2 功能描述
- 从 Redis 读取各指标数据，聚合封装成标准 JSON 响应。
- Redis 键规范（由 Flink 写入）：
    - `realtime:pv:{windowEnd}` → 对应窗口 PV 数
    - `realtime:uv:{windowEnd}` → 对应窗口 UV 数（HyperLogLog 或 Set 大小）
    - `realtime:tokens:{windowEnd}` → Token 消耗量
    - `realtime:active-users:{windowEnd}` → 活跃用户 Set
- 查询时动态匹配最近的时间窗口，若对应 Key 不存在则返回 0 或空集合。
- 趋势接口需从多个连续窗口键中获取数据，拼成时序数组返回。

---

## 4. 数据采集与计算层需求

### 4.1 Go 数据采集网关
**职责**：高性能接收埋点请求，批量压缩写入 Kafka。

#### 4.1.1 接口
- `POST /report`：接收埋点 JSON，支持批量提交（`Content-Type: application/json`），Body 示例：
  ```json
  [
    {
      "source": "agent-service",
      "userId": "u123",
      "eventType": "conversation",
      "tokensUsed": 150,
      "timestamp": 1716900000000
    },
    ...
  ]
  ```
  也可接收单条（自动包装为数组处理）。

#### 4.1.2 功能要求
- 高并发处理：使用 Goroutine 池 + Channel 缓冲，避免阻塞客户端。
- 批量聚合：每积累 1000 条消息或每 200ms，执行一次 Kafka 批量发送。
- 压缩：消息体使用 Snappy 或 Gzip 压缩后发送（可选，提升吞吐）。
- 错误处理：写入 Kafka 失败时记录日志，不返回错误给调用方（避免影响业务）。
- 消费端验证：可通过 Kafka 控制台消费者验证消息已成功进入 `data-collect-events` Topic。
- 当前状态：Go 数据采集网关已提供 Docker 容器化版本，`docker-compose-go.yml` 可启动 Kafka、Redis 与 Go 网关。为避免和 Spring Cloud Gateway 的 `8080` 冲突，Go 网关容器内端口仍为 `8080`，宿主机默认映射为 `18080`，业务服务上报地址为 `http://localhost:18080/report`。

### 4.2 Kafka 消息队列
- **Topic 设计**：
    - `data-collect-events`：单一主题，当前由 `docker-compose-go.yml` 自动创建，存储所有埋点原始事件。
    - 原 PRD 中的 `raw-events` 可作为后续统一命名目标；当前实现以 `data-collect-events` 为准，避免 Go 网关与 Flink 配置不一致。
    - 消息键：使用 `userId` 作为 Key，保证同一用户事件顺序性（分区内有序）。
- **消息格式**：JSON 字符串，包含通用字段 `source`, `userId`, `eventType`, `timestamp` 以及事件特有字段。
- **保留策略**：7 天（或根据存储调整）。

### 4.3 Flink 实时流计算引擎（live-insight-processor）
**职责**：消费 Kafka 原始事件，执行实时聚合与异常检测，将结果写入 Redis。

#### 4.3.1 数据源
- Kafka Source 连接器，消费 Topic `data-collect-events`。
- 使用事件时间语义，时间戳提取自 `timestamp` 字段。

#### 4.3.2 指标计算任务
**任务 1：每分钟对话量（PV）**
- 过滤 `eventType = "conversation"`
- 按固定键 `"global"` 分组，应用 1 分钟滚动窗口（TumblingEventTimeWindows）
- 窗口内执行 `sum` 或 `reduce` 聚合 count
- 输出 Key：`realtime:pv:{windowEnd}`，Value：count

**任务 2：每 5 分钟独立用户数（UV）**
- 同样过滤 `eventType = "conversation"`
- 使用 `userId` 作为分组 key，在 5 分钟窗口内通过 `process` 函数 + `ValueState` 去重计数
- 或使用 Flink 内置 HyperLogLog 算法近似计算 UV
- 输出 Key：`realtime:uv:{windowEnd}`，Value：去重用户数

**任务 3：每分钟 Token 消耗量**
- 过滤 `eventType = "conversation"`
- 提取 `tokensUsed` 字段，按窗口求和
- 输出 Key：`realtime:tokens:{windowEnd}`，Value：token 总和

**任务 4：异常对话告警（可选，进阶）**
- 使用 CEP 检测：同一用户在 10 秒内对话超过 10 次（恶意刷接口）
- 命中后发送告警事件到 Kafka `alert-events` 主题（或直接写 Redis 告警列表）

#### 4.3.3 水印与乱序处理
- 使用 `BoundedOutOfOrdernessWatermark`，乱序容忍 5 秒。
- 侧输出延迟数据（Late Data）到旁路输出，避免丢失严重延迟事件。

#### 4.3.4 状态管理
- 开启 Checkpoint，周期 10 秒，状态后端使用文件系统（开发环境）或 RocksDB（生产环境）。
- 保证故障恢复后，窗口聚合状态精确一次性（Exactly-Once）。

#### 4.3.5 Redis 输出
- 使用 Flink Redis Connector（Bahir 或官方 Sink），以 String 或 Hash 类型写入。
- 对 PV、Token 等单值指标用 String（SET 命令），UV 用 Set 或 HyperLogLog。
- 设置 TTL：窗口数据保留 2 倍窗口长度（如 1 分钟窗口保留 3 分钟），过期自动清理。

### 4.4 Flink 作业构建与提交
**当前状态**：Flink 处理代码已完成基础版本，下一步需要补齐可复现的打包和提交流程。

#### 4.4.1 本地打包
- 若 Flink 作业是独立 Maven 工程，使用 `mvn clean package -DskipTests` 生成可提交的 fat jar。
- 建议使用 Maven Shade Plugin 打包第三方依赖，但将 Flink 运行时依赖标记为 `provided`，避免和 Flink 集群自带依赖冲突。
- 构建产物建议命名为 `live-insight-processor-1.0-SNAPSHOT.jar`。

#### 4.4.2 本地提交
- 若在宿主机运行 Flink standalone 集群，提交示例：
    ```powershell
    flink run -d -c your.main.Class target/live-insight-processor-1.0-SNAPSHOT.jar `
        --kafka.bootstrap.servers localhost:9092 `
        --kafka.topic data-collect-events `
        --redis.host localhost `
        --redis.port 6379
    ```
- 若 Flink 也运行在 Docker 网络内，Kafka 地址使用 `kafka:29092`，Redis 地址使用 `redis:6379`。
- 提交成功后，可通过 Flink Web UI 查看 Job 状态、吞吐、Checkpoint 与失败重启信息。

#### 4.4.3 后续待补充
- 增加 Flink JobManager / TaskManager 的 Docker Compose 服务定义。
- 明确 Flink 作业 main class、启动参数、并行度、Checkpoint 目录。
- 增加一条端到端验证命令：向 Go 网关 `/report` 写入测试事件，确认 Kafka 有消息、Flink 作业消费、Redis 出现 `realtime:*` 指标键。

---

## 5. 前端需求

### 5.1 用户端对话界面（Vue 3）
- **功能**：
    - 登录/注册页面。
    - 聊天界面：消息气泡（支持 Markdown 渲染）、输入框、发送按钮。
    - 历史对话列表（按会话分组）。
    - 实时响应：初期使用 HTTP 短轮询或 WebSocket 流式输出（可后续优化）。
- **技术要点**：
    - JWT 存储于 localStorage，请求拦截器自动携带。
    - WebSocket 连接地址：`ws://localhost:8080/api/agent/chat-stream`（需 Gateway 支持 WebSocket 代理）。

### 5.2 管理端数据大屏（Vue 3）
- **功能**：
    - 实时指标卡片：当前分钟对话量、5 分钟 UV、每分钟 Token 消耗。
    - 趋势图：近 30 分钟对话量/Token 消耗折线图（ECharts）。
    - 活跃用户列表：展示最近 5 分钟活跃的用户 ID。
    - 自动刷新：前端每 3 秒轮询 `data-query-service` 接口。
- **技术要点**：
    - 封装可复用图表组件。
    - 数据加载状态处理（loading、empty、error）。

---

## 6. 非功能性需求

### 6.1 性能指标
- Go 采集网关：单机支持 10000+ QPS 写入，延迟 P99 < 50ms。
- Flink 处理延迟：端到端（埋点上报至大屏可见）< 5 秒。
- 对话接口响应时间：无 LLM 调用部分 < 100ms，整体取决于模型速度。

### 6.2 可用性与扩展性
- 服务无状态，支持多实例横向扩展（通过 Nacos 负载均衡）。
- Kafka 分区可动态增加，适配流量增长。
- Flink 作业可调整并行度。

### 6.3 安全性
- 所有后端服务间通信需通过 Gateway 统一鉴权，内部调用使用 Feign 并传递内部 Token 或依赖信任网络。
- 密码加密存储，JWT Secret 外部化配置。
- 敏感日志脱敏（如不记录用户密码）。

---

## 7. 实施路线图

### 阶段一：核心骨架（已完成 / 部分完成）
- Go 数据采集网关已完成 Docker 容器化版本，可通过 `docker-compose-go.yml` 启动 Kafka、Redis 与采集网关。
- Flink 处理代码已完成基础版本，待补充标准打包、提交到 Flink 集群、端到端验证文档。
- Spring Cloud 父工程已初始化，包含 `common`、`gateway`、`user-service`、`agent-service`、`data-query-service` 模块骨架。
- `data-query-service` 已按 Redis 指标 key 规范提供查询接口骨架。

### 阶段二：微服务化（当前聚焦）
1. 搭建 Nacos 注册中心（本地 Docker 单机模式）。
2. 完善 `user-service`：将当前内存用户替换为 PostgreSQL 持久化，补充统一异常处理。
3. 完善 `agent-service`：接入 LangChain4j + DeepSeek，增加会话持久化、Feign 调用用户配额、真实埋点上报。
4. 完善 `gateway`：统一 JWT 鉴权、路由、后续可接 Sentinel 限流。
5. 验证全链路：登录 → 对话 → Go 网关埋点 → Kafka → Flink → Redis → data-query-service → 管理端大屏。

### 阶段三：增强（可选项）
- 流式对话（SSE / WebSocket）
- 异常告警（Flink CEP）
- 前端 UI 美化
- Docker Compose 一键部署全栈

---

## 8. 附录

### 8.1 环境依赖与启动清单
- Docker 容器：`nacos/nacos-server:v2.2.3`，`redis:7-alpine`，`apache/kafka:4.2.0`（KRaft），`postgres:16-alpine`
- Go 网关：Docker 容器运行，宿主机默认 `18080`，容器内 `8080`
- Flink 作业：本地或 Flink standalone 集群提交 fat jar，后续补充 Docker Compose 版本
- Spring Boot 服务：user-service (8081), agent-service (8082), data-query-service (8083)
- Spring Cloud Gateway：统一业务入口 (8080)
- 前端：用户端 (5173)，管理端 (5174)

### 8.2 关键配置示例（环境变量/参数）
- Kafka Bootstrap Servers: `localhost:9092`
- Kafka Docker Network Bootstrap Servers: `kafka:29092`
- Kafka Topic: `data-collect-events`
- Redis Host: `localhost:6379`
- Nacos Server: `localhost:8848`
- Go 数据采集网关上报地址: `http://localhost:18080/report`
- LLM API Key（需配置到 agent-service 的配置文件中）
- JWT Secret（统一的加密密钥，所有服务共享）

### 8.3 Docker Compose 使用边界
- 本项目使用 Docker Compose 主要服务于本地开发、简历演示、单机集成测试，适合快速拉起 Nacos、Kafka、Redis、PostgreSQL、Go 网关等依赖。
- 真实生产项目可以使用 Docker Compose 做单机小规模部署，但它不是多机编排系统，不能像 Kubernetes 那样把服务自动调度到多台服务器、做自愈、滚动升级和弹性伸缩。
- 如果需要多台服务器部署，优先选择 Kubernetes、Docker Swarm、Nomad，或使用云厂商托管 Kafka、Redis、PostgreSQL、Flink。
- 对本项目而言，开发期可以先用 Compose；简历展示时需要讲清楚：Compose 负责本地可复现环境，生产级高可用会迁移到 Kubernetes 或云托管中间件。

---

**文档版本记录**  
| 版本 | 日期 | 修订内容 | 作者 |
|------|------|----------|------|
| 1.0 | 2025-05-23 | 初始版本 | zch |
| 1.1 | 2026-05-23 | 同步当前微服务骨架、Go 网关容器化、Flink 构建提交计划与 Docker Compose 使用边界 | zch |
