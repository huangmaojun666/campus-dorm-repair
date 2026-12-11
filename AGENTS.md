# 开发规范

## 模块职责

后端包根为 `org.campusrepair`。业务 API 与 DTO 放各模块的 `api`，实体、枚举和状态规则放 `domain`，数据库查询放 `persistence`。前端的业务页面、API 封装和组件随所属功能放入 `src/features/<feature>/`。入口和路由装配归 `src/app/`，多个功能实际复用的代码再进入 `src/shared/`。

| 模块 | 职责 |
| --- | --- |
| `account`、`location` | Session、角色授权、选人查询、楼栋权限和地点维护 |
| `workorder` | 创建与代录、审核与补充、重复关联、查询及工单状态表 |
| `repair` | 维修轮次、派单与转交、预计上门、改派、接单、维修进展和完工 |
| `acceptance` | 验收、返修和评价，通过工单模块改变状态 |
| `attachment`、`notification` | 照片元数据与授权读取、邮件事件与重试任务 |
| `common` | 通用错误响应等跨模块类型 |

## 命名与数据

- Java 包名使用小写。类、记录和枚举用 `PascalCase`，方法与字段用 `camelCase`，枚举值用 `UPPER_SNAKE_CASE`。实体命名以 `Entity` 结尾，请求和响应用 `Request`、`Response` 或具体资源名。
- TypeScript 类型和 Vue 组件用 `PascalCase`，函数与字段用 `camelCase`。REST 路径用小写短横线，JSON 属性用 `camelCase`。数据库表和列用 `snake_case`。
- 用业务账号的角色映射类图中的三类业务账号。楼栋管理范围通过关联表保存。账号只持久化凭据摘要，DTO 和日志中不返回摘要。类图中的「系统」对应应用协调职责。
- 数据库迁移集中在 `backend/src/main/resources/db/migration/`。已共享的迁移提交通过新版本脚本演进。主工单和原工单使用独立引用。地点快照、维修轮次、派发及处理历史需要保留。
- 工单状态遵循 [状态图](models/work-order-state.mmd)、[状态说明](models/work-order-state-notes.md)和 SRS。状态表只校验动作、当前状态、角色与派发路径。实现业务时还须校验工单归属、楼栋权限、当前指派、当前轮次及 `expectedVersion`。状态、轮次、审计与应生成的通知任务在同一事务中保存。
- 写操作的并发约束对应提交标识、当前有效派发、单轮终局验收以及同一事件和收件人去重。照片只经受权接口读取。临时上传引用在提交时绑定，正式附件记录关联工单，结果照片同时关联本工单轮次。

## 接口修改流程

1. 在 Issue 或 PR 中标注对应的 SRS 编号及受影响流程。业务规则有缺口时记录评审结果。
2. 先修改 `docs/api/modules/` 下所属模块的 Path Item 和 Schema。新增路径或 Schema 时登记到 `docs/api/openapi.yaml`。接口应声明角色、参数类型、校验规则、状态码和错误响应。
3. 同步 Controller 与带 Bean Validation 的 DTO。前端运行 `npm --prefix frontend run api:types` 从契约更新类型；生成文件由命令更新。
4. 在 PR 中验证影响到的状态规则、响应与授权场景。经评审后合并，涉及多个模块时通知各模块负责人。

## 启动与检查

在仓库根目录将 `.env.example` 复制到 `.env`，执行 `docker compose up --build --wait`。运行 `curl.exe -f http://localhost:8080/actuator/health` 验证最小入口。前端与数据库地址、环境变量和独立调试步骤见 [README](README.md)。

```powershell
mvn -f backend/pom.xml verify
npm --prefix frontend run api:types
npm --prefix frontend run type-check
npm --prefix frontend run build
```