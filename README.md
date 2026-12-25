# 校园宿舍报修与维修服务管理系统

面向住宿学生、宿舍管理员和维修人员。站内流程从报修、受理、派单和接单，经过维修、完工，进入学生验收。外部维修由宿管登记向总包转交及后续反馈。验收未通过时，原单新增一轮维修。已关闭工单故障复发时，由报修人提交关联新单。

| 角色 | 负责范围 |
| --- | --- |
| 学生 | 提交与补充本人报修，查询进度。主工单报修人负责验收、返修反馈及评价 |
| 宿舍管理员 | 在所管楼栋代录、审核、关联重复报修、派单与改派，跟进积压并维护房间和公共区域 |
| 维修人员 | 查看当前指派给本人的任务，接单并登记进展、受阻情况和完工结果 |

需求与流程见 [SRS v1.0](docs/requirements/srs-v1.0.md)、[领域类图](models/class-diagram.mmd)、[站内维修顺序图](models/repair-sequence.mmd)、[工单状态图](models/work-order-state.mmd)及[状态转换说明](models/work-order-state-notes.md)。

设计与选型见[概要设计规约](docs/design/overview-design.md)、[架构决策记录（ADR）](docs/adr/)和 [OpenAPI 契约](docs/api/openapi.yaml)。

本轮送审材料包括[详细设计规约及评审签字页](docs/design/detailed-design.md)、[部署图](docs/deployment/README.md)、[迭代计划](docs/iterations/milestones.md)和[系统测试计划](docs/testing/test-plan.md)。

## 当前交付

Compose 可以启动前端、后端和数据库，Flyway 在后端启动时应用基础迁移。前端首页显示后端健康状态，工作人员页面目前使用模拟数据。健康检查与 CSRF 令牌接口可直接调用。后端已接入站内派单、外部转交、外部安排、调整上门时段和改派的业务服务，联调方式见[维修模块指南](docs/iterations/member4-backend.md)。登录、建单等占位接口通过前置检查后仍返回 HTTP `501 NOT_IMPLEMENTED`。

## 技术栈

| 部分 | 技术选择 |
| --- | --- |
| 后端 | Java 21、Maven 3.9.x、Spring Boot 4.0.x、Spring MVC、Bean Validation、Actuator |
| 数据与迁移 | PostgreSQL 17、MyBatis-Plus 的 Spring Boot 4 Starter、Flyway |
| 认证 | Spring Security Session、角色授权、CSRF 校验 |
| 前端 | Vue 3、TypeScript、Vite、Element Plus、Vue Router、Pinia、Axios。Node.js 24 LTS，至少 24.12 |
| 环境 | Docker Compose、`.env.example`、持久化数据库与照片目录 |
| 通知 | 第三方邮件服务配置和通知任务模型 |

本次工程基线使用 PostgreSQL。SRS v1.0 的 `CON-02` 仍记录旧的 MySQL 8.4 方案，需求基线更新走 SRS 第 7 节的变更流程。5 MiB 照片、1–5 星、48 小时验收超时和 60 秒邮件接收确认沿用送审值。

## 本地启动

安装并启动 Docker Desktop。在仓库根目录执行以下 PowerShell 命令。若已有 `.env`，从第二行开始执行。

```powershell
Copy-Item .env.example .env
docker compose up --build --wait
curl.exe -f http://localhost:8080/actuator/health
```

- 前端首页位于 [localhost:5173](http://localhost:5173/)。
- 健康检查正常时返回 HTTP `200` 和 `{"status":"UP"}`，并包含数据库连通性检查。邮件作为异步通知的外部依赖，其可用性通过通知任务记录。
- 端口冲突时可在 `.env` 调整 `FRONTEND_PORT`、`BACKEND_PORT` 或 `POSTGRES_PORT`。后端和数据库使用 Compose 服务名通信。
- 用 `docker compose logs -f backend` 查看后端日志，用 `docker compose down` 停止容器。具名数据卷供再次启动时使用。

需要分别调试时，先用 `docker compose up -d db` 启动 PostgreSQL，然后在两个终端分别执行以下命令。默认配置可直接配合示例数据库账号运行。自定义数据库连接时，在后端终端设置 `JDBC_URL`、`POSTGRES_USER` 和 `POSTGRES_PASSWORD`。

```powershell
Set-Location backend
mvn spring-boot:run
```

```powershell
Set-Location frontend
npm ci
npm run dev
```

Vite 和 Compose 前端都将业务 API 与健康检查代理给后端。若本地 Maven 使用自定义服务端口，在 `.env` 同步设置 `BACKEND_PORT`。

## 仓库结构

| 目录 | 职责 |
| --- | --- |
| `backend/src/main/java/org/campusrepair/` | 按账号、地点、工单、维修、验收、附件和通知拆分后端模块 |
| `backend/src/main/resources/db/migration/` | Flyway 数据库迁移入口 |
| `frontend/src/app/` | Vue 应用入口和启动页 |
| `frontend/src/shared/` | 通用 HTTP 客户端和 OpenAPI 类型。业务页面随开发进度加入 `src/features/` |
| `docs/api/` | OpenAPI 根文件及业务模块契约 |
| `docs/requirements/`、`models/` | SRS、需求追溯和 UML 源文件 |
| `docs/design/`、`docs/testing/`、`docs/iterations/` | 设计记录、验收资料和迭代计划 |
| `docs/research/`、`docs/retrospectives/`、`docs/deployment/`、`docs/ai/` | 调研、阶段复盘、部署及 AI 使用记录 |
| `database/` | 演示数据预留目录 |

阶段复盘见[需求分析与建模：典型问题、AI 使用与反思](docs/retrospectives/requirements-analysis-and-modeling.md)。

## 接口与协作

五位成员的负责范围和跨模块交接见 [五人开发分工](docs/iterations/team-assignment.md)。

[OpenAPI 契约](docs/api/openapi.yaml)与 `docs/api/modules/` 一起使用。业务接口前缀为 `/api/v1`。会话写请求先从 `GET /api/v1/auth/csrf` 获取令牌，再携带返回的请求头和同一个会话 Cookie。错误体统一包含 `code`、`message`、`fieldErrors`。数据库、通知、附件及权限规则见 [开发规范](AGENTS.md)。

改动接口时先更新 OpenAPI，再同步 Java DTO、Controller 和前端类型。需求、缺陷和任务先建 Issue，分配负责人并归入对应 Milestone；从 `main` 创建工作分支，完成后提交关联 Issue 的 PR，经评审后合并。GitHub 分支保护应要求 PR 至少一位成员评审通过，并将 Actions 检查通过设为合并条件。若在 PR 中使用了 AI 辅助，说明用途、涉及文件和人工验证情况，并将记录放入 `docs/ai/`。

```powershell
mvn -f backend/pom.xml verify
npm --prefix frontend ci
npm --prefix frontend run api:types
npm --prefix frontend run type-check
npm --prefix frontend run build
```
