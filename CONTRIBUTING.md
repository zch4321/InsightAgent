# Contributing

感谢关注本项目。提交 issue 或 pull request 前，请先阅读下面约定，避免把本地环境配置或敏感信息提交到仓库。

## 本地开发

1. 安装 JDK 21、Maven 3.9+、Docker Desktop。
2. 复制环境变量模板：

   ```powershell
   Copy-Item .env.example .env
   ```

3. 按需修改 `.env`，不要提交 `.env`。
4. 启动基础设施和服务：

   ```powershell
   .\scripts\start-local.ps1
   ```

   如果需要容器化运行 Spring 微服务：

   ```powershell
   .\scripts\start-local.ps1 -DockerSpring
   ```

## 测试

提交前至少执行：

```powershell
mvn test
```

如果改动了 Docker 构建或部署脚本，请额外验证：

```powershell
docker compose --profile spring-services build spring-gateway user-service agent-service data-query-service
```

## Pull Request 要求

- 保持改动聚焦，一次 PR 只解决一个问题或一个小特性。
- 不提交 `target/`、`logs/`、`.env`、IDE 配置或本地导出的 OpenAPI 文件。
- 新增接口时同步更新 OpenAPI 可访问性和 README 中的说明。
- 新增配置项时同步更新 `.env.example`，真实值只能放在本地 `.env` 或部署平台 Secret 中。

## 安全

不要在 issue、PR、commit、截图或日志中包含真实密钥、访问令牌、数据库密码、云厂商 AK/SK 或用户隐私数据。发现安全问题请参考 `SECURITY.md`。
