# Security Policy

## Supported Versions

当前项目处于早期开发阶段，默认只维护主分支的最新代码。

## Reporting a Vulnerability

如果你发现安全漏洞，请不要在公开 issue 中披露利用细节。建议通过 GitHub Security Advisory 或仓库维护者公开的私有联系方式报告，并包含：

- 受影响的服务或模块；
- 复现步骤；
- 影响范围；
- 可选的修复建议。

维护者确认后再公开讨论修复细节。

## Secret Management

- `.env`、生产配置、JWT 密钥、数据库密码、LLM API Key、云厂商 AK/SK 不应提交到 Git。
- 仓库只提交 `.env.example` 这类占位模板。
- GitHub Actions、云部署和生产环境应使用 Secret 管理功能注入敏感配置。
- 如果密钥已经提交过，即使后续删除，也应立即轮换该密钥，并在必要时清理 Git 历史。
