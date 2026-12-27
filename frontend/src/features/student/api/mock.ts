import { ApiFailure } from '../../../shared/http'
import type {
  AcceptanceRequest,
  AttachmentPurpose,
  AttachmentSummary,
  AttachmentUploadResponse,
  CreateRatingRequest,
  CreateWorkOrderRequest,
  ListWorkOrdersQuery,
  LocationOption,
  LoginRequest,
  RatingResponse,
  RepairResultResponse,
  SessionResponse,
  StudentRepairOptions,
  SubmitSupplementRequest,
  TimelineEntry,
  VisitWindow,
  WorkOrderChange,
  WorkOrderDetail,
  WorkOrderPage,
  WorkOrderStatus,
} from './types'

/**
 * 学生端本地 Mock。结构与 OpenAPI 契约一致，失败时抛出 ApiFailure，
 * 便于后端接口就绪后仅切换 USE_MOCK 完成接入。
 */

const MAX_PHOTO_BYTES = 5 * 1024 * 1024

const SESSION_KEY = 'repair-mock-session'

const accounts: { accountId: string; loginId: string; password: string; role: SessionResponse['role'] }[] = [
  { accountId: 'a1000000-0000-4000-8000-000000000001', loginId: '20240101', password: '123456', role: 'STUDENT' },
  { accountId: 'a2000000-0000-4000-8000-000000000001', loginId: 'admin', password: '123456', role: 'DORM_ADMIN' },
  { accountId: 'a3000000-0000-4000-8000-000000000001', loginId: 'worker', password: '123456', role: 'REPAIR_WORKER' },
]

const buildings = [
  { buildingId: 'b1000000-0000-4000-8000-000000000001', name: '东区学生公寓 3 栋' },
  { buildingId: 'b1000000-0000-4000-8000-000000000002', name: '东区学生公寓 5 栋' },
  { buildingId: 'b1000000-0000-4000-8000-000000000003', name: '西区学生公寓 1 栋' },
]

const locationRows: { locationId: string; buildingId: string; locationNumber: string; locationType: 'ROOM' | 'PUBLIC_AREA'; enabled: boolean }[] = [
  { locationId: 'c1000000-0000-4000-8000-000000000101', buildingId: buildings[0].buildingId, locationNumber: '412 室', locationType: 'ROOM', enabled: true },
  { locationId: 'c1000000-0000-4000-8000-000000000102', buildingId: buildings[0].buildingId, locationNumber: '305 室', locationType: 'ROOM', enabled: true },
  { locationId: 'c1000000-0000-4000-8000-000000000103', buildingId: buildings[0].buildingId, locationNumber: '3 层公共卫生间', locationType: 'PUBLIC_AREA', enabled: true },
  { locationId: 'c1000000-0000-4000-8000-000000000104', buildingId: buildings[0].buildingId, locationNumber: '1 层洗衣房', locationType: 'PUBLIC_AREA', enabled: true },
  { locationId: 'c1000000-0000-4000-8000-000000000201', buildingId: buildings[1].buildingId, locationNumber: '208 室', locationType: 'ROOM', enabled: true },
  { locationId: 'c1000000-0000-4000-8000-000000000202', buildingId: buildings[1].buildingId, locationNumber: '2 层走廊', locationType: 'PUBLIC_AREA', enabled: true },
  { locationId: 'c1000000-0000-4000-8000-000000000301', buildingId: buildings[2].buildingId, locationNumber: '116 室', locationType: 'ROOM', enabled: true },
  { locationId: 'c1000000-0000-4000-8000-000000000302', buildingId: buildings[2].buildingId, locationNumber: '1 层公共浴室', locationType: 'PUBLIC_AREA', enabled: true },
  { locationId: 'c1000000-0000-4000-8000-000000000105', buildingId: buildings[0].buildingId, locationNumber: '原 4 层储物间', locationType: 'PUBLIC_AREA', enabled: false },
]

const categories = ['水电', '门窗', '家具', '空调', '网络', '其他']

const buildingNameOf = (buildingId: string) => buildings.find((b) => b.buildingId === buildingId)?.name ?? '未知楼栋'
const locationOf = (locationId: string) => locationRows.find((l) => l.locationId === locationId)

function hoursAgo(hours: number): string {
  return new Date(Date.now() - hours * 3600 * 1000).toISOString()
}

function daysFromNow(days: number, hour: number, minute = 0): string {
  const date = new Date()
  date.setDate(date.getDate() + days)
  date.setHours(hour, minute, 0, 0)
  return date.toISOString()
}

