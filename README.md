# 智能对话分析与实时数据洞察平台 - 微服务父工程

当前目录是 Spring Cloud 微服务集群父工程，已经拆分为以下模块：

- `common`：公共响应、Header 常量、埋点事件模型。
- `gateway`：统一入口，负责 JWT 校验和服务路由。
- `user-service`：用户注册、登录、Profile、用量更新的 MVP 实现。
- `agent-service`：对话接口、历史接口的 MVP mock 实现。
- `data-query-service`：实时指标查询接口，从 Redis 读取 Flink 约定写入的键。
- `data-collect-gateway`：Go 数据采集网关，接收埋点并写入 Kafka。
- `realtime-compute-engine`：Flink 实时计算作业，从 Kafka 消费事件并写入 Redis 指标。

## 开源发布说明

本仓库已经按简历项目演示方式整合 Spring Cloud 微服务、Go 数据采集网关和 Flink 实时计算作业，可以通过脚本启动完整链路。详细发布检查清单见 `docs/OPEN_SOURCE_RELEASE.md`。

发布到 GitHub 前请先选择并添加 `LICENSE` 文件。公开仓库不等于法律意义上的开源，许可证需要由项目所有者最终决定。

贡献说明见 `CONTRIBUTING.md`，安全报告和密钥管理说明见 `SECURITY.md`。

## 本地启动与 Compose 组织

本项目保留多个 Compose 文件，但只通过脚本统一启动：

| 文件 | 职责 | 是否必须 |
|------|------|----------|
| `docker-compose.yml` | Spring Cloud 基础设施：Nacos、PostgreSQL | 是 |
| `docker-compose-go.yml` | 数据采集链路基础设施：Kafka、Redis、可选 Go 采集网关 | 是 |
| `docker-compose-flink.yml` | Flink 集群/作业，通常在 Flink 项目里 | 可选 |

不要把所有服务硬塞进一个 Compose 文件；按职责拆分，使用同一个 `COMPOSE_PROJECT_NAME` 和 `scripts/start-local.ps1` 统一编排即可。这样既能单独重启 Kafka/Flink，也能避免端口、网络、环境变量散落到多个地方。

```powershell
Copy-Item .env.example .env
.\scripts\start-local.ps1
```

端口约定：Spring Cloud Gateway 使用 `8080`，Go 数据采集网关宿主机端口使用 `18080`，Redis 由 `docker-compose-go.yml` 提供并监听 `6379`。

## OpenAPI 文档

业务服务会各自生成 OpenAPI JSON，外部统一通过 Spring Cloud Gateway 的 `8080` 端口访问：

| 服务 | OpenAPI JSON |
|------|--------------|
| `user-service` | `http://localhost:8080/v3/api-docs/user-service` |
| `agent-service` | `http://localhost:8080/v3/api-docs/agent-service` |
| `data-query-service` | `http://localhost:8080/v3/api-docs/data-query-service` |

聚合 Swagger UI：`http://localhost:8080/swagger-ui.html`。

如果需要导出文件，可以在服务启动后执行：

```powershell
New-Item -ItemType Directory -Force .\openapi | Out-Null
Invoke-WebRequest http://localhost:8080/v3/api-docs/user-service -OutFile .\openapi\user-service.openapi.json
Invoke-WebRequest http://localhost:8080/v3/api-docs/agent-service -OutFile .\openapi\agent-service.openapi.json
Invoke-WebRequest http://localhost:8080/v3/api-docs/data-query-service -OutFile .\openapi\data-query-service.openapi.json
```

Go 采集网关默认使用仓库内 `data-collect-gateway`：

```dotenv
GO_GATEWAY_PROJECT=./data-collect-gateway
```

Flink 默认使用仓库内 `realtime-compute-engine/docker-compose-flink.yml`：

```dotenv
FLINK_COMPOSE_FILE=./realtime-compute-engine/docker-compose-flink.yml
```

