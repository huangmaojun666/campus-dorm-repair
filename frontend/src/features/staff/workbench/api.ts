import axios from 'axios'
import { api } from '../../../shared/http'
import type { components } from '../../../shared/openapi'
import type {
  AccountOption,
  AdjustVisitRequest,
  AttachmentPurpose,
  AttachmentSummary,
  AttachmentUploadResponse,
  BuildingOption,
  CompletionRequest,
  CreateLocationRequest,
  DispatchRequest,
  EditLocationRequest,
  ExternalScheduleRequest,
  ExternalTransferRequest,
  LinkDuplicateRequest,
  LocationResponse,
  ObstructionRequest,
  ProgressRequest,
  RepairOptions,
  RepairTaskPage,
  ReassignmentRequest,
  RecordWorkOrderRequest,
  RepairResultResponse,
  RequestSupplementRequest,
  WorkOrderChange,
  WorkOrderDetail,
  WorkOrderPage,
  WorkOrderStatus,
} from './types'

export type {
  AccountOption,
  AdjustVisitRequest,
  AttachmentPurpose,
  AttachmentSummary,
  AttachmentUploadResponse,
  BuildingOption,
  CompletionRequest,
  CreateLocationRequest,
  DispatchRequest,
  EditLocationRequest,
  ExternalScheduleRequest,
  ExternalTransferRequest,
  LinkDuplicateRequest,
  LocationResponse,
  ObstructionRequest,
  ProgressRequest,
  RepairOptions,
  RepairTaskPage,
  ReassignmentRequest,
  RecordWorkOrderRequest,
  RepairResultResponse,
  RequestSupplementRequest,
  WorkOrderChange,
  WorkOrderDetail,
  WorkOrderPage,
  WorkOrderStatus,
}

type ApiError = components['schemas']['ApiError']

/** 工单列表查询条件。 */
export interface ListWorkOrdersQuery {
  buildingId?: string
  status?: WorkOrderStatus
  overdueOnly?: boolean
  page?: number
  size?: number
}

/** 把后端 ApiError 转成界面可直接展示的文字。 */
export function toErrorMessage(error: unknown, fallback = '操作失败，请稍后重试'): string {
  if (axios.isAxiosError(error)) {
    const payload = error.response?.data as ApiError | undefined
    if (payload?.message) return payload.message
    if (payload?.code) return `${payload.code}：${payload.message ?? fallback}`
    if (error.response?.status === 409) return '工单状态已变化，请刷新后重试'
    if (error.response?.status === 403) return '没有权限执行该操作'
    if (error.response?.status === 401) return '登录已失效，请重新登录'
    if (error.response?.status === 404) return '资源不存在或不可见'
  }
  return fallback
}

/** 是否属于“状态已变化，需要刷新”的冲突。 */
export function isConflict(error: unknown): boolean {
  return axios.isAxiosError(error) && error.response?.status === 409
}

// ---------- 工单查询 ----------

export async function listWorkOrders(query: ListWorkOrdersQuery): Promise<WorkOrderPage> {
  const { data } = await api.get<WorkOrderPage>('/work-orders', { params: query })
  return data
}

export async function getWorkOrder(orderNo: string): Promise<WorkOrderDetail> {
  const { data } = await api.get<WorkOrderDetail>(`/work-orders/${encodeURIComponent(orderNo)}`)
  return data
}

// ---------- 宿管：代录、受理、退回、关联 ----------

export async function recordWorkOrder(payload: RecordWorkOrderRequest): Promise<WorkOrderChange> {
  const { data } = await api.post<WorkOrderChange>('/work-orders/on-behalf', payload)
  return data
}

export async function acceptIntake(orderNo: string, expectedVersion: number): Promise<WorkOrderChange> {
  const { data } = await api.post<WorkOrderChange>(`/work-orders/${encodeURIComponent(orderNo)}/intake`, {
    expectedVersion,
  })
  return data
}

export async function requestSupplement(
  orderNo: string,
  payload: RequestSupplementRequest,
): Promise<WorkOrderChange> {
  const { data } = await api.post<WorkOrderChange>(
    `/work-orders/${encodeURIComponent(orderNo)}/request-supplement`,
    payload,
  )
  return data
}

export async function linkDuplicate(orderNo: string, payload: LinkDuplicateRequest): Promise<WorkOrderChange> {
  const { data } = await api.post<WorkOrderChange>(
    `/work-orders/${encodeURIComponent(orderNo)}/duplicate-link`,
    payload,
  )
  return data
}

// ---------- 宿管：派发、转交、改派、调时段 ----------

function roundPath(orderNo: string, roundNo: number, action: string): string {
  return `/work-orders/${encodeURIComponent(orderNo)}/rounds/${roundNo}/${action}`
}

export async function dispatchOrder(
  orderNo: string,
  roundNo: number,
  payload: DispatchRequest,
): Promise<WorkOrderChange> {
  const { data } = await api.post<WorkOrderChange>(roundPath(orderNo, roundNo, 'dispatch'), payload)
  return data
}

export async function transferExternally(
  orderNo: string,
  roundNo: number,
  payload: ExternalTransferRequest,
): Promise<WorkOrderChange> {
  const { data } = await api.post<WorkOrderChange>(roundPath(orderNo, roundNo, 'external-transfer'), payload)
  return data
}