function svgPhoto(label: string, from: string, to: string): string {
  const svg = `<svg xmlns="http://www.w3.org/2000/svg" width="640" height="420"><defs><linearGradient id="g" x1="0" y1="0" x2="1" y2="1"><stop offset="0" stop-color="${from}"/><stop offset="1" stop-color="${to}"/></linearGradient></defs><rect width="640" height="420" fill="url(#g)"/><circle cx="520" cy="80" r="60" fill="rgba(255,255,255,0.22)"/><text x="40" y="360" font-family="sans-serif" font-size="34" fill="rgba(255,255,255,0.92)">${label}</text></svg>`
  return `data:image/svg+xml;utf8,${encodeURIComponent(svg)}`
}

interface MockOrder {
  orderNo: string
  status: WorkOrderStatus
  createdAt: string
  updatedAt: string
  version: number
  roundNo: number
  buildingName: string
  locationNumber: string
  locationType: 'ROOM' | 'PUBLIC_AREA'
  category: string | null
  description: string
  requestedInformation: string | null
  originalOrderNo: string | null
  mainOrderNo: string | null
  sharedStatus: WorkOrderStatus | null
  externalRepair: boolean
  nextStep: string
  visit: VisitWindow | null
  acceptanceOverdue: boolean
  canAccept: boolean
  timeline: TimelineEntry[]
  attachments: AttachmentSummary[]
  rating: RatingResponse | null
  /** 关联报修人（重复单）只看到共享进度。 */
  sharedOnly: boolean
  /** 每轮维修结果，键为轮次。 */
  roundResults: Record<number, RepairResultResponse>
}

const mockAttachmentUrls = new Map<string, string>()
const uploadRefs = new Map<string, { purpose: AttachmentPurpose; url: string; mediaType: 'image/jpeg' | 'image/png'; byteCount: number }>()

function seedAttachment(id: string, purpose: AttachmentPurpose, url: string): AttachmentSummary {
  mockAttachmentUrls.set(id, url)
  return {
    attachmentId: id,
    purpose,
    visibility: purpose === 'RESULT_PHOTO' ? 'SHARED' : 'PRIVATE',
    mediaType: 'image/jpeg',
    byteCount: 184320,
  }
}

const faultPhoto1 = seedAttachment(
  'd1000000-0000-4000-8000-000000000001',
  'FAULT_PHOTO',
  svgPhoto('水槽下方漏水', '#5b8def', '#7c6cf0'),
)
const faultPhoto2 = seedAttachment(
  'd1000000-0000-4000-8000-000000000002',
  'FAULT_PHOTO',
  svgPhoto('阀门接口', '#3aa6c9', '#4f6fd8'),
)
const resultPhoto1 = seedAttachment(
  'd1000000-0000-4000-8000-000000000003',
  'RESULT_PHOTO',
  svgPhoto('已更换软管', '#2fbf8f', '#3d8fd6'),
)

function timelineEntry(
  roundNo: number,
  recordedAt: string,
  operationType: string,
  nextStatus: WorkOrderStatus,
  extra: Partial<TimelineEntry> = {},
): TimelineEntry {
  return {
    roundNo,
    recordedAt,
    operationType,
    previousStatus: null,
    nextStatus,
    publicProgress: null,
    nextStep: null,
    obstructionReason: null,
    previousContent: null,
    nextContent: null,
    internalNotes: null,
    result: null,
    ...extra,
  }
}

function makeOrder(base: Partial<MockOrder> & Pick<MockOrder, 'orderNo' | 'status' | 'buildingName' | 'locationNumber' | 'locationType' | 'description' | 'category' | 'createdAt' | 'updatedAt'>): MockOrder {
  return {
    version: 1,
    roundNo: 1,
    requestedInformation: null,
    originalOrderNo: null,
    mainOrderNo: null,
    sharedStatus: null,
    externalRepair: false,
    nextStep: '等待宿舍管理员受理',
    visit: null,
    acceptanceOverdue: false,
    canAccept: false,
    timeline: [],
    attachments: [],
    rating: null,
    sharedOnly: false,
    roundResults: {},
    ...base,
  }
}

