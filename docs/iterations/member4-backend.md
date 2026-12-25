# 成员四后端联调指南

## 运行验证

使用 Java 21、Maven 3.9 和独立的 PostgreSQL 17 测试库。以下命令在仓库根目录用 PowerShell 运行。测试通过 Flyway 在随机独立 schema 中建表，结束后清理该 schema。不要指向业务库。

```powershell
docker run -d --rm --name repair-test-pg -p 127.0.0.1:55474:5432 -e POSTGRES_USER=repair -e POSTGRES_PASSWORD=repair_dev_only -e POSTGRES_DB=repair_test postgres:17-alpine
docker exec repair-test-pg pg_isready -U repair -d repair_test
# 等到 accepting connections 再运行
$env:REPAIR_TEST_JDBC_URL='jdbc:postgresql://127.0.0.1:55474/repair_test'
mvn -f backend/pom.xml verify
docker stop repair-test-pg
Remove-Item Env:REPAIR_TEST_JDBC_URL
```

检查 Maven 汇总及 `backend/target/surefire-reports/` 中的 RepairFlowTest 报告，确认已执行且 `Skipped: 0`。未设置 `REPAIR_TEST_JDBC_URL` 时会跳过该组数据库测试，即使构建成功也不能证明业务流程已验证。独立的 AcceptanceInputTest 无需数据库即可校验验收和评分请求体。

测试使用固定身份。并发验收、并发评分和稍后验收场景使用独立模拟会话，经过 Spring Security 过滤链和实际 CSRF 令牌接口。T01 登录及浏览器操作另行联调。

## 第一阶段 · T17–T19

API 前缀为 `/api/v1`。以下轮次操作使用 `/work-orders/{orderNo}/rounds/{roundNo}/`，末尾接表中路径。宿管使用所管楼栋的工单。写请求携带同一会话的 Cookie、CSRF 请求头和 JSON 请求体。用详情或上次响应的最新 `version` 作为 `expectedVersion`。冲突返回 409，刷新后核对轮次和状态再操作。

| 请求 | 当前条件 | 请求字段（均另带 expectedVersion） | 成功结果 |
| --- | --- | --- | --- |
| POST dispatch | 已受理或待返修 | workerId、visit | 201，已安排 |
| POST external-transfer | 已受理或待返修 | externalRecipient、transferredAt | 201，已转交 |
| POST external-schedule | 已转交 | visit、可选 externalArrangement | 201，已安排，无站内任务 |
| PATCH appointment | 已安排或维修中 | visit、reason | 200，状态不变 |
| POST reassignment | 已安排或维修中 | path、reason、可选 visit，站内传新 workerId，外部传新 externalArrangement | 201，已安排，重新接单或登记开工 |

以第一轮站内派单为例，向 `POST /api/v1/work-orders/WO-1/rounds/1/dispatch` 发送以下内容。工单号、版本、启用的维修账号 UUID 和上门时间按实际数据替换。

```json
{
  "expectedVersion": 1,
  "workerId": "54a1f4aa-8cc9-4bea-a94f-23ec53a4c202",
  "visit": {
    "startAt": "2027-01-02T10:00:00+08:00",
    "endAt": "2027-01-02T11:00:00+08:00",
    "attendanceRequirement": "请留人"
  }
}
```

## 与其他成员交接

- 成员二按契约对调时段使用 PATCH。工作台分支中的 POST 需要在接入真实接口时调整。
- 成员三建单时写入首轮。当前复用 WorkOrderTransitions，RoundStore 在事务中锁工单、读取最大轮次、校验版本并写状态和审计。T07 的统一写入接口可用后应在这里对接，避免双写。
- 成员五在 T01 提供可信的 Spring Security 主体及 ROLE_ 角色。RepairAccounts 支持登录名、UUID 对象或 SessionResponse，字符串始终按 login_id 查询。派发时查询 managed_building 和启用账号。T35 消费同一事务写入的 PENDING 通知任务，按事件和收件人去重。这里不直接发送邮件。
- 共享安排与当前指派分别通过 repair_round、dispatch_record 查询。取当前轮次和 is_current=true 的记录，避免改派后仍给旧人员权限。

## 第二阶段 · T20–T22

维修人员先调用 `GET /api/v1/my/tasks?page=1&size=20&pendingOnly=true`，以返回的 orderNo、roundNo、version 发起接单。pendingOnly=false 同时返回本人正在维修的任务。下表沿用第一阶段轮次路径。例子中版本号只作演示，以实际响应为准。

