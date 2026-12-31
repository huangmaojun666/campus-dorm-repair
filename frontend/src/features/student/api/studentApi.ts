import { USE_MOCK } from '../../../shared/config'
import { mockStudentApi } from './mock'
import { attachmentUrl, realStudentApi } from './real'
import type {
  AcceptanceRequest,
  AttachmentPurpose,
  AttachmentUploadResponse,
  CreateRatingRequest,
  CreateWorkOrderRequest,
  ListWorkOrdersQuery,
  LoginRequest,
  RatingResponse,
  RepairResultResponse,
  SessionResponse,
  StudentRepairOptions,
  SubmitSupplementRequest,
  WorkOrderChange,
  WorkOrderDetail,
  WorkOrderPage,
} from './types'

/**
 * 学生端数据入口。USE_MOCK 为 true 时使用本地 Mock，
 * 关闭后直接调用真实接口，页面无需改动。
 */
export const studentApi = {
  login(payload: LoginRequest): Promise<SessionResponse> {
    return USE_MOCK ? mockStudentApi.login(payload) : realStudentApi.login(payload)
  },
  getSession(): Promise<SessionResponse> {
    return USE_MOCK ? mockStudentApi.getSession() : realStudentApi.getSession()
  },
  logout(): Promise<void> {
    return USE_MOCK ? mockStudentApi.logout() : realStudentApi.logout()
  },
  getRepairOptions(): Promise<StudentRepairOptions> {
    return USE_MOCK ? mockStudentApi.getRepairOptions() : realStudentApi.getRepairOptions()
  },
  createWorkOrder(payload: CreateWorkOrderRequest): Promise<WorkOrderChange> {
    return USE_MOCK ? mockStudentApi.createWorkOrder(payload) : realStudentApi.createWorkOrder(payload)
  },
  listWorkOrders(query: ListWorkOrdersQuery): Promise<WorkOrderPage> {
    return USE_MOCK ? mockStudentApi.listWorkOrders(query) : realStudentApi.listWorkOrders(query)
  },
  getWorkOrder(orderNo: string): Promise<WorkOrderDetail> {
    return USE_MOCK ? mockStudentApi.getWorkOrder(orderNo) : realStudentApi.getWorkOrder(orderNo)
  },
  submitSupplement(orderNo: string, payload: SubmitSupplementRequest): Promise<WorkOrderChange> {
    return USE_MOCK
      ? mockStudentApi.submitSupplement(orderNo, payload)
      : realStudentApi.submitSupplement(orderNo, payload)
  },
  submitAcceptance(orderNo: string, roundNo: number, payload: AcceptanceRequest): Promise<WorkOrderChange> {
    return USE_MOCK
      ? mockStudentApi.submitAcceptance(orderNo, roundNo, payload)
      : realStudentApi.submitAcceptance(orderNo, roundNo, payload)
  },
  getRepairResult(orderNo: string, roundNo: number): Promise<RepairResultResponse> {
    return USE_MOCK ? mockStudentApi.getRepairResult(orderNo, roundNo) : realStudentApi.getRepairResult(orderNo, roundNo)
  },
  submitRating(orderNo: string, payload: CreateRatingRequest): Promise<RatingResponse> {
    return USE_MOCK ? mockStudentApi.submitRating(orderNo, payload) : realStudentApi.submitRating(orderNo, payload)
  },
  uploadAttachment(file: File, purpose: AttachmentPurpose): Promise<AttachmentUploadResponse> {
    return USE_MOCK ? mockStudentApi.uploadAttachment(file, purpose) : realStudentApi.uploadAttachment(file, purpose)
  },
  attachmentUrl(attachmentId: string): string {
    return USE_MOCK ? mockStudentApi.resolveAttachmentUrl(attachmentId) : attachmentUrl(attachmentId)
  },
}