let orders: MockOrder[] = [
  makeOrder({
    orderNo: 'WO-2026-0101',
    status: 'PENDING_SUPPLEMENT',
    buildingName: '东区学生公寓 3 栋',
    locationNumber: '412 室',
    locationType: 'ROOM',
    category: '水电',
    description: '水槽下面漏水，用的时候会滴到柜子里。',
    createdAt: hoursAgo(26),
    updatedAt: hoursAgo(20),
    version: 2,
    requestedInformation: '请补充漏水的位置（水槽下水管还是角阀）以及是否影响楼下。',
    nextStep: '请补充宿管要求的信息后重新提交',
    timeline: [
      timelineEntry(1, hoursAgo(26), 'CREATE', 'PENDING_INTAKE', { publicProgress: '报修已提交' }),
      timelineEntry(1, hoursAgo(20), 'REQUEST_SUPPLEMENT', 'PENDING_SUPPLEMENT', {
        publicProgress: '请补充漏水的位置（水槽下水管还是角阀）以及是否影响楼下。',
      }),
    ],
    attachments: [faultPhoto1],
  }),
  makeOrder({
    orderNo: 'WO-2026-0102',
    status: 'SCHEDULED',
    buildingName: '东区学生公寓 3 栋',
    locationNumber: '412 室',
    locationType: 'ROOM',
    category: '门窗',
    description: '卫生间门把手松动，开门时晃动明显。',
    createdAt: hoursAgo(30),
    updatedAt: hoursAgo(3),
    version: 3,
    nextStep: '等待维修人员上门',
    visit: { startAt: daysFromNow(1, 14), endAt: daysFromNow(1, 16), attendanceRequirement: '需要有人在寝室开门' },
    timeline: [
      timelineEntry(1, hoursAgo(30), 'CREATE', 'PENDING_INTAKE'),
      timelineEntry(1, hoursAgo(28), 'ACCEPT_INTAKE', 'INTAKE_ACCEPTED'),
      timelineEntry(1, hoursAgo(3), 'DISPATCH', 'SCHEDULED', { publicProgress: '已安排维修人员上门' }),
    ],
  }),
  makeOrder({
    orderNo: 'WO-2026-0103',
    status: 'IN_REPAIR',
    buildingName: '东区学生公寓 5 栋',
    locationNumber: '208 室',
    locationType: 'ROOM',
    category: '水电',
    description: '房间灯不亮，换了灯泡还是不亮。',
    createdAt: hoursAgo(50),
    updatedAt: hoursAgo(1),
    version: 4,
    nextStep: '维修人员正在处理，请保持电话畅通',
    visit: { startAt: daysFromNow(0, 9), endAt: daysFromNow(0, 11), attendanceRequirement: '需要有人在寝室开门' },
    timeline: [
      timelineEntry(1, hoursAgo(50), 'CREATE', 'PENDING_INTAKE'),
      timelineEntry(1, hoursAgo(46), 'ACCEPT_INTAKE', 'INTAKE_ACCEPTED'),
      timelineEntry(1, hoursAgo(20), 'DISPATCH', 'SCHEDULED'),
      timelineEntry(1, hoursAgo(6), 'CLAIM', 'IN_REPAIR', { publicProgress: '维修人员已接单，准备上门' }),
      timelineEntry(1, hoursAgo(1), 'REPORT_PROGRESS', 'IN_REPAIR', { publicProgress: '已到场检查，怀疑是开关面板接触不良' }),
    ],
  }),
  makeOrder({
    orderNo: 'WO-2026-0104',
    status: 'TRANSFERRED',
    buildingName: '东区学生公寓 3 栋',
    locationNumber: '3 层公共卫生间',
    locationType: 'PUBLIC_AREA',
    category: '水电',
    description: '冲水阀一直流水，关不上。',
    createdAt: hoursAgo(40),
    updatedAt: hoursAgo(4),
    version: 3,
    externalRepair: true,
    nextStep: '已转交总包，等待反馈上门时段',
    timeline: [
      timelineEntry(1, hoursAgo(40), 'CREATE', 'PENDING_INTAKE'),
      timelineEntry(1, hoursAgo(38), 'ACCEPT_INTAKE', 'INTAKE_ACCEPTED'),
      timelineEntry(1, hoursAgo(4), 'TRANSFER', 'TRANSFERRED', { publicProgress: '已转交总包处理' }),
    ],
  }),
  makeOrder({
    orderNo: 'WO-2026-0105',
    status: 'PENDING_ACCEPTANCE',
    buildingName: '东区学生公寓 3 栋',
    locationNumber: '412 室',
    locationType: 'ROOM',
    category: '水电',
    description: '水槽下水管漏水，橱柜里有积水。',
    createdAt: hoursAgo(70),
    updatedAt: hoursAgo(5),
    version: 6,
    canAccept: true,
    nextStep: '请查看维修结果并确认是否修好',
    visit: { startAt: daysFromNow(-1, 10), endAt: daysFromNow(-1, 12), attendanceRequirement: '需要有人在寝室开门' },
    timeline: [
      timelineEntry(1, hoursAgo(70), 'CREATE', 'PENDING_INTAKE'),
      timelineEntry(1, hoursAgo(68), 'ACCEPT_INTAKE', 'INTAKE_ACCEPTED'),
      timelineEntry(1, hoursAgo(60), 'DISPATCH', 'SCHEDULED'),
      timelineEntry(1, hoursAgo(55), 'CLAIM', 'IN_REPAIR'),
      timelineEntry(1, hoursAgo(5), 'COMPLETE', 'PENDING_ACCEPTANCE', {
        result: '已更换下水软管和密封圈，放水测试 10 分钟无渗漏。',
      }),
    ],
    attachments: [faultPhoto1, faultPhoto2],
    roundResults: {
      1: {
        orderNo: 'WO-2026-0105',
        roundNo: 1,
        repairResult: '已更换下水软管和密封圈，放水测试 10 分钟无渗漏。',
        completedAt: hoursAgo(5),
        photos: [resultPhoto1],
      },
    },
  }),
  makeOrder({
    orderNo: 'WO-2026-0106',
    status: 'CLOSED',
    buildingName: '西区学生公寓 1 栋',
    locationNumber: '116 室',
    locationType: 'ROOM',
    category: '家具',
    description: '床梯松动，踩上去会晃。',
    createdAt: hoursAgo(120),
    updatedAt: hoursAgo(8),
    version: 12,
    roundNo: 2,
    nextStep: '工单已关闭',
    timeline: [
      timelineEntry(1, hoursAgo(120), 'CREATE', 'PENDING_INTAKE'),
      timelineEntry(1, hoursAgo(110), 'ACCEPT_INTAKE', 'INTAKE_ACCEPTED'),
      timelineEntry(1, hoursAgo(100), 'DISPATCH', 'SCHEDULED'),
      timelineEntry(1, hoursAgo(90), 'COMPLETE', 'PENDING_ACCEPTANCE', { result: '已拧紧床梯螺丝。' }),
      timelineEntry(1, hoursAgo(40), 'REPORT_NOT_FIXED', 'PENDING_REWORK', { publicProgress: '床梯仍然晃动，螺丝拧不紧。' }),
      timelineEntry(2, hoursAgo(36), 'CREATE', 'PENDING_REWORK', { publicProgress: '已进入第 2 轮维修' }),
      timelineEntry(2, hoursAgo(30), 'DISPATCH', 'SCHEDULED'),
      timelineEntry(2, hoursAgo(20), 'COMPLETE', 'PENDING_ACCEPTANCE', { result: '已更换床梯固定支架并加固螺丝。' }),
      timelineEntry(2, hoursAgo(8), 'CONFIRM_FIXED', 'CLOSED'),
    ],
    roundResults: {
      1: { orderNo: 'WO-2026-0106', roundNo: 1, repairResult: '已拧紧床梯螺丝。', completedAt: hoursAgo(90), photos: [] },
      2: {
        orderNo: 'WO-2026-0106',
        roundNo: 2,
        repairResult: '已更换床梯固定支架并加固螺丝。',
        completedAt: hoursAgo(20),
        photos: [resultPhoto1],
      },
    },
  }),
  makeOrder({
    orderNo: 'WO-2026-0107',
    status: 'CLOSED',
    buildingName: '东区学生公寓 5 栋',
    locationNumber: '208 室',
    locationType: 'ROOM',
    category: '门窗',
    description: '宿舍门锁卡涩，钥匙转不动。',
    createdAt: hoursAgo(160),
    updatedAt: hoursAgo(40),
    version: 10,
    nextStep: '工单已关闭',
    timeline: [
      timelineEntry(1, hoursAgo(160), 'CREATE', 'PENDING_INTAKE'),
      timelineEntry(1, hoursAgo(150), 'ACCEPT_INTAKE', 'INTAKE_ACCEPTED'),
      timelineEntry(1, hoursAgo(140), 'DISPATCH', 'SCHEDULED'),
      timelineEntry(1, hoursAgo(130), 'COMPLETE', 'PENDING_ACCEPTANCE', { result: '已更换锁芯并加润滑油。' }),
      timelineEntry(1, hoursAgo(40), 'CONFIRM_FIXED', 'CLOSED'),
    ],
    roundResults: {
      1: { orderNo: 'WO-2026-0107', roundNo: 1, repairResult: '已更换锁芯并加润滑油。', completedAt: hoursAgo(130), photos: [] },
    },
  }),
  makeOrder({
    orderNo: 'WO-2026-0108',
    status: 'CLOSED',
    buildingName: '东区学生公寓 3 栋',
    locationNumber: '305 室',
    locationType: 'ROOM',
    category: '水电',
    description: '淋浴花洒接口渗水。',
    createdAt: hoursAgo(240),
    updatedAt: hoursAgo(100),
    version: 9,
    nextStep: '工单已关闭',
    timeline: [
      timelineEntry(1, hoursAgo(240), 'CREATE', 'PENDING_INTAKE'),
      timelineEntry(1, hoursAgo(230), 'ACCEPT_INTAKE', 'INTAKE_ACCEPTED'),
      timelineEntry(1, hoursAgo(200), 'DISPATCH', 'SCHEDULED'),
      timelineEntry(1, hoursAgo(150), 'COMPLETE', 'PENDING_ACCEPTANCE', { result: '已更换花洒软管。' }),
      timelineEntry(1, hoursAgo(100), 'CONFIRM_FIXED', 'CLOSED'),
    ],
    rating: {
      orderNo: 'WO-2026-0108',
      score: 4,
      comment: '师傅来得快，修完还帮忙擦了地。',
      submittedAt: hoursAgo(99),
    },
    roundResults: {
      1: { orderNo: 'WO-2026-0108', roundNo: 1, repairResult: '已更换花洒软管。', completedAt: hoursAgo(150), photos: [] },
    },
  }),
  makeOrder({
    orderNo: 'WO-2026-0109',
    status: 'PENDING_ACCEPTANCE',
    buildingName: '东区学生公寓 3 栋',
    locationNumber: '1 层洗衣房',
    locationType: 'PUBLIC_AREA',
    category: '水电',
    description: '洗衣机排水口堵塞，地面有积水。',
    createdAt: hoursAgo(30),
    updatedAt: hoursAgo(2),
    version: 5,
    canAccept: true,
    nextStep: '请查看维修结果并确认是否修好',
    visit: { startAt: daysFromNow(-1, 9), endAt: daysFromNow(-1, 11), attendanceRequirement: '无需在场' },
    timeline: [
      timelineEntry(1, hoursAgo(30), 'CREATE', 'PENDING_INTAKE'),
      timelineEntry(1, hoursAgo(28), 'ACCEPT_INTAKE', 'INTAKE_ACCEPTED'),
      timelineEntry(1, hoursAgo(24), 'DISPATCH', 'SCHEDULED'),
      timelineEntry(1, hoursAgo(22), 'CLAIM', 'IN_REPAIR'),
      timelineEntry(1, hoursAgo(2), 'COMPLETE', 'PENDING_ACCEPTANCE', {
        result: '已疏通洗衣机排水口并清理积水。',
      }),
    ],
    roundResults: {
      1: {
        orderNo: 'WO-2026-0109',
        roundNo: 1,
        repairResult: '已疏通洗衣机排水口并清理积水。',
        completedAt: hoursAgo(2),
        photos: [resultPhoto1],
      },
    },
  }),
  makeOrder({
    orderNo: 'WO-2026-0110',
    status: 'LINKED',
    buildingName: '东区学生公寓 3 栋',
    locationNumber: '1 层洗衣房',
    locationType: 'PUBLIC_AREA',
    category: '水电',
    description: '洗衣房地面都是水，好像排水堵了。',
    createdAt: hoursAgo(1),
    updatedAt: hoursAgo(1),
    version: 2,
    mainOrderNo: 'WO-2026-0109',
    sharedStatus: 'PENDING_ACCEPTANCE',
    sharedOnly: true,
    nextStep: '已关联至主工单 WO-2026-0109，按主工单进度处理',
    timeline: [timelineEntry(1, hoursAgo(1), 'LINK_DUPLICATE', 'LINKED', { publicProgress: '已关联至主工单 WO-2026-0109' })],
  }),
]

