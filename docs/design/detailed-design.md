# 校园宿舍报修与维修服务管理系统 · 详细设计规约

V1.0 送审稿　｜　2026-12-24　｜　工程基线 `6bece3f`　｜　待评审签字

依据 [SRS v1.0](../requirements/srs-v1.0.md)、[概要设计](overview-design.md)、[OpenAPI](../api/openapi.yaml) 与[状态转换表](../../models/work-order-state-notes.md)。运行节点见[部署图](../deployment/README.md)，验收编号见[测试计划](../testing/test-plan.md)。

## 1. 实现范围与接口约定

本稿描述两个迭代的目标。基线已有派发、接单、进展和完工服务，详见[维修模块联调指南](../iterations/member4-backend.md)。工作台仍含模拟数据，登录、建单、验收等接口有占位实现。完工提交非空照片引用依赖 ResultPhotoBinder，未接入时返回 501，事务不得提交。评审时需把这些依赖列入联调检查。

前端由 Vue Router 装配角色页面，Pinia 保存会话视图，Axios 使用同源 Cookie。以下路径省略 `/api/v1`。登录前 GET `/auth/csrf`，按响应中的 headerName 携带 token 提交登录，会话变化后重新取令牌。刷新页面通过 GET `/auth/session` 恢复身份。退出后清除本地用户数据并停止展示上个账号的详情。

| 模块与调用方 | 输入和校验 | 返回或写入 | 验证 |
| --- | --- | --- | --- |
| account、location · 登录页和地点选择器 | 从认证主体取得角色。宿管选人、代录及地点维护检查 managed_building，停用地点不能新建报修 | 返回可用地点与类别。房间和公共区域分类型维护，历史单保留地点快照 | C01、C02、C14 |
| workorder · 学生表单和宿管工作台 | POST `/work-orders` 或 `/work-orders/on-behalf`。校验报修人、地点和非空描述。学生建单必填类别，宿管代录必填来源 | 返回单号、状态与版本。代录另记来源、操作者和时间 | C02–C04 |
| repair · 宿管与维修工作台 | 从详情或 GET `/my/tasks` 取得单号、轮次、版本。写操作复核路径及当前指派 | 保存安排、处理记录和分轮结果，公开进展与内部备注分别投影 | C05–C08 |
| acceptance · 学生详情 | 仅主单报修人处理当前待验收轮次。关闭后可提交一次 1–5 星评价 | 终局验收按轮记录，评价归工单，宿管限所管范围查看 | C09、C10、C14 |
| attachment、notification · 表单及后台任务 | 校验上传者、用途、归属和可见范围。按事件和收件人定位邮件任务 | 业务响应只含可见附件引用，邮件处理独立于页面请求 | C11、C12 |

## 2. 工单写入与并发控制

### 建单、退回和重复报修

1. 学生首次提交生成 submissionKey，响应丢失时用原键和原内容重试。以 `(reporter_id, submission_key)` 查重。命中后核对内容，相同则返回原工单号。建议同键异文提示冲突，保留原单，具体错误码待评审。
2. 在一个事务内写 work_order、首轮 repair_round、初始 handling_record 和附件绑定。初态为 PENDING_INTAKE。并发插入触发唯一约束时，回滚失败事务后重新读取胜出记录并按上一步判定。
3. 宿管通过 intake 受理后进入 INTAKE_ACCEPTED，或通过 request-supplement 填明缺项，转 PENDING_SUPPLEMENT 并通知。仅原报修人用 supplements 补交，沿用单号，保留修改前后信息并回到待受理。
4. duplicate-link 按固定单号顺序锁定候选单和主单，复核同一公共地点、同一故障、主单未关闭、候选轮未派发，拒绝自关联与循环。候选单转 LINKED，保留独立报备记录。关联人沿主单查看共享进度，无验收权。

### 派发至完工

轮次资源为 `/work-orders/{orderNo}/rounds/{roundNo}`。Controller 校验 DTO，服务层进入事务后由 RoundStore 锁定工单，重读最新轮次和有效派发。先查对象权限，再核对 expectedVersion、轮次及 WorkOrderTransitions 的角色、状态和路径规则。校验失败不写业务记录。版本冲突提示刷新详情，禁止自动重放覆盖他人操作。

