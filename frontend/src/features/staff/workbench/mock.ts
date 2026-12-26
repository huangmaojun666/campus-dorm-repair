import type {
  AdjustVisitRequest,
  AttachmentPurpose,
  AttachmentSummary,
  AttachmentUploadResponse,
  BuildingOption,
  CreateLocationRequest,
  EditLocationRequest,
  CompletionRequest,
  DispatchRequest,
  ExternalScheduleRequest,
  ExternalTransferRequest,
  LinkDuplicateRequest,
  ObstructionRequest,
  ProgressRequest,
  ReassignmentRequest,
  RecordWorkOrderRequest,
  RequestSupplementRequest,
  RepairOptions,
  RepairResultResponse,
  RepairTaskPage,
  WorkOrderChange,
  WorkOrderDetail,
  WorkOrderPage,
} from './api'
import type { ListWorkOrdersQuery } from './api'
import type {
  AccountOption,
  DispatchPath,
  LocationResponse,
  LocationType,
  WorkOrderSource,
  WorkOrderStatus,
} from './types'
import { MAX_PHOTO_BYTES } from './types'

/**
 * 工作台 Mock 数据与接口替身。
 * 后端接口尚未实现时，页面通过 `USE_MOCK` 走这里，保持与 OpenAPI 契约一致的返回结构。
 */
export const USE_MOCK = true

const buildings: BuildingOption[] = [
  { buildingId: 'b1000000-0000-4000-8000-000000000001', name: 'A 栋' },
  { buildingId: 'b1000000-0000-4000-8000-000000000002', name: 'B 栋' },
]

const locations: Record<string, LocationResponse[]> = {
  [buildings[0].buildingId]: [
    { locationId: 'c1000000-0000-4000-8000-000000000101', buildingId: buildings[0].buildingId, locationNumber: '702', locationType: 'ROOM', enabled: true },
    { locationId: 'c1000000-0000-4000-8000-000000000102', buildingId: buildings[0].buildingId, locationNumber: '703', locationType: 'ROOM', enabled: true },
    { locationId: 'c1000000-0000-4000-8000-000000000103', buildingId: buildings[0].buildingId, locationNumber: '1 层公共卫生间', locationType: 'PUBLIC_AREA', enabled: true },
    { locationId: 'c1000000-0000-4000-8000-000000000104', buildingId: buildings[0].buildingId, locationNumber: '3 层走廊灯', locationType: 'PUBLIC_AREA', enabled: false },
  ],
  [buildings[1].buildingId]: [
    { locationId: 'c1000000-0000-4000-8000-000000000201', buildingId: buildings[1].buildingId, locationNumber: '502', locationType: 'ROOM', enabled: true },
    { locationId: 'c1000000-0000-4000-8000-000000000202', buildingId: buildings[1].buildingId, locationNumber: '2 层洗衣房', locationType: 'PUBLIC_AREA', enabled: true },
  ],
}

const repairOptions: RepairOptions = {
  locations: [...locations[buildings[0].buildingId], ...locations[buildings[1].buildingId]],
  categories: ['水暖', '电路', '门锁', '家具', '其他'],
  emergencyContact: '楼栋值班室 8888（停水停电等紧急情况请先电话联系）',
}

const reporters: AccountOption[] = [
  { accountId: 'a1000000-0000-4000-8000-000000000001', loginId: '20240101 张三' },
  { accountId: 'a1000000-0000-4000-8000-000000000002', loginId: '20240102 李四' },
  { accountId: 'a1000000-0000-4000-8000-000000000003', loginId: '20240103 王五' },
]

const workers: AccountOption[] = [
  { accountId: 'a2000000-0000-4000-8000-000000000001', loginId: '维修组 陈师傅' },
  { accountId: 'a2000000-0000-4000-8000-000000000002', loginId: '维修组 赵师傅' },
]

interface MockOrder {
  orderNo: string
  roundNo: number
  version: number
  status: WorkOrderStatus
  updatedAt: string
  createdAt: string
  buildingName: string
  locationNumber: string
  locationType: 'ROOM' | 'PUBLIC_AREA'
  category: string | null
  description: string
  source: WorkOrderSource
  reporterId: string | null
  dispatchPath: DispatchPath | null
  visit: { startAt: string; endAt: string; attendanceRequirement: string } | null
  acceptanceOverdue: boolean
  nextStep: string
  roundResults?: Record<number, MockRoundResult>
  timeline: {
    roundNo: number
    recordedAt: string
    operationType: string
    nextStatus: WorkOrderStatus
    publicProgress: string | null
  }[]
}