const submissionResults = new Map<string, WorkOrderChange>()

let orderSequence = 120
function nextOrderNo(): string {
  orderSequence += 1
  return `WO-2026-${String(orderSequence).padStart(4, '0')}`
}

function delay<T>(value: T, ms = 220): Promise<T> {
  return new Promise((resolve) => setTimeout(() => resolve(value), ms))
}

function fail(status: number, code: string, message: string, fieldErrors: { field: string; message: string }[] = []): never {
  throw new ApiFailure(status, code, message, fieldErrors)
}

function currentSession(): SessionResponse | null {
  try {
    const raw = sessionStorage.getItem(SESSION_KEY)
    return raw ? (JSON.parse(raw) as SessionResponse) : null
  } catch {
    return null
  }
}

function requireSession(): SessionResponse {
  const session = currentSession()
  if (!session) fail(401, 'UNAUTHENTICATED', '请先登录')
  return session
}

function requireStudent(): void {
  if (requireSession().role !== 'STUDENT') fail(403, 'FORBIDDEN', '仅学生账号可执行该操作')
}

function findOrder(orderNo: string): MockOrder {
  const order = orders.find((item) => item.orderNo === orderNo)
  if (!order) fail(404, 'RESOURCE_NOT_FOUND', '工单不存在')
  return order
}

