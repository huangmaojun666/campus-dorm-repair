import type { components } from '../../../shared/openapi'

export type WorkOrderStatus = components['schemas']['WorkOrderStatus']
export type WorkOrderListItem = components['schemas']['WorkOrderListItem']
export type WorkOrderPage = components['schemas']['WorkOrderPage']
export type WorkOrderDetail = components['schemas']['WorkOrderDetail']
export type WorkOrderChange = components['schemas']['WorkOrderChange']
export type WorkOrderSource = components['schemas']['WorkOrderSource']
export type RecordWorkOrderRequest = components['schemas']['RecordWorkOrderRequest']
export type RequestSupplementRequest = components['schemas']['RequestSupplementRequest']
export type LinkDuplicateRequest = components['schemas']['LinkDuplicateRequest']
export type ExpectedVersionRequest = components['schemas']['ExpectedVersionRequest']

export type DispatchRequest = components['schemas']['DispatchRequest']
export type ExternalTransferRequest = components['schemas']['ExternalTransferRequest']
export type ExternalScheduleRequest = components['schemas']['ExternalScheduleRequest']
export type AdjustVisitRequest = components['schemas']['AdjustVisitRequest']
export type ReassignmentRequest = components['schemas']['ReassignmentRequest']
export type VisitWindow = components['schemas']['VisitWindow']
export type DispatchPath = components['schemas']['DispatchPath']
export type RepairTaskItem = components['schemas']['RepairTaskItem']
export type RepairTaskPage = components['schemas']['RepairTaskPage']
export type ProgressRequest = components['schemas']['ProgressRequest']
export type ObstructionRequest = components['schemas']['ObstructionRequest']
export type CompletionRequest = components['schemas']['CompletionRequest']

export type LocationResponse = components['schemas']['LocationResponse']
export type LocationType = components['schemas']['LocationType']
export type CreateLocationRequest = components['schemas']['CreateLocationRequest']
export type EditLocationRequest = components['schemas']['EditLocationRequest']
export type RepairOptions = components['schemas']['RepairOptions']
export type BuildingOption = components['schemas']['BuildingOption']
export type AccountOption = components['schemas']['AccountOption']
export type AccountRole = components['schemas']['AccountRole']
export type RatingResponse = components['schemas']['RatingResponse']
export type AttachmentPurpose = components['schemas']['AttachmentPurpose']
export type AttachmentSummary = components['schemas']['AttachmentSummary']
export type AttachmentUploadResponse = components['schemas']['AttachmentUploadResponse']
export type RepairResultResponse = components['schemas']['RepairResultResponse']

/** 单张照片上限，与 SRS、附件接口校验保持一致。 */
export const MAX_PHOTO_BYTES = 5 * 1024 * 1024

/** 工作台完工照片的选择、上传和预览状态。 */
export interface PhotoUploadItem {
  id: string
  fileName: string
  previewUrl: string
  status: 'uploading' | 'uploaded' | 'failed'
  uploadRef?: string
  error?: string
  file: File
}

/** 释放照片预览占用的 object URL。 */
export function revokePhotoItems(items: PhotoUploadItem[]): void {
  for (const item of items) {
    if (item.previewUrl) URL.revokeObjectURL(item.previewUrl)
  }
}

/** 状态在界面上的中文名称，与 SRS v1.0 及状态图保持一致。 */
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

/** 状态徽标颜色，与共享组件的状态配色保持同一套语义。 */
export const STATUS_TONE: Record<WorkOrderStatus, 'info' | 'warning' | 'primary' | 'success' | 'danger'> = {
  PENDING_INTAKE: 'warning',
  PENDING_SUPPLEMENT: 'warning',
  INTAKE_ACCEPTED: 'primary',
  TRANSFERRED: 'info',
  SCHEDULED: 'primary',
  IN_REPAIR: 'primary',
  PENDING_ACCEPTANCE: 'info',
  PENDING_REWORK: 'danger',
  CLOSED: 'success',
  LINKED: 'info',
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

export const ROLE_LABELS: Record<AccountRole, string> = {
  STUDENT: '学生',
  DORM_ADMIN: '宿舍管理员',
  REPAIR_WORKER: '维修人员',
}

/** 宿管受理待受理工单。 */
export function canAccept(status: WorkOrderStatus): boolean {
  return status === 'PENDING_INTAKE'
}

export function canRequestSupplement(status: WorkOrderStatus): boolean {
  return status === 'PENDING_INTAKE'
}

export function canLinkDuplicate(status: WorkOrderStatus): boolean {
  return status === 'PENDING_INTAKE' || status === 'INTAKE_ACCEPTED'
}

/** 派发入口：已受理或待返修时可选择站内派单或外部转交。 */
export function canDispatch(status: WorkOrderStatus): boolean {
  return status === 'INTAKE_ACCEPTED' || status === 'PENDING_REWORK'
}

export function canScheduleExternal(status: WorkOrderStatus): boolean {
  return status === 'TRANSFERRED'
}

export function canAdjustVisit(status: WorkOrderStatus): boolean {
  return status === 'SCHEDULED' || status === 'IN_REPAIR'
}

export function canReassign(status: WorkOrderStatus): boolean {
  return status === 'SCHEDULED' || status === 'IN_REPAIR'
}

export function canRecordExternalStart(status: WorkOrderStatus): boolean {
  return status === 'SCHEDULED'
}

export function canRecordProgress(status: WorkOrderStatus): boolean {
  return status === 'IN_REPAIR'
}

export function canRecordObstruction(status: WorkOrderStatus): boolean {
  return status === 'SCHEDULED' || status === 'IN_REPAIR'
}

export function canComplete(status: WorkOrderStatus): boolean {
  return status === 'IN_REPAIR'
}

/** 格式化后端返回的 ISO 时间，供列表和详情复用。 */
export function formatDateTime(value: string | null | undefined): string {
  if (!value) return '—'
  const date = new Date(value)
  if (Number.isNaN(date.getTime())) return value
  return new Intl.DateTimeFormat('zh-CN', {
    year: 'numeric',
    month: '2-digit',
    day: '2-digit',
    hour: '2-digit',
    minute: '2-digit',
  }).format(date)
}

/** 地点快照的展示文本。 */
export function formatLocation(location: {
  buildingName: string
  locationNumber: string
  locationType: LocationType
}): string {
  return `${location.buildingName} ${location.locationNumber}（${LOCATION_TYPE_LABELS[location.locationType]}）`
}

/** 生成符合接口校验规则的提交标识。 */
export function createSubmissionKey(): string {
  return `sub-${Date.now()}-${Math.random().toString(36).slice(2, 10)}`
}
