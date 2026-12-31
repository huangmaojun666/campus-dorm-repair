import type { components } from '../../../shared/openapi'

export type AccountRole = components['schemas']['AccountRole']
export type CsrfTokenResponse = components['schemas']['CsrfTokenResponse']
export type LoginRequest = components['schemas']['LoginRequest']
export type SessionResponse = components['schemas']['SessionResponse']

export type RepairOptions = components['schemas']['RepairOptions']
export type LocationResponse = components['schemas']['LocationResponse']
export type LocationType = components['schemas']['LocationType']
export type CreateWorkOrderRequest = components['schemas']['CreateWorkOrderRequest']

export type WorkOrderChange = components['schemas']['WorkOrderChange']
export type WorkOrderListItem = components['schemas']['WorkOrderListItem']
export type WorkOrderPage = components['schemas']['WorkOrderPage']
export type WorkOrderDetail = components['schemas']['WorkOrderDetail']
export type TimelineEntry = components['schemas']['TimelineEntry']
export type WorkOrderStatus = components['schemas']['WorkOrderStatus']
export type WorkOrderView = components['schemas']['WorkOrderView']
export type VisitWindow = components['schemas']['VisitWindow']

export type SubmitSupplementRequest = components['schemas']['SubmitSupplementRequest']
export type AcceptanceRequest = components['schemas']['AcceptanceRequest']
export type CreateRatingRequest = components['schemas']['CreateRatingRequest']
export type RatingResponse = components['schemas']['RatingResponse']
export type RepairResultResponse = components['schemas']['RepairResultResponse']

export type AttachmentPurpose = components['schemas']['AttachmentPurpose']
export type AttachmentSummary = components['schemas']['AttachmentSummary']
export type AttachmentUploadResponse = components['schemas']['AttachmentUploadResponse']

/** 契约中的 LocationResponse 不含楼栋名；Mock 额外附带 buildingName 供分组展示。 */
export type LocationOption = LocationResponse & { buildingName?: string }

/** 与契约 RepairOptions 同构，仅地点项附带可选的 buildingName。 */
export interface StudentRepairOptions extends Omit<RepairOptions, 'locations'> {
  locations: LocationOption[]
}

export interface ListWorkOrdersQuery {
  page?: number
  size?: number
}