function touch(order: MockOrder, status: WorkOrderStatus, nextStep: string): WorkOrderChange {
  order.status = status
  order.version += 1
  order.updatedAt = new Date().toISOString()
  order.nextStep = nextStep
  return {
    orderNo: order.orderNo,
    roundNo: order.roundNo,
    status: order.status,
    version: order.version,
    updatedAt: order.updatedAt,
    nextStep: order.nextStep,
  }
}

function checkVersion(order: MockOrder, expectedVersion: number): void {
  if (order.version !== expectedVersion) fail(409, 'VERSION_CONFLICT', '工单已更新，请刷新后重试')
}

function toListItem(order: MockOrder) {
  return {
    orderNo: order.orderNo,
    status: order.status,
    updatedAt: order.updatedAt,
    location: {
      buildingName: order.buildingName,
      locationNumber: order.locationNumber,
      locationType: order.locationType,
    },
    acceptanceOverdue: order.acceptanceOverdue,
    sharedStatus: order.sharedStatus,
  }
}

function responsibleRoleOf(order: MockOrder): WorkOrderDetail['responsibleRole'] {
  switch (order.status) {
    case 'PENDING_SUPPLEMENT':
    case 'PENDING_ACCEPTANCE':
      return 'STUDENT'
    case 'SCHEDULED':
    case 'IN_REPAIR':
      return 'REPAIR_WORKER'
    case 'PENDING_INTAKE':
    case 'INTAKE_ACCEPTED':
    case 'TRANSFERRED':
    case 'PENDING_REWORK':
      return 'DORM_ADMIN'
    default:
      return null
  }
}

