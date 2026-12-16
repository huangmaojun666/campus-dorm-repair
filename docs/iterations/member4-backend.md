# 成员四后端联调指南

## 运行验证

使用 Java 21、Maven 3.9 和独立的 PostgreSQL 17 测试库。以下命令在仓库根目录用 PowerShell 运行。测试通过 Flyway 在随机独立 schema 中建表，结束后清理该 schema。不要指向业务库。

```powershell
docker run -d --rm --name repair-test-pg -p 127.0.0.1:55474:5432 -e POSTGRES_USER=repair -e POSTGRES_PASSWORD=repair_dev_only -e POSTGRES_DB=repair_test postgres:17-alpine
docker exec repair-test-pg pg_isready -U repair -d repair_test
# 等到 accepting connections 再运行
$env:REPAIR_TEST_JDBC_URL='jdbc:postgresql://127.0.0.1:55474/repair_test'
mvn -f backend/pom.xml test
docker stop repair-test-pg
Remove-Item Env:REPAIR_TEST_JDBC_URL
```

未设置测试地址时会跳过 RepairFlowTest。测试用固定角色模拟已认证会话，验证实际业务服务、数据库事务和部分 MVC 请求。T01 登录及浏览器 CSRF 流程另行联调。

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
