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

## 建议启动顺序

```powershell
mvn -pl user-service spring-boot:run
mvn -pl agent-service spring-boot:run
mvn -pl data-query-service spring-boot:run
mvn -pl gateway spring-boot:run
```

## 下一步实现重点

1. 将 `user-service` 的内存用户替换为 PostgreSQL + JPA/MyBatis 持久化。
2. 为 `user-service` 增加全局异常处理，统一返回业务错误码。
3. 将 `agent-service` 的 mock 回复替换为 LangChain4j + DeepSeek 调用。
4. 增加 Go 采集网关地址配置，并把对话埋点真实发送到 `/report`。
5. 接入 Feign，让 `agent-service` 对话完成后调用 `user-service` 更新 Token 用量。