function toDetail(order: MockOrder): WorkOrderDetail {
  const shared = order.sharedOnly
  // 关联报修人查看主工单的共享进度：时间线、时段与附件都取自主工单
  const main = shared && order.mainOrderNo ? orders.find((item) => item.orderNo === order.mainOrderNo) ?? null : null
  const progressSource = main ?? order
  return {
    orderNo: order.orderNo,
    status: order.status,
    updatedAt: order.updatedAt,
    createdAt: order.createdAt,
    location: {
      buildingName: order.buildingName,
      locationNumber: order.locationNumber,
      locationType: order.locationType,
    },
    visibility: shared ? 'SHARED' : 'REPORTER',
    roundNo: shared ? progressSource.roundNo : order.roundNo,
    version: shared ? null : order.version,
    reporterId: null,
    recordedBy: null,
    source: shared ? null : 'SELF_SERVICE',
    category: shared ? null : order.category,
    description: shared ? null : order.description,
    requestedInformation: shared ? null : order.requestedInformation,
    originalOrderNo: shared ? null : order.originalOrderNo,
    mainOrderNo: order.mainOrderNo,
    sharedStatus: order.sharedStatus,
    responsibleRole: shared ? null : responsibleRoleOf(order),
    dispatchPath: shared ? null : order.externalRepair ? 'EXTERNAL' : order.visit ? 'INTERNAL' : null,
    externalRepair: progressSource.externalRepair,
    nextStep: shared ? progressSource.nextStep : order.nextStep,
    visit: shared ? progressSource.visit : order.visit,
    acceptanceOverdue: shared ? progressSource.acceptanceOverdue : order.acceptanceOverdue,
    canAccept: !shared && order.canAccept && order.status === 'PENDING_ACCEPTANCE',
    timeline: shared
      ? progressSource.timeline.filter((entry) => entry.publicProgress || entry.result)
      : order.timeline,
    attachments: shared
      ? progressSource.attachments.filter((a) => a.visibility === 'SHARED')
      : order.attachments,
    rating: shared ? null : order.rating,
  }
}

function toLocationOption(row: (typeof locationRows)[number]): LocationOption {
  return { ...row, buildingName: buildingNameOf(row.buildingId) }
}