| 前置状态 | 动作及执行人 | 结果与约束 |
| --- | --- | --- |
| INTAKE_ACCEPTED 或 PENDING_REWORK | 宿管 dispatch 或 external-transfer | 站内指定有效维修人员及上门时段，进入 SCHEDULED。外部登记转交进入 TRANSFERRED，宿管 external-schedule 后才进入 SCHEDULED |
| SCHEDULED 或 IN_REPAIR | 宿管 appointment 或 reassignment | 调时段保留状态。改派先撤销旧记录的当前标记，再新增有效安排并回到 SCHEDULED。旧人员立即失去读写权限 |
| SCHEDULED | 当前人员 claim 或宿管 external-start | 站内接单和外部代录开工互斥，均进入 IN_REPAIR |
| 已安排或维修中 | 按路径登记 obstructions | 保存原因和下一步，保持状态。仅维修中可用 progress 登记公开进度或内部备注 |
| IN_REPAIR | 当前人员或代录宿管 completion | 保存结果、绑定本轮照片、进入 PENDING_ACCEPTANCE 并入队验收通知 |

成功写入时一并更新版本、轮次、处理历史和应发通知。审计保留动作、操作者、时间、轮次及状态变化。任一写入失败整体回滚。T07 统一写入接入时替换现有重复职责，避免同一动作产生两条历史。

### 验收、返修和复发

POST `acceptance` 复用上述锁和版本检查。例如当前版本为 5 时，提交 `{"expectedVersion":5,"outcome":"NOT_FIXED","reason":"阀门仍漏水"}`。保存本轮验收并创建下一轮，工单进入 PENDING_REWORK，旧轮结果和照片继续可查。FIXED 不带原因，保存验收后转 CLOSED。稍后验收离开页面即可，不写终局记录。待验收满 48 小时仅标记超时。关闭后再次发生故障由原报修人新建关联原单的工单，原单保持关闭。

## 3. 数据约束和故障处理

[数据库迁移](../../backend/src/main/resources/db/migration/V1__create_repair_schema.sql)采用 PostgreSQL 17。SRS 中 CON-02 仍待变更评审。

| 数据约束 | 失败处理与可观察结果 |
| --- | --- |
| repair_round 的单号与轮次唯一，dispatch_record 每轮至多一条 is_current，acceptance_record 每轮唯一 | 并发派发或验收仅一方提交。失败方重新读取最新版本，任务列表和时间线只体现胜出路径 |
| 上传与正式绑定分开 | POST `/attachments` 校验单张 ≤ 5 MiB 且能解码为 JPG 或 PNG。绑定失败不产生正式关联。临时文件按过期策略清理，清理前复核未绑定。GET `/attachments/{attachmentId}` 每次复核访问权，禁止暴露文件路径 |
| notification_task 的 event_key 与 recipient_id 联合唯一 | 要求补充、确定或变更上门时段、发起验收时入队。提交后异步投递，保存邮件服务确认或失败信息。仅重试未确认任务，已确认事件重放不再发送 |
| 按角色过滤查询 | 学生仅查本人报修和有权查看的共享信息，宿管按楼栋过滤，维修人员按当前指派过滤。分页总数与数据共用条件。响应和日志不输出凭据、会话令牌或私有存储路径 |

## 4. 评审签字页

评审对象为本规约、[部署图](../deployment/README.md)、[迭代计划](../iterations/milestones.md)及[测试计划](../testing/test-plan.md)。评审时填写送审提交号、结论（通过／修改后复审／不通过）、问题编号与日期。签字由本人完成。

送审提交号 __________　评审日期 __________　总体结论 __________

| 评审职责 | 核对项 | 意见或问题编号 | 本人签字 | 日期 |
| --- | --- | --- | --- | --- |
| 学生端 | 重试、验收与复发入口 | 待评审 | | |
| 工作台 | 代录、改派及外部路径 | 待评审 | | |
| 工单后端 | 状态表、幂等和审计 | 待评审 | | |
| 维修后端 | 并发派发、分轮结果及验收 | 待评审 | | |
| 平台与联调 | 权限、附件、邮件、部署和测试门槛 | 待评审 | | |

待决事项包括同键异文响应、临时照片保留时长、CON-02 变更和送审阈值。记录每项决定、责任人、修订提交及复核结果后，再由评审负责人确认版本。

评审负责人签字 __________　复核日期 __________　归档版本 __________