export async function scheduleExternalVisit(
  orderNo: string,
  roundNo: number,
  payload: ExternalScheduleRequest,
): Promise<WorkOrderChange> {
  const { data } = await api.post<WorkOrderChange>(roundPath(orderNo, roundNo, 'external-schedule'), payload)
  return data
}

export async function adjustVisit(
  orderNo: string,
  roundNo: number,
  payload: AdjustVisitRequest,
): Promise<WorkOrderChange> {
  // 契约与后端使用 PATCH 调整上门时段，与 POST /dispatch 等方法区分
  const { data } = await api.patch<WorkOrderChange>(roundPath(orderNo, roundNo, 'appointment'), payload)
  return data
}

export async function reassignRepair(
  orderNo: string,
  roundNo: number,
  payload: ReassignmentRequest,
): Promise<WorkOrderChange> {
  const { data } = await api.post<WorkOrderChange>(roundPath(orderNo, roundNo, 'reassignment'), payload)
  return data
}

// ---------- 维修人员：任务、接单、进展、完工 ----------

export async function listMyTasks(params: { pendingOnly?: boolean; page?: number; size?: number } = {}): Promise<RepairTaskPage> {
  const { data } = await api.get<RepairTaskPage>('/my/tasks', { params })
  return data
}

export async function claimTask(orderNo: string, roundNo: number, expectedVersion: number): Promise<WorkOrderChange> {
  const { data } = await api.post<WorkOrderChange>(roundPath(orderNo, roundNo, 'claim'), { expectedVersion })
  return data
}

export async function recordExternalStart(
  orderNo: string,
  roundNo: number,
  expectedVersion: number,
): Promise<WorkOrderChange> {
  const { data } = await api.post<WorkOrderChange>(roundPath(orderNo, roundNo, 'external-start'), { expectedVersion })
  return data
}

export async function recordProgress(
  orderNo: string,
  roundNo: number,
  payload: ProgressRequest,
): Promise<WorkOrderChange> {
  const { data } = await api.post<WorkOrderChange>(roundPath(orderNo, roundNo, 'progress'), payload)
  return data
}

export async function recordObstruction(
  orderNo: string,
  roundNo: number,
  payload: ObstructionRequest,
): Promise<WorkOrderChange> {
  const { data } = await api.post<WorkOrderChange>(roundPath(orderNo, roundNo, 'obstructions'), payload)
  return data
}

export async function completeRepair(
  orderNo: string,
  roundNo: number,
  payload: CompletionRequest,
): Promise<WorkOrderChange> {
  const { data } = await api.post<WorkOrderChange>(roundPath(orderNo, roundNo, 'completion'), payload)
  return data
}

export async function getRepairResult(orderNo: string, roundNo: number): Promise<RepairResultResponse> {
  const { data } = await api.get<RepairResultResponse>(roundPath(orderNo, roundNo, 'result'))
  return data
}

// ---------- 附件：临时上传、绑定后授权读取 ----------

export async function uploadAttachment(file: File, purpose: AttachmentPurpose): Promise<AttachmentUploadResponse> {
  const form = new FormData()
  form.append('file', file)
  form.append('purpose', purpose)
  const { data } = await api.post<AttachmentUploadResponse>('/attachments', form)
  return data
}

export async function downloadAttachment(attachmentId: string): Promise<Blob> {
  const { data } = await api.get<Blob>(`/attachments/${encodeURIComponent(attachmentId)}`, {
    responseType: 'blob',
  })
  return data
}


// ---------- 选项数据 ----------

export async function getRepairOptions(): Promise<RepairOptions> {
  const { data } = await api.get<RepairOptions>('/repair-options')
  return data
}

export async function listBuildings(): Promise<BuildingOption[]> {
  const { data } = await api.get<{ items: BuildingOption[] }>('/buildings')
  return data.items
}

export async function listLocations(buildingId: string): Promise<LocationResponse[]> {
  const { data } = await api.get<{ items: LocationResponse[] }>(
    `/buildings/${encodeURIComponent(buildingId)}/locations`,
  )
  return data.items
}

export async function findReporters(keyword?: string): Promise<AccountOption[]> {
  const { data } = await api.get<{ items: AccountOption[] }>('/accounts/reporters', {
    params: keyword ? { keyword } : undefined,
  })
  return data.items
}

export async function createLocation(
  buildingId: string,
  payload: CreateLocationRequest,
): Promise<LocationResponse> {
  const { data } = await api.post<LocationResponse>(
    `/buildings/${encodeURIComponent(buildingId)}/locations`,
    payload,
  )
  return data
}

export async function editLocation(
  buildingId: string,
  locationId: string,
  payload: EditLocationRequest,
): Promise<LocationResponse> {
  const { data } = await api.patch<LocationResponse>(
    `/buildings/${encodeURIComponent(buildingId)}/locations/${encodeURIComponent(locationId)}`,
    payload,
  )
  return data
}

export async function findRepairWorkers(): Promise<AccountOption[]> {
  const { data } = await api.get<{ items: AccountOption[] }>('/accounts/repair-workers')
  return data.items
}