| 调用 | JSON 示例 | 结果 |
| --- | --- | --- |
| POST claim | `{"expectedVersion":2}` | 当前站内维修人员接单，200 |
| POST external-start | `{"expectedVersion":3,"startedAt":"2027-01-02T10:05:00+08:00"}` | 宿管代录外部开工，200，与站内接单二选一 |
| POST progress | `{"expectedVersion":3,"publicProgress":"已带配件到场","internalNotes":"请宿管协助"}` | 至少填一项，201 |
| POST obstructions | `{"expectedVersion":4,"reason":"缺少配件","nextStep":"明日补齐"}` | 已安排、维修中均可，状态不变，201 |
| POST completion | `{"expectedVersion":5,"repairResult":"已更换阀门"}` | 201，进入待验收，写入通知任务 |
| GET result | 无请求体 | 200，返回指定轮次的公开结果和可见照片 |

成员二在工作台提交 external-start 时须传带时区的 startedAt。成员三组装时间线时将 public_progress 与 internal_notes 分开，内部信息不向学生公开。成员五为 T33 注册 ResultPhotoBinder 实现，校验会话、上传用途和归属，在完工事务中完成绑定。未接入前可省略 photoRefs 或传空数组，提供非空引用将返回 501，保留原状态，不丢弃照片后静默完工。结果查询使用主单号，关联学生仅能查看公开内容和共享照片。

## 第三阶段 · T26、T28

### 学生验收与返修

学生详情在 `canAccept=true` 时向主工单报修人展示入口。使用详情中的 `orderNo`、`roundNo`、`version`，将版本放在请求体的 `expectedVersion`。缺少版本时应重新获取详情。登录后调用 `GET /api/v1/auth/csrf`，写入时携带同一会话 Cookie，并用返回的 `headerName` 和 `token` 设置请求头。

待验收时调用 `POST /api/v1/work-orders/{orderNo}/rounds/{roundNo}/acceptance`。下表以第一轮完工后版本 3 为例，两个提交选项互斥。

| 学生选择 | 请求体 | 结果 |
| --- | --- | --- |
| 确认修好 | `{"expectedVersion":3,"outcome":"FIXED"}` | 201，原单 CLOSED，轮次 1，版本 4 |
| 未修好 | `{"expectedVersion":3,"outcome":"NOT_FIXED","reason":"接头仍漏水"}` | 201，原单 PENDING_REWORK，轮次 2，版本 4 |
| 稍后验收 | 返回详情或列表，无需提交 | 保持待验收，保留后续入口 |

同轮只能有一个最终结论。返修原因、原维修结果和验收审计保存在失败轮次，下一轮从空的安排开始。前端用响应中的 roundNo、version 更新页面。收到 409 时重新读取工单，核对最新轮次和状态，避免自动重发相反的结论。关闭后复发由 T27 创建关联新单。

验收结论只接受字符串 `FIXED`、`NOT_FIXED`。返修原因和评价意见最多 1000 字符，填写时不能全为空白。非法请求返回 400，未登录返回 401，角色或 CSRF 校验失败返回 403，工单不可见返回 404。超时标记不会阻止验收。

### 评分及查询

- 本人确认关闭后，用 `POST /api/v1/work-orders/{orderNo}/rating` 提交 `{"expectedVersion":4,"score":5,"comment":"处理及时"}`。score 为 1–5 的整数，comment 可省略。成功返回 201 和评价记录，评价不改变工单状态和版本。重复提交返回 409 ALREADY_RATED。
- `GET /api/v1/work-orders/{orderNo}/rating` 返回 200 和 RatingResponse。本人可见评价意见，所管楼栋宿管可见工单号、评分和提交时间。没有评价或超出数据范围返回 404，维修人员无此接口权限。共享报修进度不授予验收和评价权限。
- T11 组装详情时，成员三可调用 `AcceptanceService.visibleRating(orderNo).orElse(null)` 填充 `WorkOrderDetail.rating`。该方法按当前会话判断可见性。成员一、二可使用同一响应类型展示本人评价和宿管评分。

### 与系统测试计划对应的复验范围

| 用例 | 已用固定身份和 PostgreSQL 验证 | 仍需联调 |
| --- | --- | --- |
| C08 | 换会话后可重新读取结果，未提交验收时不产生终局记录 | T01 真实登录、T29 页面入口、T33 照片绑定 |
| C09 | 关联人和空原因被拒。两个会话同时提交相反结论，一次 201、一次 409，旧版本重放失败。审计失败时验收、轮次与版本一并回滚 | T07 统一状态写入接通后复测，T11 核对详情时间线 |
| C10 | 原单返修后进入第二轮，可再次派单、完工和关闭。第一轮结果及预置照片元数据仍归第一轮 | 关闭后复发新单由 T27 实现，正式照片读取依赖 T33 |
| C14 | 未确认关闭不可评价，拒绝 0、6 星和重复评分。两会话并发评价只保存一条。本人和所管楼栋宿管按权限查询，待验收满 48 小时仍可验收 | T15 的超时标记、列表和计数，T05 的地点停用，T31、T43 页面展示 |

系统测试仍需在真实接口接通后按团队计划执行。以上验证只覆盖本模块及表中列出的交互。
