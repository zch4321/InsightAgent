# Open Source Release Checklist

这份清单用于把本项目发布到 GitHub，并尽量避免把本地配置、密钥、日志或构建产物公开。

## 1. 明确开源范围

当前仓库是 Spring Cloud 微服务父工程，包含：

- `gateway`
- `user-service`
- `agent-service`
- `data-query-service`
- `common`
- `data-collect-gateway`
- `realtime-compute-engine`
- 本地编排脚本和 Docker Compose

完整链路还依赖基础设施容器：

- Kafka、Redis、Nacos、PostgreSQL 等基础设施。

本仓库已经采用 Monorepo 方式整合完整链路。不要把本机绝对路径写进公开文档；`.env.example` 中保留仓库内相对路径即可。

## 2. 选择许可证

GitHub 上“公开仓库”不等于法律意义上的“开源”。发布前请增加 `LICENSE` 文件。

常见选择：

- MIT：宽松、简单，适合示例项目和多数应用项目。
- Apache-2.0：宽松，并包含专利授权条款。
- GPL-3.0：强 copyleft，要求衍生作品按相同许可证开源。

如果没有特殊要求，应用型示例项目通常可选 MIT 或 Apache-2.0。许可证涉及法律授权，最终应由项目所有者决定。

## 3. 开源前本地检查

```powershell
git status --short
git ls-files | Where-Object { $_ -match '(^|/)(target|logs)/|\.log$|\.jar$|\.class$|\.dumpstream$|\.iml$|^\.idea/' }
git grep -n -i -E 'api[_-]?key|secret|password|token|authorization|bearer|access[_-]?key|private[_-]?key|aliyun|aws|redis://|jdbc:' -- ':!target/**' ':!**/*.md' ':!*.example' ':!*.sample'
mvn test
```

重点确认：

- `git status` 中没有 `.env`、日志、构建产物、IDE 私有配置；
- `JWT_SECRET`、`INTERNAL_TOKEN`、数据库密码等只有占位默认值；
- 没有真实 LLM API Key、云厂商 AK/SK、用户数据或生产日志；
- 测试通过。

## 4. 创建 GitHub 仓库并推送

在 GitHub 创建空仓库后执行：

```powershell
git branch -M main
git remote add origin https://github.com/<owner>/<repo>.git
git add .
git commit -m "Prepare project for open source release"
git push -u origin main
```

如果仓库已经存在远端：

```powershell
git remote -v
git push
```

## 5. 发布后建议

- 在 GitHub 仓库设置中启用 Secret scanning、Dependabot alerts、Dependabot security updates。
- 给仓库添加 Topics，例如 `spring-cloud`、`gateway`、`nacos`、`kafka`、`redis`、`flink`、`openapi`。
- 在 README 顶部补充架构图和快速体验截图。
- 如果后续发布 Docker 镜像，使用 GitHub Container Registry，并在镜像 tag 中避免只使用 `latest`。
