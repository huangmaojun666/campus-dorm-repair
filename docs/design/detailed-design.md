# 校园宿舍报修与维修服务管理系统 · 详细设计规约

**V1.1 构件级送审稿**　｜　代码基线 [ab3a2e3](https://github.com/huangmaojun666/campus-dorm-repair/tree/ab3a2e3)　｜　待评审签字

[概要设计](overview-design.md)规定模块边界和技术选型。本规约以一次可调用、可独立验证的业务操作为单位，说明由哪个构件接收请求、依赖谁、读写哪些数据，以及失败后应保留什么状态。部署节点见[部署图](../deployment/README.md)，字段全集见 [OpenAPI](../api/openapi.yaml)，验收编号见[测试计划](../testing/test-plan.md)。

| 版本 | 修订内容 | 评审状态 |
| --- | --- | --- |
| V1.0 | 工单流程、数据约束和评审页 | 原稿随 PR #56 合入 |
| V1.1 | 对照 PR #57、#59 后的代码，补充构件接口、依赖图、算法、事务时序与构件测试 | 本次送审 |

## 1. 构件边界与依赖

下文的“已实现”指基线存在业务实现，联调结果需单独记录。“部分实现”列出可执行的范围。“拟建”表示设计建议，所列接口名供开发评审。Java 包以 [org.campusrepair](../../backend/src/main/java/org/campusrepair/) 为根。构件共享同一 Spring Boot 进程，下图聚焦业务调用，省略共用的身份查询与 JDBC 连线。实线表示已有调用，虚线表示待接入的依赖。

```mermaid
flowchart TB
  subgraph UI["浏览器"]
    Staff["工作台 Vue 页面"] --> Facade["staffApi"]
    Facade --> Mock["mockStaffApi（当前）"]
    Facade -.-> Http["api.ts / Axios"]
    Student["学生报修与验收页（拟建）"] -.-> Http
  end
  Http -.-> Entry["Spring Security"]
  subgraph App["后端构件"]
    Entry --> WO["WorkOrderController"]
    Entry --> RC["RepairController"]
    Entry --> AC["AcceptanceController"]
    Entry --> LC["LocationController"]
    WO --> Cmd["WorkOrderCommands"]
    WO --> Query["WorkOrderQueries"]
    LC --> Options["RepairOptionsStore"]
    Cmd --> Options
    RC --> DS["DispatchService"]
    RC --> RS["RepairService"]
    AC --> AS["AcceptanceService"]
    Cmd & DS & RS & AS --> Lock["RoundStore"]
    Lock --> Rules["WorkOrderTransitions"]
    DS --> DStore["DispatchStore"]
    RS --> RStore["RepairStore"]
    AS --> AStore["AcceptanceStore"]
    RS -.-> Binder["ResultPhotoBinder 实现（拟建）"]
  end
```

### 1.1 公共接口和数据所有权

所有 HTTP 路径均以 `/api/v1` 开头。为便于阅读，下文用 `W` 表示 `/work-orders/{orderNo}`，用 `R` 表示 `W/rounds/{roundNo}`。单号为字符串，轮次从 1 开始，版本从 0 开始。账号、地点、轮次主键均为 UUID。时间使用带偏移量的 OffsetDateTime。

| 边界对象 | 内容与约束 | 生产者 → 使用者 |
| --- | --- | --- |
| `Actor` | id、role，来自服务端认证主体 | RepairAccounts.current → 权限查询、写入服务 |
| `Round` | orderNo、reporter、status、version、id、number、path、worker、actor。id 是轮次主键，number 是展示序号 | RoundStore.lock → 当前事务内的业务方法 |
| `Audit` | previous、current、progress、obstruction、nextStep、internalNotes。公示进度与内部备注分列 | 服务方法 → RoundStore.save → handling_record |
| `WorkOrderChange` | orderNo、roundNo、status、version、updatedAt、nextStep | 建单或状态写入 → 页面刷新、下一次写入 |
| `ApiError` | code、message、fieldErrors。字段错误定位具体输入项 | 异常处理器 → 表单或页面提示 |

Controller 校验路径和请求体，安全过滤器与服务方法校验身份和角色，服务方法控制事务。WorkOrderCommands 虽位于 persistence 包，实际承担命令编排。建单由它初始化工单、首轮和首条历史。后续状态变更统一经过 RoundStore.save。派发、维修和验收构件只维护各自的业务记录，不另行递增工单版本。数据约束以 [V1 迁移](../../backend/src/main/resources/db/migration/V1__create_repair_schema.sql) 为准。

## 2. 客户端构件

### 2.1 工作台与 HTTP 适配器（部分实现）

| 构件 | 提供的操作 | 依赖、局部状态与失败行为 |
| --- | --- | --- |
| [shared/api.ts](../../frontend/src/shared/api.ts) | `api`、`checkHealth(): Promise<boolean>` | Axios 携带凭据。健康请求独立访问 `/actuator/health`，超时 5 秒。只有 UP 返回真，请求异常由调用方处理 |
| [staffApi.ts](../../frontend/src/features/staff/workbench/staffApi.ts) | 列表、详情、审核、派单、维修与地点操作 | `staffMock=true` 选择本地替身。真实请求由 [workbench/api.ts](../../frontend/src/features/staff/workbench/api.ts) 封装，类型来自共享 OpenAPI 声明 |
| [WorkbenchView](../../frontend/src/features/staff/WorkbenchView.vue) | 查询、代录、退回、关联、派发 | 保存筛选条件、当前单号和详情。联调时写入使用当前详情版本，成功后重查列表与详情 |
| [WorkerTasksView](../../frontend/src/features/staff/WorkerTasksView.vue) | 待接单筛选、开工、进展、完工 | 以任务返回的单号、轮次、版本定位操作。改派后若资源不可见，关闭旧任务并重查 |
| [LocationsView](../../frontend/src/features/staff/LocationsView.vue) | 选择楼栋、新增、编辑和停用地点 | 切换楼栋时清空旧选择。真实维护接口待接入，不能用模拟保存结果验收 |

**联调约定**　每次选单记录请求对应的单号，较晚到达的旧响应不能覆盖新详情。提交期间禁用重复点击。400 保留表单并标记字段，409 显示最新状态并要求用户重新决定，不能替用户重放派单或验收。501 显示功能待接入，不显示成功。

### 2.2 学生端构件（拟建）

| 构件与接口 | 内部状态 | 处理规则 |
| --- | --- | --- |
| `SessionStore.restore() → SessionResponse` | accountId、role、加载状态 | 启动时恢复会话后再进入角色路由。退出或会话失效时清空详情、上传引用和身份缓存 |
| `ReportForm.submit(draft) → WorkOrderChange` | draft、submissionKey、photoRefs、submitting | 新报修生成一次键。网络结果未知时原样重试，成功才清空草稿。复发携带 originalOrderNo |
| `PhotoPicker.upload(file,purpose) → AttachmentUploadResponse` | 每个文件的上传状态和 uploadRef | 单项失败保留其余成功项。只提交有效引用，切换账号不得复用 |
| `AcceptancePanel.decide(outcome,reason?) → WorkOrderChange` | 工单版本、当前轮次、结果和原因 | 仅在主报修人有权验收时提供入口。稍后验收直接离开，返修成功跳转下一轮，确认修好后开放评价 |

## 3. 身份、地点与公共写入构件

### 3.1 会话和业务身份（部分实现）

[AccountController](../../backend/src/main/java/org/campusrepair/account/api/AccountController.java) 已提供 `GET /auth/csrf → {headerName, token}`。登录、恢复、退出和选人方法通过前置校验后仍返回 501。目标调用顺序为获取令牌、按 headerName 设置请求头、提交 loginId 和 password、建立 Session、刷新令牌。SessionResponse 只返回 accountId 和 role。宿管选人接口分别返回学生和启用维修员的 AccountOptions。

| 待接入的入口 | 输入及处理 | 成功结果 |
| --- | --- | --- |
| POST /auth/login | LoginRequest，loginId 最长 128、password 最长 256。校验账号启用及凭据，建立服务端主体 | SessionResponse |
| GET /auth/session | 从当前会话恢复身份，拒绝失效账号 | SessionResponse |
| POST /auth/logout | 校验 CSRF 后使会话失效 | 无响应体 |
| GET /accounts/reporters | query 必填，最多 128 字符 | AccountOptions |
| GET /accounts/repair-workers | query 可选，传入时不得全为空白 | AccountOptions |

[RepairAccounts](../../backend/src/main/java/org/campusrepair/repair/persistence/RepairAccounts.java) 已提供两个内部接口。

- `current() → Actor` 从 SecurityContext 读取主体。SessionResponse 或 UUID 按账号主键查找，字符串按 login_id 查找。账号必须启用，数据库角色与认证授权项必须匹配，否则拒绝。请求体中的 reporterId 只指定代录对象。
- `requireWorker(workerId) → void` 以共享锁读取启用且角色为 REPAIR_WORKER 的账号。无记录时返回 workerId 字段错误，派发记录保持不变。

### 3.2 地点与选项（部分实现）

[RepairOptionsStore](../../backend/src/main/java/org/campusrepair/location/persistence/RepairOptionsStore.java) 的 `options() → RepairOptions` 服务于 `GET /repair-options`。学生取得启用地点，宿管再按 managed_building 过滤，维修人员被拒绝。`checkCategory(category)` 在建单前验证可选类别。提交时仍需重读地点，避免用户打开表单后地点被停用。

[LocationController](../../backend/src/main/java/org/campusrepair/location/api/LocationController.java) 的楼栋列表及地点维护方法仍为占位。目标接口如下。

| 入口 | 构件方法与返回类型 |
| --- | --- |
| GET /buildings | listBuildings → BuildingOptions |
| GET /buildings/{buildingId}/locations | listLocations → LocationOptions |
| POST /buildings/{buildingId}/locations | 拟建 LocationService.create(buildingId, CreateLocationRequest) → LocationResponse |
| PATCH /buildings/{buildingId}/locations/{locationId} | 拟建 LocationService.edit(buildingId, locationId, EditLocationRequest) → LocationResponse |

事务内校验宿管范围，编辑时按楼栋和地点联合定位，按 `(building_id, location_type, location_number)` 保证同类编号唯一。停用只改 enabled，历史详情读取建单快照。

### 3.3 状态判定与事务写入（已实现）

[WorkOrderTransitions](../../backend/src/main/java/org/campusrepair/workorder/domain/WorkOrderTransitions.java) 的 `next(status,action,role,path) → Optional<WorkOrderStatus>` 是无数据库访问的规则表。命中返回下一状态，未命中由 Round.next 转为 INVALID_STATE。角色相同的两名维修员能否操作同一工单，由下述对象权限检查决定。

[RoundStore](../../backend/src/main/java/org/campusrepair/repair/persistence/RoundStore.java) 参与调用方事务。以下为修改已有工单的一般顺序，具体业务写入及通知顺序见各节。

```text
lock(actor, orderNo, roundNo?, expectedVersion) → Round
  在授权范围内按单号 SELECT ... FOR UPDATE OF w，未命中返回 404
  获锁后重新查询最大轮次和 is_current 的派发记录
  若当前维修员已被换下，返回 404
  若指定轮次已过期，返回 409 ROUND_CONFLICT
  若版本不同，返回 409 VERSION_CONFLICT
  返回本事务使用的 Round

save(round, action, path, audit, now, nextStep, mainOrderNo?) → WorkOrderChange
  检查只有 LINK_DUPLICATE 携带主单号
  通过 round.next 得出目标状态
  根据单号和旧版本更新状态、主单引用、更新时间及 version + 1
  若影响行数不为 1，抛出 VERSION_CONFLICT
  将审计写入原轮次。返修响应中的 roundNo 加 1
  返回变更结果，由调用方提交事务
```

宿管的行锁范围由地点所属楼栋决定，学生限本人且 main_order_no 为空，维修人员限最新轮次当前指派。先锁工单再读轮次，避免等待锁期间发生改派后继续沿用旧指派。即使登记进展后状态名称不变，版本也递增。`save` 只计算返修响应轮次，创建新轮次由验收构件负责。

## 4. 工单命令与查询构件（已实现，照片绑定除外）

[WorkOrderController](../../backend/src/main/java/org/campusrepair/workorder/api/WorkOrderController.java) 将写请求交给 [WorkOrderCommands](../../backend/src/main/java/org/campusrepair/workorder/persistence/WorkOrderCommands.java)，读请求交给 [WorkOrderQueries](../../backend/src/main/java/org/campusrepair/workorder/persistence/WorkOrderQueries.java)。两者共享数据库，查询方法不触发状态迁移。

### 4.1 建单和代录

| 入口 | 方法、主要参数 | 输出 |
| --- | --- | --- |
| POST /work-orders | `create(CreateWorkOrderRequest) → Submission`。submissionKey、locationId、category、description 必填，可带 originalOrderNo、photoRefs | created 为真返回 201，否则返回 200。响应体均为 WorkOrderChange |
| POST /work-orders/on-behalf | `record(RecordWorkOrderRequest)`。reporterId、locationId、source、description 必填，category 可选 | 201 WorkOrderChange，记录代录人和实际报修人 |

建单和代录的描述最多 4000 字符，类别最多 64 字符。学生提交键最长 128 字符。

**create 的判定顺序**

1. 获取学生主体。当前传入非空 photoRefs 立即返回 501，未写工单。无照片时进入 replay。
2. 按 `(reporter_id, submission_key)` 查找已有单，读取首轮 CREATE 历史中的原始描述。比较地点、原始描述、类别、复发原单号。相同则返回原单号及最新轮次、状态和版本，任一不同则返回 409 SUBMISSION_CONFLICT。使用首条历史可避免补交后再重试被误判。
3. 未命中时校验类别。复发原单必须属于当前学生且已 CLOSED，使用共享锁读取。新单写 original_order_no，旧单保持关闭。
4. `insert` 加共享锁读取启用地点和楼栋，保存楼名、地点编号及类型快照。生成 `WO-` 加 UUID 的单号，插入 PENDING_INTAKE、版本 0 的工单。若成功，插入轮次 1 和 CREATE 历史。
5. 两个请求同时查无记录时，由 `ON CONFLICT (reporter_id,submission_key) DO NOTHING` 仲裁。影响行数为 0 的请求在 READ COMMITTED 下用新语句重查并执行第 2 步。只有插入成功方创建首轮和审计。

**record 的差异**　校验宿管角色、代录来源（GROUP_CHAT 或 OFFLINE）、有效学生和所管楼栋。共用 insert，写 recorded_by 和 RECORD 历史。代录不传 submissionKey，不具备学生建单的同键重试语义。网络结果未知时先查列表核实。

### 4.2 受理、补充和重复关联

下列写操作均携带 expectedVersion，成功返回 WorkOrderChange。

| HTTP / 方法 | 允许条件 | 同一事务内的效果 |
| --- | --- | --- |
| POST W/intake · `intake(no,version)` | 宿管，PENDING_INTAKE | 转 INTAKE_ACCEPTED，记录 ACCEPT_INTAKE，200 |
| POST W/request-supplement · `request(no,req)` | 宿管，待受理，requestedInformation 非空 | 转 PENDING_SUPPLEMENT，缺项写入历史，向报修人写入待发任务，200 |
| POST W/supplements · `supplement(no,req)` | 本人，待补充 | 读取旧描述，用 supplementalInformation 替换，前后值同时入审计，回 PENDING_INTAKE，201 |
| POST W/duplicate-link · `link(no,req)` | 宿管，候选状态为待受理、待补充、已受理或待返修 | 写 LINKED 和 main_order_no，保留两份报备，201 |

**link 的双工单锁算法**　先拒绝自关联。按单号排序后一次锁定权限范围内的两张工单，未取满两行返回 404。再校验候选单版本和最新轮次。两单必须属于同一公共地点，主单不能已关联或已关闭，候选单不能已有从单、本轮派发记录或派发路径。双方类别明确且均非“其他”时，类别不同则拒绝。是否同一故障由宿管确认，系统不凭描述相似度自动合并。固定锁顺序避免两次反向关联互相等待。

### 4.3 列表与详情的读取算法

`list(page,size,building,status,overdue) → WorkOrderPage` 对应 GET /work-orders。页码默认 1，每页默认 20，最多 100。以只读 REPEATABLE_READ 事务执行计数和分页，复用同一过滤条件。先连接主单，再按 `coalesce(主单号,自身单号)` 取最大轮次和有效安排。按本单与主单中较新的更新时间降序、单号升序排序，偏移量为 `(page−1)×size`。

`detail(no) → WorkOrderDetail` 对应 GET W。先限制可查工单，再由 view、timeline、attachments 和 rating 生成字段。时间线按轮次、记录时间、记录 ID 排序。历史地点始终使用快照。

| 视图 | 查询范围 | 关键字段 |
| --- | --- | --- |
| REPORTER | 本人未关联到其他单的报修 | 可见版本、来源、原单号。仅待验收时 canAccept 为真 |
| SHARED | 本人的关联报备 | 保留自身单号和描述，展示主单进度与共享状态。版本为空，禁止验收 |
| ADMIN | managed_building 内的地点 | 可见代录人、报修人、变更前后值、受阻原因和内部备注。评价意见差异见第 9 节 |
| WORKER | 最新轮次指派给本人的主单 | 可查详情。普通列表拒绝维修员，使用 GET /my/tasks |

超时标记要求本单为 PENDING_ACCEPTANCE，且 `pending_acceptance_since ≤ 当前时间 − 配置小时数`。默认 48 小时，等于阈值即命中。查询不写状态、不代替学生验收。

## 5. 派发与维修构件（已实现，结果照绑定除外）

### 5.1 派发策略和派发记录

[DispatchService](../../backend/src/main/java/org/campusrepair/repair/DispatchService.java) 以单号、轮次、请求 DTO 为输入，调用 RepairAccounts、RoundStore 和 [DispatchStore](../../backend/src/main/java/org/campusrepair/repair/persistence/DispatchStore.java)。各操作返回 WorkOrderChange。上门时段 VisitWindow 要求 endAt 晚于 startAt，attendanceRequirement 非空且不超过 500 字符。

| 入口与方法 | 关键输入和判定 | 输出状态 |
| --- | --- | --- |
| POST R/dispatch · dispatch | 已受理或待返修。校验 workerId，写 INTERNAL 和 visit | SCHEDULED，201 |
| POST R/external-transfer · transfer | 已受理或待返修。写 EXTERNAL、externalRecipient、transferredAt，暂不上门 | TRANSFERRED，201 |
| POST R/external-schedule · schedule | 仅已转交。保留接收方和转交时间，填写 visit，可补 externalArrangement | SCHEDULED，201 |
| PATCH R/appointment · adjust | 已安排或维修中。保留原人员，替换 visit，记录 reason | 原状态，200 |
| POST R/reassignment · reassign | 已安排或维修中。路径不可变，站内须换有效人员，外部须换安排，未传 visit 则继承 | SCHEDULED，201 |

`record` 先判定动作与路径，再构建 Arrangement。首次派发写 repair_round.dispatch_path。后续变更先将旧记录的 is_current 置假，再新增当前记录。改派还清空 started_by 和 started_at，要求新人员重新开工。数据库部分唯一索引限制每轮至多一条当前记录。首次确定时段触发 VISIT_SCHEDULED，已有时段发生变化触发 VISIT_CHANGED。仅换人且时段相同不重复发时段通知。最后写入变更前后安排和工单版本。

### 5.2 维修执行与分轮结果

[RepairService](../../backend/src/main/java/org/campusrepair/repair/RepairService.java) 的 `current(no,n,version,action)` 完成锁定和状态预检。涉及轮次数据的操作委托 [RepairStore](../../backend/src/main/java/org/campusrepair/repair/persistence/RepairStore.java)。站内由当前维修员操作，外部由所管宿管代录。

| 入口与方法 | 处理步骤 | 输出 |
| --- | --- | --- |
| GET /my/tasks · tasks | 限最新轮次、本人、有效站内派发。pendingOnly 为真只查已安排，否则还查维修中 | 200 RepairTaskPage |
| POST R/claim · claim | 站内已安排，服务端取当前时间，start 保存开工人和时间 | 200 IN_REPAIR |
| POST R/external-start · externalStart | 外部已安排，使用请求中的 startedAt，另记操作时间 | 200 IN_REPAIR |
| POST R/progress · progress | 维修中，publicProgress 与 internalNotes 至少一项，分列写审计 | 201，状态不变 |
| POST R/obstructions · obstruct | 已安排或维修中，写 reason、nextStep | 201，状态不变 |
| POST R/completion · complete | 维修中，repairResult 非空且最多 4000 字符。先绑定照片，再写结果、completed_at 和 pending_acceptance_since，入队验收通知并保存审计 | 201 PENDING_ACCEPTANCE |
| GET R/result · result | 按单号和指定轮次查询已完工记录，验证报修人、关联人、所管宿管或当前指派。按轮过滤结果照 | 200 RepairResultResponse，不可见或未完工返回 404 |

结果查询与任务查询使用只读 REPEATABLE_READ。关联学生通过主单号查询结果。照片只返回可见摘要，原始文件必须再次鉴权。完工绑定发生异常时，结果、待验收时间、任务和工单版本全部保持原值。

## 6. 验收与评价构件（已实现）

[AcceptanceController](../../backend/src/main/java/org/campusrepair/acceptance/api/AcceptanceController.java) 解析 [AcceptanceDtos](../../backend/src/main/java/org/campusrepair/acceptance/api/AcceptanceDtos.java)。[AcceptanceService](../../backend/src/main/java/org/campusrepair/acceptance/AcceptanceService.java) 编排锁定、规则判定和事务，[AcceptanceStore](../../backend/src/main/java/org/campusrepair/acceptance/persistence/AcceptanceStore.java) 负责验收、返修轮次和评价持久化。

### 6.1 验收决策

`POST R/acceptance → accept(orderNo,roundNo,AcceptanceRequest) → 201 WorkOrderChange`。expectedVersion 为非负整数。FIXED 不带原因，NOT_FIXED 必须有非空原因且不超过 1000 字符。稍后验收不发终局请求。以下示例以首轮、版本 5 的待验收工单为起点。

```mermaid
sequenceDiagram
    participant UI as 学生详情
    participant API as AcceptanceController
    participant S as AcceptanceService
    participant R as RoundStore
    participant A as AcceptanceStore
    UI->>API: POST acceptance，轮次 1，版本 5
    API->>S: accept(no, 1, request)
    S->>R: lock(报修人, no, 1, 5)
    alt 当前轮次或版本已变化
        R-->>S: ROUND_CONFLICT 或 VERSION_CONFLICT
        S-->>API: 事务回滚
        API-->>UI: 409，刷新详情
    else 校验通过
        R-->>S: Round(1, PENDING_ACCEPTANCE, 5)
        S->>S: round.next 校验验收动作
        S->>A: recordDecision(第 1 轮, request, now)
        alt NOT_FIXED
            S->>A: createReworkRound(第 1 轮)
            S->>R: save(REPORT_NOT_FIXED)，审计归第 1 轮
            R-->>S: 第 2 轮，PENDING_REWORK，版本 6
        else FIXED
            S->>R: save(CONFIRM_FIXED)，审计归第 1 轮
            R-->>S: 第 1 轮，CLOSED，版本 6
        end
        S-->>API: 事务提交成功
        API-->>UI: 201 WorkOrderChange
    end
```

**返修后的数据断言**　以 `{"expectedVersion":5,"outcome":"NOT_FIXED","reason":"阀门仍漏水"}` 为例。

| 数据对象 | 提交后应观察到的值 |
| --- | --- |
| work_order | 单号不变，PENDING_REWORK，version=6 |
| repair_round | 第 1 轮保留派发、结果和完工时间。第 2 轮为新 UUID，尚未派发 |
| acceptance_record | 第 1 轮恰有一条 NOT_FIXED 记录，原因与请求相同。第 2 轮无验收 |
| handling_record | 第 1 轮新增 REPORT_NOT_FIXED，前态为 PENDING_ACCEPTANCE |
| 客户端 | 使用第 2 轮和版本 6 重查，不再允许验收第 1 轮 |

若同版本的 FIXED 请求随后获得锁，最新轮次已变，优先返回 ROUND_CONFLICT。若 FIXED 先提交，轮次未变，后到的返修请求命中 VERSION_CONFLICT。即使绕过前面的重复判断，`recordDecision` 在 round_id 唯一冲突时也会抛出 ROUND_CONFLICT。写审计失败必须撤销验收、增轮和版本更新。

### 6.2 评价写入和读取

- `POST W/rating → rate(orderNo,CreateRatingRequest)`。锁定当前主单并检查版本。必须 CLOSED，且 confirmedByReporter 查到本人在当前轮作出的 FIXED 决定。score 为 1–5 的整数，可选 comment 最长 1000 字符。`insertRating` 以 order_no 为主键插入，成功返回 201 RatingResponse。重复评价返回 409 ALREADY_RATED，原值不变。评价不推进工单版本。
- `GET W/rating → visibleRating(orderNo)`。本人可读评价全文，授权宿管仅看评分和时间，其他身份或尚未评价返回 404。工单详情复用此规则的整改要求见第 9 节。

## 7. 附件和通知构件

### 7.1 上传、绑定与下载（部分实现）

[AttachmentController](../../backend/src/main/java/org/campusrepair/attachment/api/AttachmentController.java) 接收 `POST /attachments` 的 file、purpose。[AttachmentUploadValidation](../../backend/src/main/java/org/campusrepair/attachment/api/AttachmentUploadValidation.java) 已检查空文件、大小、声明类型和文件签名。空文件或签名不符返回 400，超过 5 MiB 返回 413，类型不支持返回 415。通过这些检查后仍返回 501。文件签名检查不能代替完整图片解码。

**拟建接口与资源生命周期**

| 接口 | 算法及持久化边界 |
| --- | --- |
| `stage(file,purpose,actor) → AttachmentUploadResponse` | 解码 JPEG/PNG，生成服务端存储标识，保存文件。临时记录包含引用、上传者、用途、会话关联、过期时间和存储标识。返回 uploadRef、purpose、mediaType、byteCount |
| `bindFault(orderNo,actorId,refs)` | 建单事务内锁定临时记录，逐项核对同会话、本人、未过期、未消费且用途为 FAULT_PHOTO。正式记录写 order_no，round_id 为空 |
| [ResultPhotoBinder](../../backend/src/main/java/org/campusrepair/repair/ResultPhotoBinder.java) 的 `bind(orderNo,roundId,actorId,refs)` | 接口已定义，实现待注册。复用引用检查，限定 RESULT_PHOTO，写入同单同轮。RepairService 在 refs 非空且找不到实现时返回 501 |
| `GET /attachments/{attachmentId} → Resource` | 先按身份校验工单范围，再按共享范围或上传者校验照片。只有通过后才能读取 storage_ref，响应不得包含实际文件路径 |

V1 的 attachment.order_no 非空，不能直接容纳建单前的上传。建议新迁移增加临时引用表。绑定时沿用同一文件标识，在同一数据库事务内写正式元数据并消费引用。任一项失败整批回滚，保留临时引用供重试。清理任务只处理已过期、未消费且无正式引用的文件。接入后需把照片引用集合纳入建单重试内容比较，并保留已成功请求的重放能力。

### 7.2 邮件入队与发送（入队已实现，发送拟建）

| 事件 | 生产者 | 收件人 |
| --- | --- | --- |
| SUPPLEMENT_REQUESTED | WorkOrderCommands.request | 本单报修人 |
| VISIT_SCHEDULED、VISIT_CHANGED | DispatchService.record → RoundStore.enqueue | 主单及关联单报修人，按账号去重 |
| ACCEPTANCE_REQUESTED | RepairService.complete → RoundStore.enqueue | 同上，收到通知不授予验收权 |

事件键由轮次 UUID、事件类型和本次写入后的版本拼接，数据库对 `(event_key,recipient_id)` 加唯一约束。业务事务失败时不能留下邮件任务。发送服务故障发生在提交后，不回滚已保存的工单。

拟建 `NotificationWorker.deliver(taskId)`。单机演示先使用单个执行器，读取已提交的 PENDING 或允许重试的 FAILED。若已 ACKNOWLEDGED 则跳过。邮件正文只含工单号、事件及登录入口。服务确认后记录 acknowledged_at 并置 ACKNOWLEDGED，失败则置 FAILED，记录脱敏原因。以 created_at 到 acknowledged_at 的间隔核对 60 秒送审目标。若对方已接收但本地未记下确认，仅靠任务唯一键无法保证外部只收到一次，需评审服务商幂等支持及重试上限。

## 8. 错误响应与构件验证

[RepairErrors](../../backend/src/main/java/org/campusrepair/repair/api/RepairErrors.java) 把工单、维修、地点和验收模块的 RepairFailure 转换为 ApiError。字段不合法为 400，角色禁止为 403，对象不存在或不在查询范围为 404，状态、版本、轮次或唯一业务约束冲突为 409。会话和 CSRF 由安全过滤器处理。未接入的能力保留 501，不能将其作为通过证据。

下表中 W、R 是测试类缩写，仅在本表使用。W 表示 [WorkOrderFlowTest](../../backend/src/test/java/org/campusrepair/workorder/WorkOrderFlowTest.java)，R 表示 [RepairFlowTest](../../backend/src/test/java/org/campusrepair/repair/RepairFlowTest.java)。列出测试方法仅说明存在对应测试代码。

| 需求与构件 | 输入或故障注入 | 可核验结果 | 测试入口 |
| --- | --- | --- | --- |
| US-01、20 · 身份和地点 | 跨楼代录，随后修改地点 | 越权拒绝，历史快照保留 | W.optionsAndProxyAreScopedAndSnapshotsSurvive，C01、C14，登录及维护待联调 |
| US-02、05、NFR-03 · 建单 | 同学生、同键并发 | 一单一轮一条初始历史 | W.concurrentRetriesCreateOneOrderAndOneAudit，C02 |
| US-06、07、18 · 退回 | 制造通知或审计写入失败 | 状态、审计和任务同回滚 | W.supplementAuditAndNotificationRollBackTogether，C03、C12 |
| US-04、08、NFR-01 · 关联 | 关联学生和当前维修人员查详情 | 共享字段受限，当前指派可读 | W.linkedStudentOnlySeesPublicProgressAndCurrentWorkerHasAccess，C04 |
| US-09、10、NFR-03 · 派发 | 同版本站内派单与转交 | 只有一条有效路径 | R.simultaneousDispatchAndTransferHaveExactlyOneWinner，C05 |
| US-11、12、NFR-05 · 改派 | 换人后由旧人员查询或接单 | 旧权限撤销，时段及审计保留 | R.reassignmentRevokesOldWorkerAndKeepsVisitAndAudit，C06 |
| US-13、14 · 维修 | 外部开工，记录内部备注 | 无站内任务，内部备注不公开 | R.externalWorkKeepsPrivateNotesSeparateAndDoesNotCreateWorkerTasks，C07 |
| US-03、14 · 附件 | 未注册绑定器时携带完工照 | 保持维修中，未生成待验收结果 | R.invalidCompletionAndMissingPhotoBindingLeaveTaskInRepair，C08、C11 |
| US-15、16 · 验收 | 同版本提交相反结论，另测审计失败 | 成功方唯一，失败事务无残留轮次 | R.simultaneousConflictingDecisionsProduceOneConsistentOutcome、R.failedAuditRollsBackDecisionNewRoundAndVersion，C09 |
| US-16 · 复发 | 传本人已关闭单号或他人单号 | 仅本人已关闭工单可复发 | W.recurrenceRequiresOwnClosedOrder，C10 |
| US-17、19 · 评价和超时 | 并发评价，跨过 48 小时阈值 | 保留首次评价，超时不自动验收 | R.concurrentRatingsAndRetriesKeepExactlyOneOriginalRating、W.overdueFilterKeepsCountAndEligibilityConsistent，C14 |
| NFR-02、04 · 列表和表单 | 1 万单分页、移动视口、键盘操作 | 分接口统计 P95 和失败率，检查焦点与提交 | C13、C15 待系统环境执行 |

## 9. 设计评审与签字

对应[迭代任务](../iterations/team-assignment.md)和[里程碑](../iterations/milestones.md)。下列项目由评审人核对后填写处理结论与复核提交。

| 编号 | 现状及处理建议 | 验收证据 |
| --- | --- | --- |
| D01 · 评价字段 | [评价契约](../api/modules/acceptance.paths.yaml)要求宿管读取时 comment 为空。AcceptanceStore.visibleRating 已过滤，WorkOrderQueries.rating 仍直接读取 comment 并用于宿管详情。建议统一读取规则 | 同一宿管分别查详情和评价，两处均无评语，学生本人仍可见 |
| D02 · 会话和工作台 | 真实登录、选人及地点维护未接通，staffMock 为真 | 关闭模拟数据后，用三类会话完成 C01、C02、C06 |
| D03 · 照片 | 确认临时表、引用有效期、失败清理和重复建单的照片比较规则 | C11 增补过期、跨会话、并发消费和回滚重试 |
| D04 · 通知 | 明确确认超时、最大重试次数及外部重复投递处理方式 | C12 同时核查本地任务与测试邮件服务调用记录 |
| D05 · 基线 | [SRS](../requirements/srs-v1.0.md) 的 CON-02 仍为 MySQL，工程采用 PostgreSQL 17。数据库变更与送审阈值按需求变更流程确认 | 需求版本、评审结论和提交号 |

**签字范围**　本规约及关联的部署图、迭代计划、测试计划。结论可填通过、修改后复审或不通过。签字由本人完成。

送审提交号 __________　评审日期 __________　总体结论 __________

| 评审职责 | 核对内容 | 意见或问题编号 | 本人签字 | 日期 |
| --- | --- | --- | --- | --- |
| 学生端 | 草稿与重试、验收、复发入口 | 待评审 | | |
| 工作台 | 代录、改派、外部路径及模拟切换 | 待评审 | | |
| 工单后端 | 锁顺序、幂等、查询权限和审计 | 待评审 | | |
| 维修后端 | 派发、完工、分轮结果和验收回滚 | 待评审 | | |
| 平台与联调 | 会话、附件生命周期、邮件任务及验证证据 | 待评审 | | |

修订提交 __________　复核结果 __________　评审负责人签字 __________　日期 __________