interface MockRoundResult {
  repairResult: string
  completedAt: string
  photos: AttachmentSummary[]
}

function iso(hoursAgo: number): string {
  return new Date(Date.now() - hoursAgo * 3600 * 1000).toISOString()
}

function isoIn(days: number, hour: number): string {
  const date = new Date()
  date.setDate(date.getDate() + days)
  date.setHours(hour, 0, 0, 0)
  return date.toISOString()
}

let mockOrders: MockOrder[] = [
  {
    orderNo: 'WO-2026-0001',
    roundNo: 1,
    version: 0,
    status: 'PENDING_INTAKE',
    updatedAt: iso(2),
    createdAt: iso(2),
    buildingName: 'A 栋',
    locationNumber: '702',
    locationType: 'ROOM',
    category: '门锁',
    description: '卫生间门把手松动，开门时晃动明显，门还能正常上锁。',
    source: 'GROUP_CHAT',
    reporterId: reporters[0].accountId,
    dispatchPath: null,
    visit: null,
    acceptanceOverdue: false,
    nextStep: '核实报修内容后受理，或填写补充事项退回',
    timeline: [
      { roundNo: 1, recordedAt: iso(2), operationType: '创建', nextStatus: 'PENDING_INTAKE', publicProgress: null },
    ],
  },
  {
    orderNo: 'WO-2026-0002',
    roundNo: 1,
    version: 1,
    status: 'PENDING_SUPPLEMENT',
    updatedAt: iso(20),
    createdAt: iso(26),
    buildingName: 'A 栋',
    locationNumber: '703',
    locationType: 'ROOM',
    category: '水暖',
    description: '洗手台下面漏水。',
    source: 'OFFLINE',
    reporterId: reporters[1].accountId,
    dispatchPath: null,
    visit: null,
    acceptanceOverdue: false,
    nextStep: '等待报修人补充信息',
    timeline: [
      { roundNo: 1, recordedAt: iso(26), operationType: '创建', nextStatus: 'PENDING_INTAKE', publicProgress: null },
      { roundNo: 1, recordedAt: iso(20), operationType: '退回补充', nextStatus: 'PENDING_SUPPLEMENT', publicProgress: '请补充漏水位置和是否影响楼下' },
    ],
  },
  {
    orderNo: 'WO-2026-0003',
    roundNo: 1,
    version: 2,
    status: 'INTAKE_ACCEPTED',
    updatedAt: iso(5),
    createdAt: iso(30),
    buildingName: 'A 栋',
    locationNumber: '1 层公共卫生间',
    locationType: 'PUBLIC_AREA',
    category: '水暖',
    description: '公共卫生间冲水阀一直流水，关不上。',
    source: 'GROUP_CHAT',
    reporterId: reporters[2].accountId,
    dispatchPath: null,
    visit: null,
    acceptanceOverdue: false,
    nextStep: '站内派单或登记向总包转交',
    timeline: [
      { roundNo: 1, recordedAt: iso(30), operationType: '创建', nextStatus: 'PENDING_INTAKE', publicProgress: null },
      { roundNo: 1, recordedAt: iso(5), operationType: '受理', nextStatus: 'INTAKE_ACCEPTED', publicProgress: null },
    ],
  },
  {
    orderNo: 'WO-2026-0004',
    roundNo: 1,
    version: 3,
    status: 'TRANSFERRED',
    updatedAt: iso(4),
    createdAt: iso(40),
    buildingName: 'B 栋',
    locationNumber: '502',
    locationType: 'ROOM',
    category: '电路',
    description: '房间灯不亮，换了灯泡还是不行。',
    source: 'SELF_SERVICE',
    reporterId: reporters[0].accountId,
    dispatchPath: 'EXTERNAL',
    visit: null,
    acceptanceOverdue: false,
    nextStep: '等待总包反馈上门时段，学生端显示「待安排」',
    timeline: [
      { roundNo: 1, recordedAt: iso(40), operationType: '创建', nextStatus: 'PENDING_INTAKE', publicProgress: null },
      { roundNo: 1, recordedAt: iso(10), operationType: '受理', nextStatus: 'INTAKE_ACCEPTED', publicProgress: null },
      { roundNo: 1, recordedAt: iso(4), operationType: '外部转交', nextStatus: 'TRANSFERRED', publicProgress: null },
    ],
  },
  {
    orderNo: 'WO-2026-0005',
    roundNo: 1,
    version: 4,
    status: 'SCHEDULED',
    updatedAt: iso(3),
    createdAt: iso(50),
    buildingName: 'A 栋',
    locationNumber: '702',
    locationType: 'ROOM',
    category: '家具',
    description: '床梯松动，踩上去会晃。',
    source: 'GROUP_CHAT',
    reporterId: reporters[1].accountId,
    dispatchPath: 'INTERNAL',
    visit: { startAt: isoIn(1, 14), endAt: isoIn(1, 16), attendanceRequirement: '需要有人在寝室开门' },
    acceptanceOverdue: false,
    nextStep: '等待维修人员接单',
    timeline: [
      { roundNo: 1, recordedAt: iso(50), operationType: '创建', nextStatus: 'PENDING_INTAKE', publicProgress: null },
      { roundNo: 1, recordedAt: iso(20), operationType: '受理', nextStatus: 'INTAKE_ACCEPTED', publicProgress: null },
      { roundNo: 1, recordedAt: iso(3), operationType: '站内派单', nextStatus: 'SCHEDULED', publicProgress: null },
    ],
  },
  {
    orderNo: 'WO-2026-0006',
    roundNo: 1,
    version: 5,
    status: 'IN_REPAIR',
    updatedAt: iso(1),
    createdAt: iso(60),
    buildingName: 'B 栋',
    locationNumber: '2 层洗衣房',
    locationType: 'PUBLIC_AREA',
    category: '水暖',
    description: '洗衣机排水口堵塞，地面有积水。',
    source: 'GROUP_CHAT',
    reporterId: reporters[2].accountId,
    dispatchPath: 'INTERNAL',
    visit: { startAt: isoIn(0, 9), endAt: isoIn(0, 11), attendanceRequirement: '无需在场' },
    acceptanceOverdue: false,
    nextStep: '维修人员登记进展或提交完工结果',
    timeline: [
      { roundNo: 1, recordedAt: iso(60), operationType: '创建', nextStatus: 'PENDING_INTAKE', publicProgress: null },
      { roundNo: 1, recordedAt: iso(30), operationType: '受理', nextStatus: 'INTAKE_ACCEPTED', publicProgress: null },
      { roundNo: 1, recordedAt: iso(6), operationType: '站内派单', nextStatus: 'SCHEDULED', publicProgress: null },
      { roundNo: 1, recordedAt: iso(1), operationType: '接单', nextStatus: 'IN_REPAIR', publicProgress: null },
    ],
  },
  {
    orderNo: 'WO-2026-0007',
    roundNo: 1,
    version: 6,
    status: 'PENDING_ACCEPTANCE',
    updatedAt: iso(30),
    createdAt: iso(80),
    buildingName: 'A 栋',
    locationNumber: '703',
    locationType: 'ROOM',
    category: '门锁',
    description: '宿舍门锁卡涩，钥匙转不动。',
    source: 'SELF_SERVICE',
    reporterId: reporters[0].accountId,
    dispatchPath: 'INTERNAL',
    visit: { startAt: isoIn(-2, 10), endAt: isoIn(-2, 12), attendanceRequirement: '需要有人在寝室开门' },
    acceptanceOverdue: true,
    nextStep: '等待主工单报修人验收，已超时',
    timeline: [
      { roundNo: 1, recordedAt: iso(80), operationType: '创建', nextStatus: 'PENDING_INTAKE', publicProgress: null },
      { roundNo: 1, recordedAt: iso(70), operationType: '受理', nextStatus: 'INTAKE_ACCEPTED', publicProgress: null },
      { roundNo: 1, recordedAt: iso(60), operationType: '站内派单', nextStatus: 'SCHEDULED', publicProgress: null },
      { roundNo: 1, recordedAt: iso(55), operationType: '接单', nextStatus: 'IN_REPAIR', publicProgress: null },
      { roundNo: 1, recordedAt: iso(30), operationType: '完工', nextStatus: 'PENDING_ACCEPTANCE', publicProgress: '已更换锁芯并加油，钥匙可正常转动' },
    ],
  },
  {
    orderNo: 'WO-2026-0008',
    roundNo: 2,
    version: 8,
    status: 'PENDING_REWORK',
    updatedAt: iso(12),
    createdAt: iso(120),
    buildingName: 'A 栋',
    locationNumber: '702',
    locationType: 'ROOM',
    category: '水暖',
    description: '洗手台下面渗水。',
    source: 'GROUP_CHAT',
    reporterId: reporters[1].accountId,
    dispatchPath: 'INTERNAL',
    visit: null,
    acceptanceOverdue: false,
    nextStep: '等待下一轮站内派单或向总包转交',
    timeline: [
      { roundNo: 1, recordedAt: iso(120), operationType: '创建', nextStatus: 'PENDING_INTAKE', publicProgress: null },
      { roundNo: 1, recordedAt: iso(110), operationType: '受理', nextStatus: 'INTAKE_ACCEPTED', publicProgress: null },
      { roundNo: 1, recordedAt: iso(100), operationType: '站内派单', nextStatus: 'SCHEDULED', publicProgress: null },
      { roundNo: 1, recordedAt: iso(90), operationType: '完工', nextStatus: 'PENDING_ACCEPTANCE', publicProgress: '已更换软管' },
      { roundNo: 2, recordedAt: iso(12), operationType: '未修好返修', nextStatus: 'PENDING_REWORK', publicProgress: '接口处仍有渗水' },
    ],
  },
  {
    orderNo: 'WO-2026-0009',
    roundNo: 1,
    version: 9,
    status: 'CLOSED',
    updatedAt: iso(48),
    createdAt: iso(140),
    buildingName: 'B 栋',
    locationNumber: '502',
    locationType: 'ROOM',
    category: '家具',
    description: '衣柜门合页脱落。',
    source: 'OFFLINE',
    reporterId: reporters[2].accountId,
    dispatchPath: 'INTERNAL',
    visit: null,
    acceptanceOverdue: false,
    nextStep: '工单已关闭',
    timeline: [
      { roundNo: 1, recordedAt: iso(140), operationType: '创建', nextStatus: 'PENDING_INTAKE', publicProgress: null },
      { roundNo: 1, recordedAt: iso(130), operationType: '受理', nextStatus: 'INTAKE_ACCEPTED', publicProgress: null },
      { roundNo: 1, recordedAt: iso(120), operationType: '站内派单', nextStatus: 'SCHEDULED', publicProgress: null },
      { roundNo: 1, recordedAt: iso(110), operationType: '完工', nextStatus: 'PENDING_ACCEPTANCE', publicProgress: '已重新安装合页' },
      { roundNo: 1, recordedAt: iso(48), operationType: '确认修好', nextStatus: 'CLOSED', publicProgress: null },
    ],
  },
]

