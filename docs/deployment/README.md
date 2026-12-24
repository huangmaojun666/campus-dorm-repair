# 部署图与联调检查

![本机浏览器通过 Nginx 访问 Spring Boot，后端连接 PostgreSQL 并挂载照片卷](figures/deployment.png)

[打印版 PDF](figures/deployment.pdf) · [可编辑 draw.io 源文件](figures/deployment.drawio) · [绘图记录](reports/DRAWIO_REPORT.md)

## 请求如何到达服务器

按 [ADR-006](../adr/ADR-006-deployment.md) 使用单机演示环境。三个角色共用浏览器客户端，演示时可用独立浏览器配置隔离会话。宿管代录外部维修进度，总包无需接入系统。

| 起点 → 终点 | 默认地址与用途 |
| --- | --- |
| 本机浏览器 → frontend | HTTP 127.0.0.1:5173 映射到容器 80。Nginx 提供 Vue 静态文件和前端路由回退 |
| frontend → backend | [Nginx](../../frontend/nginx.conf) 将 `/api/` 及 `/actuator/health` 转发到 `http://backend:8080`，浏览器保持同源 |
| backend → db | Compose 默认网络内按服务名访问 db:5432。Flyway 在后端启动时迁移，数据库文件保存在 postgres_data |
| backend → uploads | 应用读写 /app/uploads。照片经授权接口返回，Nginx 不直接公开卷 |
| backend → 外部邮件服务 | 计划由异步任务使用 SMTP，默认端口 587。独立验证服务确认和重试，健康检查不覆盖投递 |

[Compose](../../compose.yaml) 的 5173、8080、5432 均仅发布到本机回环地址。后两者供本机调试，容器互访使用内部端口。其他设备无法直接使用这些地址。跨主机开放前需另行设计 HTTPS 入口、会话 Cookie 和网络访问范围。

## 启动与排障

在仓库根目录按以下顺序检查。数据库健康后启动后端，后端健康后启动前端。

```powershell
if (-not (Test-Path .env)) { Copy-Item .env.example .env }
docker compose up --build --wait
docker compose ps
curl.exe -f http://127.0.0.1:5173/
curl.exe -f http://127.0.0.1:5173/actuator/health
curl.exe -f http://127.0.0.1:8080/actuator/health
```

首页应返回 HTML，两次健康检查均应返回 HTTP 200 且 status 为 UP。若仅代理失败，检查 frontend 日志和代理地址。若直连也失败，用 `docker compose logs backend db` 核对数据库就绪、连接和迁移。自定义端口时替换命令中的宿主机端口。

用 `docker compose down` 停止服务并保留卷。备份需配对保存数据库与照片卷，恢复到隔离环境后按单号核对照片引用及访问权限。