启动全链路：

```powershell
.\scripts\start-local.ps1 -WithFlink
```

默认情况下，脚本用 `mvn spring-boot:run` 在独立 PowerShell 窗口启动 Spring 微服务，适合本地开发和调试。如果需要完整 Docker 演示部署，可以改用容器启动 Spring 微服务：

```powershell
.\scripts\start-local.ps1 -DockerSpring
```

完整链路且 Spring 微服务也容器化：

```powershell
.\scripts\start-local.ps1 -WithFlink -DockerSpring
```

脚本在 `-WithFlink` 模式下会先执行 `realtime-compute-engine` 的 Maven package，生成 Flink job jar，然后再启动 Flink JobManager、TaskManager 和 job submitter。

Spring 微服务镜像由根目录 `Dockerfile` 构建，通过 `docker-compose.yml` 的 `spring-services` profile 启动。容器内服务使用 Docker 网络服务名互联，例如 `postgres:5432`、`redis:6379`、`nacos:8848`、Go 采集网关 `gateway:8080`。

停止 Docker 服务：

```powershell
.\scripts\stop-local.ps1 -WithFlink
```

`scripts/start-local.ps1` 会读取 `.env`，启动 Nacos、PostgreSQL、Kafka、Redis、Go 采集网关，并在传入 `-WithFlink` 时继续启动 Flink Compose。所有 Compose 默认使用 `COMPOSE_PROJECT_NAME=agent-platform`，从而复用同一个 Docker 网络。

## 数据库初始化

PostgreSQL 容器只负责创建数据库实例，库名来自 `.env` / `docker-compose.yml` 中的 `POSTGRES_DB`，默认是 `agent_platform`。业务表由 Spring 服务启动时初始化：

| 服务 | 初始化方式 | 脚本 |
|------|------------|------|
| `user-service` | Spring SQL init，服务启动时执行 `schema.sql` | `user-service/src/main/resources/schema.sql` |
| `agent-service` | Flyway migration，服务启动时执行版本化脚本 | `agent-service/src/main/resources/db/migration/V1__init_agent_tables.sql` |

注意：PostgreSQL 使用 Docker volume `postgres-data` 持久化。`POSTGRES_DB` 只在首次创建 volume 时生效；如果要重建空库，需要执行 `./scripts/stop-local.ps1 -WithVolumes` 或手动删除对应 volume。

## 当前埋点上报

Spring 服务通过环境变量 `TRACKING_REPORT_URL` 指定 Go 采集网关上报地址，默认是 `http://localhost:18080/report`。

已上报事件：

| 服务 | 触发时机 | eventType | 主要字段 |
|------|----------|-----------|----------|
| `user-service` | 注册成功后 | `user_register` | `source`, `userId`, `eventType`, `timestamp` |
| `user-service` | 登录成功后 | `user_login` | `source`, `userId`, `eventType`, `timestamp` |
| `agent-service` | 每次对话结束，成功或异常都会尝试上报 | `conversation` | `source`, `userId`, `eventType`, `tokensUsed`, `model`, `responseTime`, `timestamp` |

上报方式：Java 业务服务使用 JDK `HttpClient#sendAsync` 非阻塞发送单个 JSON 对象到 `/report`；发送失败只记录 warn 日志，不阻塞注册、登录或对话主流程。

## 建议启动顺序

```powershell
mvn -pl user-service spring-boot:run
mvn -pl agent-service spring-boot:run
mvn -pl data-query-service spring-boot:run
mvn -pl gateway spring-boot:run
```

## 下一步实现重点

1. 接入 Feign，让 `agent-service` 对话完成后调用 `user-service` 更新 Token 用量。
2. 补齐 Go 采集网关、Kafka、Flink、Redis 的端到端验证脚本。
3. 将 `agent-service` 的 LLM 调用配置外部化，并完善异常返回。
4. 增加前端用户端和管理端页面。
