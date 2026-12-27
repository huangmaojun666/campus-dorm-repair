import type { components } from './openapi'

export type AccountRole = components['schemas']['AccountRole']
export type WorkOrderStatus = components['schemas']['WorkOrderStatus']
export type WorkOrderSource = components['schemas']['WorkOrderSource']
export type LocationType = components['schemas']['LocationType']
export type AttachmentPurpose = components['schemas']['AttachmentPurpose']

export type StatusTone = 'warning' | 'primary' | 'accent' | 'info' | 'success' | 'danger'

export const STATUS_LABELS: Record<WorkOrderStatus, string> = {
  PENDING_INTAKE: '待受理',
  PENDING_SUPPLEMENT: '待补充',
  INTAKE_ACCEPTED: '已受理',
  TRANSFERRED: '已转交',
  SCHEDULED: '已安排',
  IN_REPAIR: '维修中',
  PENDING_ACCEPTANCE: '待验收',
  PENDING_REWORK: '待返修',
  CLOSED: '已关闭',
  LINKED: '已关联',
}

export const STATUS_TONE: Record<WorkOrderStatus, StatusTone> = {
  PENDING_INTAKE: 'warning',
  PENDING_SUPPLEMENT: 'warning',
  INTAKE_ACCEPTED: 'primary',
  TRANSFERRED: 'info',
  SCHEDULED: 'primary',
  IN_REPAIR: 'primary',
  PENDING_ACCEPTANCE: 'accent',
  PENDING_REWORK: 'danger',
  CLOSED: 'success',
  LINKED: 'info',
}

export const ROLE_LABELS: Record<AccountRole, string> = {
  STUDENT: '学生',
  DORM_ADMIN: '宿舍管理员',
  REPAIR_WORKER: '维修人员',
}

export const SOURCE_LABELS: Record<WorkOrderSource, string> = {
  SELF_SERVICE: '学生自助',
  GROUP_CHAT: '群聊报修',
  OFFLINE: '线下报修',
}

export const LOCATION_TYPE_LABELS: Record<LocationType, string> = {
  ROOM: '房间',
  PUBLIC_AREA: '公共区域',
}

/** 时间线操作类型：后端写入 Action 枚举名，Mock 中可能直接是中文。 */
const OPERATION_LABELS: Record<string, string> = {
  CREATE: '提交报修',
  ACCEPT_INTAKE: '受理',
  REQUEST_SUPPLEMENT: '退回补充',
  SUPPLEMENT: '补充信息',
  LINK_DUPLICATE: '关联重复报修',
  DISPATCH: '站内派单',
  TRANSFER: '外部转交',
  SCHEDULE_EXTERNAL: '登记上门时段',
  CLAIM: '接单',
  START_EXTERNAL: '外部开工',
  ADJUST_VISIT: '调整上门时段',
  REASSIGN: '改派',
  REPORT_PROGRESS: '维修进展',
  REPORT_OBSTRUCTION: '维修受阻',
  COMPLETE: '完工',
  CONFIRM_FIXED: '确认修好',
  REPORT_NOT_FIXED: '未修好返修',
  DEFER_ACCEPTANCE: '稍后验收',
}

export function operationLabel(type: string): string {
  return OPERATION_LABELS[type] ?? type
}

export function statusLabel(status: WorkOrderStatus | null | undefined): string {
  return status ? (STATUS_LABELS[status] ?? status) : '—'
}

export function formatDateTime(value: string | null | undefined): string {
  if (!value) return '—'
  const date = new Date(value)
  if (Number.isNaN(date.getTime())) return value
  const pad = (n: number) => String(n).padStart(2, '0')
  return `${date.getFullYear()}-${pad(date.getMonth() + 1)}-${pad(date.getDate())} ${pad(date.getHours())}:${pad(date.getMinutes())}`
}

export function formatTime(value: string | null | undefined): string {
  if (!value) return '—'
  const date = new Date(value)
  if (Number.isNaN(date.getTime())) return value
  const pad = (n: number) => String(n).padStart(2, '0')
  return `${pad(date.getHours())}:${pad(date.getMinutes())}`
}

/** 上门时段：同一天显示日期 + 起止时刻，跨天显示两端日期。 */
export function formatVisit(startAt: string, endAt: string): string {
  const start = new Date(startAt)
  const end = new Date(endAt)
  if (Number.isNaN(start.getTime()) || Number.isNaN(end.getTime())) return `${startAt} 至 ${endAt}`
  const sameDay =
    start.getFullYear() === end.getFullYear() && start.getMonth() === end.getMonth() && start.getDate() === end.getDate()
  if (sameDay) return `${formatDateTime(startAt).slice(0, 10)} ${formatTime(startAt)}–${formatTime(endAt)}`
  return `${formatDateTime(startAt)} 至 ${formatDateTime(endAt)}`
}

export function formatLocation(location: {
  buildingName: string
  locationNumber: string
  locationType: LocationType
}): string {
  return `${location.buildingName} ${location.locationNumber}`
}

export function formatFileSize(bytes: number): string {
  if (bytes >= 1024 * 1024) return `${(bytes / 1024 / 1024).toFixed(1)} MB`
  if (bytes >= 1024) return `${Math.round(bytes / 1024)} KB`
  return `${bytes} B`
}

export function createSubmissionKey(): string {
  return `sub-${Date.now()}-${Math.random().toString(36).slice(2, 10)}`
}

export function createIdempotencyKey(prefix: string): string {
  return `${prefix}-${Date.now()}-${Math.random().toString(36).slice(2, 8)}`
}
