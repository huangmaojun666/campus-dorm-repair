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

/** 状态、角色、地点等显示文案和格式化规则复用共享实现。 */
export {
  STATUS_LABELS,
  STATUS_TONE,
  SOURCE_LABELS,
  LOCATION_TYPE_LABELS,
  ROLE_LABELS,
  formatDateTime,
  formatLocation,
} from '../../../shared/display'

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