const mockRatings: Record<string, { orderNo: string; score: number; comment: string | null; submittedAt: string }> = {
  'WO-2026-0009': { orderNo: 'WO-2026-0009', score: 4, comment: '师傅态度不错，来得也快', submittedAt: iso(47) },
}

/** 完工照片：临时上传引用与已绑定的附件二进制，用于本地 Mock 演示。 */
const mockUploads = new Map<
  string,
  { file: File; purpose: AttachmentPurpose; mediaType: string; byteCount: number }
>()
const mockAttachmentBlobs = new Map<string, Blob>()

mockOrders.find((order) => order.orderNo === 'WO-2026-0007')!.roundResults = {
  1: {
    repairResult: '已更换锁芯并加油，钥匙可正常转动',
    completedAt: iso(30),
    photos: [],
  },
}

function findOrder(orderNo: string): MockOrder {
  const order = mockOrders.find((item) => item.orderNo === orderNo)
  if (!order) throw new Error(`工单 ${orderNo} 不存在`)
  return order
}

function changeOf(order: MockOrder, status: WorkOrderStatus, nextStep: string): WorkOrderChange {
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

function delay<T>(value: T, ms = 250): Promise<T> {
  return new Promise((resolve) => setTimeout(() => resolve(value), ms))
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
    sharedStatus: null,
  }
}

