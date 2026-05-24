# 智能对话分析与实时数据洞察平台 - 微服务父工程

当前目录是 Spring Cloud 微服务集群父工程，已经拆分为以下模块：

- `common`：公共响应、Header 常量、埋点事件模型。
- `gateway`：统一入口，负责 JWT 校验和服务路由。
- `user-service`：用户注册、登录、Profile、用量更新的 MVP 实现。
- `agent-service`：对话接口、历史接口的 MVP mock 实现。
- `data-query-service`：实时指标查询接口，从 Redis 读取 Flink 约定写入的键。

## 本地基础设施

```powershell
docker compose up -d nacos postgres
docker compose -f docker-compose-go.yml up -d kafka kafka-init redis gateway
```

端口约定：Spring Cloud Gateway 使用 `8080`，Go 数据采集网关宿主机端口使用 `18080`，Redis 由 `docker-compose-go.yml` 提供并监听 `6379`。

如果 Go 采集网关源码在另一个项目，不需要逐个修改 Spring 服务配置。复制 `.env.example` 为 `.env`，只设置一次 `GO_GATEWAY_PROJECT`：

```powershell
Copy-Item .env.example .env
# 编辑 .env，将 GO_GATEWAY_PROJECT 改成 Go 采集网关项目路径，例如 F:/workspace/data-collect-gateway
.\scripts\start-local.ps1
```

`scripts/start-local.ps1` 会读取 `.env`，启动 Nacos、PostgreSQL、Kafka、Redis，并在设置了 `GO_GATEWAY_PROJECT` 时用本项目的 `docker-compose-go.yml` 构建/启动另一个项目里的 Go 采集网关。四个 Spring 服务也会在独立 PowerShell 窗口中启动，并共享同一组环境变量。

## 当前埋点上报

Spring 服务通过环境变量 `TRACKING_REPORT_URL` 指定 Go 采集网关上报地址，默认是 `http://localhost:18080/report`。

已上报事件：

| 服务 | 触发时机 | eventType | 主要字段 |
|------|----------|-----------|----------|
| `user-service` | 注册成功后 | `user_register` | `source`, `userId`, `eventType`, `timestamp` |
| `user-service` | 登录成功后 | `user_login` | `source`, `userId`, `eventType`, `timestamp` |
| `agent-service` | 每次对话结束，成功或异常都会尝试上报 | `conversation` | `source`, `userId`, `eventType`, `tokensUsed`, `model`, `responseTime`, `timestamp` |

上报方式：Java 业务服务使用 JDK `HttpClient#sendAsync` 非阻塞发送 JSON 数组到 `/report`；发送失败只记录 warn 日志，不阻塞注册、登录或对话主流程。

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
