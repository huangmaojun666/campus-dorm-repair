import { api } from '../../../shared/http'
import type {
  AcceptanceRequest,
  AttachmentPurpose,
  AttachmentUploadResponse,
  CreateRatingRequest,
  CreateWorkOrderRequest,
  ListWorkOrdersQuery,
  LoginRequest,
  RatingResponse,
  RepairOptions,
  RepairResultResponse,
  SessionResponse,
  SubmitSupplementRequest,
  WorkOrderChange,
  WorkOrderDetail,
  WorkOrderPage,
} from './types'

function orderPath(orderNo: string, suffix = ''): string {
  return `/work-orders/${encodeURIComponent(orderNo)}${suffix}`
}

export const realStudentApi = {
  async login(payload: LoginRequest): Promise<SessionResponse> {
    const { data } = await api.post<SessionResponse>('/auth/login', payload, { skipAuthRedirect: true })
    return data
  },
  async getSession(): Promise<SessionResponse> {
    const { data } = await api.get<SessionResponse>('/auth/session', { skipAuthRedirect: true })
    return data
  },
  async logout(): Promise<void> {
    await api.post('/auth/logout')
  },

  async getRepairOptions(): Promise<RepairOptions> {
    const { data } = await api.get<RepairOptions>('/repair-options')
    return data
  },
  async createWorkOrder(payload: CreateWorkOrderRequest): Promise<WorkOrderChange> {
    const { data } = await api.post<WorkOrderChange>('/work-orders', payload)
    return data
  },
  async listWorkOrders(query: ListWorkOrdersQuery): Promise<WorkOrderPage> {
    const { data } = await api.get<WorkOrderPage>('/work-orders', { params: query })
    return data
  },
  async getWorkOrder(orderNo: string): Promise<WorkOrderDetail> {
    const { data } = await api.get<WorkOrderDetail>(orderPath(orderNo))
    return data
  },
  async submitSupplement(orderNo: string, payload: SubmitSupplementRequest): Promise<WorkOrderChange> {
    const { data } = await api.post<WorkOrderChange>(orderPath(orderNo, '/supplements'), payload)
    return data
  },
  async submitAcceptance(orderNo: string, roundNo: number, payload: AcceptanceRequest): Promise<WorkOrderChange> {
    const { data } = await api.post<WorkOrderChange>(orderPath(orderNo, `/rounds/${roundNo}/acceptance`), payload)
    return data
  },
  async getRepairResult(orderNo: string, roundNo: number): Promise<RepairResultResponse> {
    const { data } = await api.get<RepairResultResponse>(orderPath(orderNo, `/rounds/${roundNo}/result`))
    return data
  },
  async submitRating(orderNo: string, payload: CreateRatingRequest): Promise<RatingResponse> {
    const { data } = await api.post<RatingResponse>(orderPath(orderNo, '/rating'), payload)
    return data
  },
  async uploadAttachment(file: File, purpose: AttachmentPurpose): Promise<AttachmentUploadResponse> {
    const form = new FormData()
    form.append('file', file)
    form.append('purpose', purpose)
    const { data } = await api.post<AttachmentUploadResponse>('/attachments', form)
    return data
  },
}

export function attachmentUrl(attachmentId: string): string {
  return `/api/v1/attachments/${encodeURIComponent(attachmentId)}`
}