export const mockStudentApi = {
  async login(payload: LoginRequest): Promise<SessionResponse> {
    const account = accounts.find(
      (item) => item.loginId === payload.loginId.trim() && item.password === payload.password,
    )
    if (!account) fail(401, 'UNAUTHENTICATED', '登录失败，请检查账号和密码')
    const session: SessionResponse = { accountId: account.accountId, role: account.role }
    sessionStorage.setItem(SESSION_KEY, JSON.stringify(session))
    return delay(session)
  },

  async getSession(): Promise<SessionResponse> {
    const session = currentSession()
    if (!session) fail(401, 'UNAUTHENTICATED', '未登录')
    return delay(session, 80)
  },

  async logout(): Promise<void> {
    sessionStorage.removeItem(SESSION_KEY)
    return delay(undefined, 80)
  },

  async getRepairOptions(): Promise<StudentRepairOptions> {
    requireSession()
    return delay({
      locations: locationRows.filter((row) => row.enabled).map(toLocationOption),
      categories: [...categories],
      emergencyContact: '楼栋值班室 8888（停水停电等紧急情况请先电话联系）',
    })
  },

  async createWorkOrder(payload: CreateWorkOrderRequest): Promise<WorkOrderChange> {
    requireStudent()
    const existing = submissionResults.get(payload.submissionKey)
    if (existing) return delay(existing)

    const fieldErrors: { field: string; message: string }[] = []
    const location = locationOf(payload.locationId)
    if (!location || !location.enabled) fieldErrors.push({ field: 'locationId', message: '请选择可报修的地点' })
    if (!payload.category || !categories.includes(payload.category)) {
      fieldErrors.push({ field: 'category', message: '请选择故障类别' })
    }
    if (!payload.description || !payload.description.trim()) {
      fieldErrors.push({ field: 'description', message: '请填写故障描述' })
    }
    let originalOrder: MockOrder | null = null
    if (payload.originalOrderNo) {
      const original = orders.find((item) => item.orderNo === payload.originalOrderNo)
      if (!original || original.status !== 'CLOSED' || original.sharedOnly) {
        fieldErrors.push({ field: 'originalOrderNo', message: '只能对本人已关闭的工单发起复发报修' })
      } else {
        originalOrder = original
      }
    }
    if (fieldErrors.length) fail(400, 'VALIDATION_ERROR', '请检查填写内容', fieldErrors)

    const now = new Date().toISOString()
    const orderNo = nextOrderNo()
    const attachments: AttachmentSummary[] = []
    for (const ref of payload.photoRefs ?? []) {
      const upload = uploadRefs.get(ref)
      if (!upload || upload.purpose !== 'FAULT_PHOTO') {
        fail(400, 'VALIDATION_ERROR', '照片引用无效', [{ field: 'photoRefs', message: '照片引用无效' }])
      }
      const id = `d1000000-0000-4000-8000-${String(Math.random()).slice(2, 14).padEnd(12, '0')}`
      mockAttachmentUrls.set(id, upload.url)
      attachments.push({
        attachmentId: id,
        purpose: 'FAULT_PHOTO',
        visibility: 'PRIVATE',
        mediaType: upload.mediaType,
        byteCount: upload.byteCount,
      })
      uploadRefs.delete(ref)
    }

    const description = payload.description.trim()
    const order = makeOrder({
      orderNo,
      status: 'PENDING_INTAKE',
      buildingName: location ? buildingNameOf(location.buildingId) : '未知楼栋',
      locationNumber: location?.locationNumber ?? '',
      locationType: location?.locationType ?? 'ROOM',
      category: payload.category,
      description,
      createdAt: now,
      updatedAt: now,
      version: 0,
      originalOrderNo: originalOrder ? originalOrder.orderNo : null,
      nextStep: '报修已提交，等待宿舍管理员受理',
      timeline: [
        timelineEntry(
          1,
          now,
          'CREATE',
          'PENDING_INTAKE',
          originalOrder ? { publicProgress: `故障复发，关联原工单 ${originalOrder.orderNo}` } : { publicProgress: '报修已提交' },
        ),
      ],
      attachments,
    })
    orders = [order, ...orders]
    const change: WorkOrderChange = {
      orderNo,
      roundNo: 1,
      status: 'PENDING_INTAKE',
      version: 0,
      updatedAt: now,
      nextStep: order.nextStep,
    }
    submissionResults.set(payload.submissionKey, change)
    return delay(change)
  },

  async listWorkOrders(query: ListWorkOrdersQuery): Promise<WorkOrderPage> {
    requireSession()
    const page = query.page ?? 1
    const size = query.size ?? 20
    const sorted = [...orders].sort((a, b) => b.updatedAt.localeCompare(a.updatedAt))
    return delay({
      items: sorted.slice((page - 1) * size, page * size).map(toListItem),
      page,
      size,
      total: sorted.length,
    })
  },

  async getWorkOrder(orderNo: string): Promise<WorkOrderDetail> {
    requireSession()
    return delay(toDetail(findOrder(orderNo)))
  },

  async submitSupplement(orderNo: string, payload: SubmitSupplementRequest): Promise<WorkOrderChange> {
    requireStudent()
    const order = findOrder(orderNo)
    if (order.sharedOnly) fail(403, 'FORBIDDEN', '关联报修人不能补充信息')
    if (!payload.supplementalInformation || !payload.supplementalInformation.trim()) {
      fail(400, 'VALIDATION_ERROR', '请填写补充信息', [{ field: 'supplementalInformation', message: '请填写补充信息' }])
    }
    checkVersion(order, payload.expectedVersion)
    if (order.status !== 'PENDING_SUPPLEMENT') fail(409, 'INVALID_STATE', '工单状态已变化，请刷新后查看')
    const now = new Date().toISOString()
    const text = payload.supplementalInformation.trim()
    order.timeline.push(
      timelineEntry(order.roundNo, now, 'SUPPLEMENT', 'PENDING_INTAKE', {
        previousStatus: 'PENDING_SUPPLEMENT',
        publicProgress: text,
      }),
    )
    order.requestedInformation = null
    return delay(touch(order, 'PENDING_INTAKE', '已补充信息，等待宿舍管理员受理'))
  },

  async submitAcceptance(orderNo: string, roundNo: number, payload: AcceptanceRequest): Promise<WorkOrderChange> {
    requireStudent()
    const order = findOrder(orderNo)
    if (order.sharedOnly || !order.canAccept) fail(403, 'FORBIDDEN', '仅主工单报修人可验收')
    checkVersion(order, payload.expectedVersion)
    if (order.status !== 'PENDING_ACCEPTANCE') fail(409, 'INVALID_STATE', '工单状态已变化，请刷新后查看')
    if (order.roundNo !== roundNo) fail(409, 'ROUND_CONFLICT', '工单轮次已变化，请刷新后重试')
    const now = new Date().toISOString()
    if (payload.outcome === 'FIXED') {
      order.canAccept = false
      order.timeline.push(
        timelineEntry(roundNo, now, 'CONFIRM_FIXED', 'CLOSED', {
          previousStatus: 'PENDING_ACCEPTANCE',
          publicProgress: '报修人确认已修好',
        }),
      )
      return delay(touch(order, 'CLOSED', '工单已关闭，可对本次维修进行评价'))
    }
    if (!payload.reason || !payload.reason.trim()) {
      fail(400, 'VALIDATION_ERROR', '请填写未修好的原因', [{ field: 'reason', message: '请填写未修好的原因' }])
    }
    order.canAccept = false
    order.timeline.push(
      timelineEntry(roundNo, now, 'REPORT_NOT_FIXED', 'PENDING_REWORK', {
        previousStatus: 'PENDING_ACCEPTANCE',
        publicProgress: payload.reason.trim(),
      }),
    )
    order.roundNo = roundNo + 1
    order.timeline.push(timelineEntry(order.roundNo, now, 'CREATE', 'PENDING_REWORK', { publicProgress: `已进入第 ${order.roundNo} 轮维修` }))
    return delay(touch(order, 'PENDING_REWORK', `已进入第 ${order.roundNo} 轮，等待宿管安排维修`))
  },

  async getRepairResult(orderNo: string, roundNo: number): Promise<RepairResultResponse> {
    requireSession()
    const order = findOrder(orderNo)
    // 关联报修人按主工单号读取公开结果与共享照片
    const target = order.sharedOnly && order.mainOrderNo ? findOrder(order.mainOrderNo) : order
    const result = target.roundResults[roundNo]
    if (!result) fail(404, 'RESOURCE_NOT_FOUND', '该轮暂无维修结果')
    if (target !== order) {
      return delay({ ...result, photos: result.photos.filter((photo) => photo.visibility === 'SHARED') })
    }
    return delay(result)
  },

  async submitRating(orderNo: string, payload: CreateRatingRequest): Promise<RatingResponse> {
    requireStudent()
    const order = findOrder(orderNo)
    if (order.sharedOnly) fail(403, 'FORBIDDEN', '仅报修人可评价')
    checkVersion(order, payload.expectedVersion)
    if (order.status !== 'CLOSED') fail(409, 'INVALID_STATE', '确认修好后才能评价')
    if (order.rating) fail(409, 'ALREADY_RATED', '该工单已评价')
    if (!Number.isInteger(payload.score) || payload.score < 1 || payload.score > 5) {
      fail(400, 'VALIDATION_ERROR', '评分需为 1–5 星', [{ field: 'score', message: '评分需为 1–5 星' }])
    }
    const rating: RatingResponse = {
      orderNo,
      score: payload.score,
      comment: payload.comment?.trim() ? payload.comment.trim() : null,
      submittedAt: new Date().toISOString(),
    }
    order.rating = rating
    order.version += 1
    order.updatedAt = rating.submittedAt
    return delay(rating)
  },

  async uploadAttachment(file: File, purpose: AttachmentPurpose): Promise<AttachmentUploadResponse> {
    requireSession()
    if (!['image/jpeg', 'image/png'].includes(file.type)) {
      fail(415, 'UNSUPPORTED_MEDIA_TYPE', '仅支持 JPG 或 PNG 图片')
    }
    if (file.size <= 0) fail(400, 'VALIDATION_ERROR', '图片为空', [{ field: 'file', message: '图片为空' }])
    if (file.size > MAX_PHOTO_BYTES) fail(413, 'PAYLOAD_TOO_LARGE', '单张照片不能超过 5 MiB')
    const uploadRef = `mock-ref-${Date.now()}-${Math.random().toString(36).slice(2, 8)}`
    uploadRefs.set(uploadRef, {
      purpose,
      url: URL.createObjectURL(file),
      mediaType: file.type as 'image/jpeg' | 'image/png',
      byteCount: file.size,
    })
    return delay({ uploadRef, purpose, mediaType: file.type as 'image/jpeg' | 'image/png', byteCount: file.size }, 300)
  },

  /** 仅 Mock 使用：按附件 ID 取得预览地址。 */
  resolveAttachmentUrl(attachmentId: string): string {
    return mockAttachmentUrls.get(attachmentId) ?? svgPhoto('照片', '#94a3b8', '#64748b')
  },
}