export const mockStaffApi = {
  listWorkOrders(query: ListWorkOrdersQuery): Promise<WorkOrderPage> {
    const filtered = mockOrders.filter((order) => {
      if (query.status && order.status !== query.status) return false
      if (query.overdueOnly && !order.acceptanceOverdue) return false
      if (query.buildingId) {
        const building = buildings.find((item) => item.buildingId === query.buildingId)
        if (building && order.buildingName !== building.name) return false
      }
      return true
    })
    const page = query.page ?? 1
    const size = query.size ?? 20
    return delay({
      items: filtered.slice((page - 1) * size, page * size).map(toListItem),
      page,
      size,
      total: filtered.length,
    })
  },

  getWorkOrder(orderNo: string): Promise<WorkOrderDetail> {
    const order = findOrder(orderNo)
    return delay({
      orderNo: order.orderNo,
      status: order.status,
      updatedAt: order.updatedAt,
      createdAt: order.createdAt,
      location: {
        buildingName: order.buildingName,
        locationNumber: order.locationNumber,
        locationType: order.locationType,
      },
      visibility: 'ADMIN',
      roundNo: order.roundNo,
      version: order.version,
      reporterId: order.reporterId,
      recordedBy: null,
      source: order.source,
      category: order.category,
      description: order.description,
      requestedInformation: order.status === 'PENDING_SUPPLEMENT' ? '请补充漏水位置和是否影响楼下' : null,
      originalOrderNo: null,
      mainOrderNo: null,
      sharedStatus: null,
      responsibleRole: order.status === 'IN_REPAIR' ? 'REPAIR_WORKER' : 'DORM_ADMIN',
      dispatchPath: order.dispatchPath,
      externalRepair: order.dispatchPath === 'EXTERNAL',
      nextStep: order.nextStep,
      visit: order.visit,
      acceptanceOverdue: order.acceptanceOverdue,
      canAccept: false,
      timeline: order.timeline,
      attachments: Object.values(order.roundResults ?? {}).flatMap((result) => result.photos),
      rating: mockRatings[order.orderNo] ?? null,
    })
  },

  recordWorkOrder(payload: RecordWorkOrderRequest): Promise<WorkOrderChange> {
    const location = repairOptions.locations.find((item) => item.locationId === payload.locationId)
    if (!location) throw new Error('报修地点不可用')
    const building = buildings.find((item) => item.buildingId === location.buildingId)
    const order: MockOrder = {
      orderNo: `WO-2026-${String(mockOrders.length + 1).padStart(4, '0')}`,
      roundNo: 1,
      version: 0,
      status: 'PENDING_INTAKE',
      updatedAt: new Date().toISOString(),
      createdAt: new Date().toISOString(),
      buildingName: building?.name ?? '未知楼栋',
      locationNumber: location.locationNumber,
      locationType: location.locationType,
      category: payload.category ?? null,
      description: payload.description,
      source: payload.source,
      reporterId: payload.reporterId,
      dispatchPath: null,
      visit: null,
      acceptanceOverdue: false,
      nextStep: '核实报修内容后受理，或填写补充事项退回',
      timeline: [
        {
          roundNo: 1,
          recordedAt: new Date().toISOString(),
          operationType: payload.source === 'GROUP_CHAT' ? '群聊代录' : '线下代录',
          nextStatus: 'PENDING_INTAKE',
          publicProgress: null,
        },
      ],
    }
    mockOrders = [order, ...mockOrders]
    return delay({
      orderNo: order.orderNo,
      roundNo: order.roundNo,
      status: order.status,
      version: order.version,
      updatedAt: order.updatedAt,
      nextStep: order.nextStep,
    })
  },

  acceptIntake(orderNo: string, expectedVersion: number): Promise<WorkOrderChange> {
    const order = findOrder(orderNo)
    if (order.version !== expectedVersion) throw new Error('版本冲突')
    order.timeline.push({
      roundNo: order.roundNo,
      recordedAt: new Date().toISOString(),
      operationType: '受理',
      nextStatus: 'INTAKE_ACCEPTED',
      publicProgress: null,
    })
    return delay(changeOf(order, 'INTAKE_ACCEPTED', '站内派单或登记向总包转交'))
  },

  requestSupplement(orderNo: string, payload: RequestSupplementRequest): Promise<WorkOrderChange> {
    const order = findOrder(orderNo)
    if (order.version !== payload.expectedVersion) throw new Error('版本冲突')
    order.timeline.push({
      roundNo: order.roundNo,
      recordedAt: new Date().toISOString(),
      operationType: '退回补充',
      nextStatus: 'PENDING_SUPPLEMENT',
      publicProgress: payload.requestedInformation,
    })
    return delay(changeOf(order, 'PENDING_SUPPLEMENT', '等待报修人补充信息'))
  },

  linkDuplicate(orderNo: string, payload: LinkDuplicateRequest): Promise<WorkOrderChange> {
    const order = findOrder(orderNo)
    if (order.version !== payload.expectedVersion) throw new Error('版本冲突')
    order.timeline.push({
      roundNo: order.roundNo,
      recordedAt: new Date().toISOString(),
      operationType: '关联重复报修',
      nextStatus: 'LINKED',
      publicProgress: `关联至主工单 ${payload.mainOrderNo}`,
    })
    return delay(changeOf(order, 'LINKED', '已关联至主工单，按主工单进度处理'))
  },

  dispatchOrder(orderNo: string, roundNo: number, payload: DispatchRequest): Promise<WorkOrderChange> {
    const order = findOrder(orderNo)
    if (order.version !== payload.expectedVersion) throw new Error('版本冲突')
    order.roundNo = roundNo
    order.dispatchPath = 'INTERNAL'
    order.visit = payload.visit
    order.timeline.push({
      roundNo,
      recordedAt: new Date().toISOString(),
      operationType: '站内派单',
      nextStatus: 'SCHEDULED',
      publicProgress: null,
    })
    return delay(changeOf(order, 'SCHEDULED', '等待维修人员接单'))
  },

  transferExternally(orderNo: string, roundNo: number, payload: ExternalTransferRequest): Promise<WorkOrderChange> {
    const order = findOrder(orderNo)
    if (order.version !== payload.expectedVersion) throw new Error('版本冲突')
    order.roundNo = roundNo
    order.dispatchPath = 'EXTERNAL'
    order.visit = null
    order.timeline.push({
      roundNo,
      recordedAt: new Date().toISOString(),
      operationType: '外部转交',
      nextStatus: 'TRANSFERRED',
      publicProgress: `接收方：${payload.externalRecipient}`,
    })
    return delay(changeOf(order, 'TRANSFERRED', '等待总包反馈上门时段，学生端显示「待安排」'))
  },

  scheduleExternalVisit(orderNo: string, roundNo: number, payload: ExternalScheduleRequest): Promise<WorkOrderChange> {
    const order = findOrder(orderNo)
    if (order.version !== payload.expectedVersion) throw new Error('版本冲突')
    order.visit = payload.visit
    order.timeline.push({
      roundNo,
      recordedAt: new Date().toISOString(),
      operationType: '登记外部时段',
      nextStatus: 'SCHEDULED',
      publicProgress: payload.externalArrangement ?? null,
    })
    return delay(changeOf(order, 'SCHEDULED', '等待外部维修人员上门'))
  },

  adjustVisit(orderNo: string, roundNo: number, payload: AdjustVisitRequest): Promise<WorkOrderChange> {
    const order = findOrder(orderNo)
    if (order.version !== payload.expectedVersion) throw new Error('版本冲突')
    if (!payload.reason.trim()) throw new Error('调整时段必须填写原因')
    if (order.status !== 'SCHEDULED' && order.status !== 'IN_REPAIR') {
      throw new Error('当前状态不允许调整时段')
    }
    if (payload.visit.endAt <= payload.visit.startAt) throw new Error('结束时间必须晚于开始时间')
    const oldVisit = order.visit
    order.visit = payload.visit
    order.timeline.push({
      roundNo,
      recordedAt: new Date().toISOString(),
      operationType: '调整上门时段',
      nextStatus: order.status,
      publicProgress: oldVisit
        ? `原时段：${oldVisit.startAt} 至 ${oldVisit.endAt}；调整原因：${payload.reason}`
        : `调整原因：${payload.reason}`,
    })
    // 时段调整沿用当前状态
    return delay(changeOf(order, order.status, order.nextStep))
  },

  reassignRepair(orderNo: string, roundNo: number, payload: ReassignmentRequest): Promise<WorkOrderChange> {
    const order = findOrder(orderNo)
    if (order.version !== payload.expectedVersion) throw new Error('版本冲突')
    if (!payload.reason.trim()) throw new Error('改派必须填写原因')
    if (order.status !== 'SCHEDULED' && order.status !== 'IN_REPAIR') {
      throw new Error('当前状态不允许改派')
    }
    if (order.status === 'IN_REPAIR' && order.dispatchPath === 'EXTERNAL') {
      throw new Error('外部维修改派由宿管按总包反馈登记')
    }
    // 维修中改派回到已安排，已安排改派仍保持已安排
    const nextStatus: WorkOrderStatus = 'SCHEDULED'
    order.dispatchPath = payload.path
    const detail =
      payload.path === 'INTERNAL'
        ? `新维修人员：${workers.find((w) => w.accountId === payload.workerId)?.loginId ?? payload.workerId}`
        : `总包人员安排：${payload.externalArrangement ?? ''}`
    order.timeline.push({
      roundNo,
      recordedAt: new Date().toISOString(),
      operationType: '改派',
      nextStatus,
      publicProgress: `${detail}；改派原因：${payload.reason}`,
    })
    return delay(changeOf(order, nextStatus, '等待新维修人员接单'))
  },

  listMyTasks(params: { pendingOnly?: boolean; page?: number; size?: number } = {}): Promise<RepairTaskPage> {
    const items = mockOrders
      .filter((order) => order.dispatchPath === 'INTERNAL')
      .filter((order) => (params.pendingOnly ? order.status === 'SCHEDULED' : order.status === 'SCHEDULED' || order.status === 'IN_REPAIR'))
      .map((order) => ({
        orderNo: order.orderNo,
        roundNo: order.roundNo,
        version: order.version,
        status: order.status,
        location: {
          buildingName: order.buildingName,
          locationNumber: order.locationNumber,
          locationType: order.locationType,
        },
        category: order.category,
        description: order.description,
        visit: order.visit ?? { startAt: order.createdAt, endAt: order.createdAt, attendanceRequirement: '待安排' },
      }))
    const page = params.page ?? 1
    const size = params.size ?? 20
    return delay({ items: items.slice((page - 1) * size, page * size), page, size, total: items.length })
  },

  claimTask(orderNo: string, roundNo: number, expectedVersion: number): Promise<WorkOrderChange> {
    const order = findOrder(orderNo)
    if (order.version !== expectedVersion) throw new Error('版本冲突')
    order.timeline.push({
      roundNo,
      recordedAt: new Date().toISOString(),
      operationType: '接单',
      nextStatus: 'IN_REPAIR',
      publicProgress: null,
    })
    return delay(changeOf(order, 'IN_REPAIR', '登记维修进展或提交完工结果'))
  },

  recordExternalStart(orderNo: string, roundNo: number, expectedVersion: number): Promise<WorkOrderChange> {
    const order = findOrder(orderNo)
    if (order.version !== expectedVersion) throw new Error('版本冲突')
    order.timeline.push({
      roundNo,
      recordedAt: new Date().toISOString(),
      operationType: '代录外部开工',
      nextStatus: 'IN_REPAIR',
      publicProgress: null,
    })
    return delay(changeOf(order, 'IN_REPAIR', '登记维修进展或提交完工结果'))
  },

  recordProgress(orderNo: string, roundNo: number, payload: ProgressRequest): Promise<WorkOrderChange> {
    const order = findOrder(orderNo)
    const progress = payload as { expectedVersion: number; publicProgress?: string | null; internalNotes?: string | null }
    if (order.version !== progress.expectedVersion) throw new Error('版本冲突')
    if (!progress.publicProgress && !progress.internalNotes) throw new Error('请至少填写公开进展或内部协调记录')
    order.timeline.push({
      roundNo,
      recordedAt: new Date().toISOString(),
      operationType: '登记进展',
      nextStatus: order.status,
      publicProgress: progress.publicProgress ?? null,
    })
    return delay(changeOf(order, order.status, order.nextStep))
  },

  recordObstruction(orderNo: string, roundNo: number, payload: ObstructionRequest): Promise<WorkOrderChange> {
    const order = findOrder(orderNo)
    if (order.version !== payload.expectedVersion) throw new Error('版本冲突')
    order.timeline.push({
      roundNo,
      recordedAt: new Date().toISOString(),
      operationType: '登记受阻',
      nextStatus: order.status,
      publicProgress: `受阻：${payload.reason}；下一步：${payload.nextStep}`,
    })
    return delay(changeOf(order, order.status, order.nextStep))
  },

  completeRepair(orderNo: string, roundNo: number, payload: CompletionRequest): Promise<WorkOrderChange> {
    const order = findOrder(orderNo)
    if (order.version !== payload.expectedVersion) throw new Error('版本冲突')
    const refs = payload.photoRefs ?? []
    const uploads = refs.map((ref) => {
      const upload = mockUploads.get(ref)
      if (!upload || upload.purpose !== 'RESULT_PHOTO') throw new Error('照片引用无效或已过期')
      return upload
    })
    const photoSummaries: AttachmentSummary[] = uploads.map((upload) => {
      const attachmentId = crypto.randomUUID()
      mockAttachmentBlobs.set(attachmentId, upload.file)
      return {
        attachmentId,
        purpose: 'RESULT_PHOTO',
        visibility: 'SHARED',
        mediaType: upload.mediaType as 'image/jpeg' | 'image/png',
        byteCount: upload.byteCount,
      }
    })
    const completedAt = new Date().toISOString()
    order.roundResults = {
      ...(order.roundResults ?? {}),
      [roundNo]: {
        repairResult: payload.repairResult,
        completedAt,
        photos: photoSummaries,
      },
    }
    for (const ref of refs) mockUploads.delete(ref)
    order.timeline.push({
      roundNo,
      recordedAt: completedAt,
      operationType: '完工',
      nextStatus: 'PENDING_ACCEPTANCE',
      publicProgress: payload.repairResult,
    })
    return delay(changeOf(order, 'PENDING_ACCEPTANCE', '等待主工单报修人验收'))
  },

  getRepairResult(orderNo: string, roundNo: number): Promise<RepairResultResponse> {
    const order = findOrder(orderNo)
    const result = order.roundResults?.[roundNo]
    if (!result) throw new Error('该轮暂无维修结果')
    return delay({
      orderNo: order.orderNo,
      roundNo,
      repairResult: result.repairResult,
      completedAt: result.completedAt,
      photos: result.photos,
    })
  },

  uploadAttachment(file: File, purpose: AttachmentPurpose): Promise<AttachmentUploadResponse> {
    if (file.type !== 'image/jpeg' && file.type !== 'image/png') {
      throw new Error('仅支持 JPG 或 PNG 图片')
    }
    if (file.size <= 0) throw new Error('图片文件为空')
    if (file.size > MAX_PHOTO_BYTES) throw new Error('单张照片不能超过 5 MiB')
    const uploadRef = `mock-upload-${Date.now()}-${Math.random().toString(36).slice(2, 8)}`
    mockUploads.set(uploadRef, { file, purpose, mediaType: file.type, byteCount: file.size })
    return delay({
      uploadRef,
      purpose,
      mediaType: file.type,
      byteCount: file.size,
    })
  },

  downloadAttachment(attachmentId: string): Promise<Blob> {
    const blob = mockAttachmentBlobs.get(attachmentId)
    if (!blob) throw new Error('附件不存在或不可见')
    return delay(blob)
  },

  getRepairOptions(): Promise<RepairOptions> {
    return delay(repairOptions)
  },

  listBuildings(): Promise<BuildingOption[]> {
    return delay(buildings)
  },

  listLocations(buildingId: string): Promise<LocationResponse[]> {
    return delay(locations[buildingId] ?? [])
  },

  createLocation(buildingId: string, payload: CreateLocationRequest): Promise<LocationResponse> {
    const list = locations[buildingId] ?? []
    const duplicated = list.some(
      (item) => item.locationType === payload.locationType && item.locationNumber === payload.locationNumber,
    )
    if (duplicated) throw new Error('同一楼栋同类型的编号已存在')
    const created: LocationResponse = {
      locationId: `c${Date.now()}`,
      buildingId,
      locationNumber: payload.locationNumber,
      locationType: payload.locationType,
      enabled: true,
    }
    locations[buildingId] = [...list, created]
    return delay(created)
  },

  editLocation(buildingId: string, locationId: string, payload: EditLocationRequest): Promise<LocationResponse> {
    const list = locations[buildingId] ?? []
    const target = list.find((item) => item.locationId === locationId)
    if (!target) throw new Error('地点不存在或不可见')
    // 契约用 oneOf 约束：至少传一个变更字段，这里按可选字段读取
    const patch = payload as {
      locationNumber?: string | null
      locationType?: LocationType | null
      enabled?: false | null
    }
    const nextNumber = patch.locationNumber ?? target.locationNumber
    const nextType = patch.locationType ?? target.locationType
    const duplicated = list.some(
      (item) =>
        item.locationId !== locationId &&
        item.locationType === nextType &&
        item.locationNumber === nextNumber,
    )
    if (duplicated) throw new Error('同一楼栋同类型的编号已存在')
    const updated: LocationResponse = {
      ...target,
      locationNumber: nextNumber,
      locationType: nextType,
      enabled: patch.enabled === false ? false : target.enabled,
    }
    locations[buildingId] = list.map((item) => (item.locationId === locationId ? updated : item))
    return delay(updated)
  },

  findReporters(keyword?: string): Promise<AccountOption[]> {
    const items = keyword
      ? reporters.filter((item) => item.loginId.includes(keyword))
      : reporters
    return delay(items)
  },

  findRepairWorkers(): Promise<AccountOption[]> {
    return delay(workers)
  },
}

export type MockStaffApi = typeof mockStaffApi
