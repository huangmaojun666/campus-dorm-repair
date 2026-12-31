import * as realApi from './api'
import { mockStaffApi } from './mock'
import { USE_MOCK } from '../../../shared/config'
import type {
  AdjustVisitRequest,
  AttachmentPurpose,
  CompletionRequest,
  CreateLocationRequest,
  DispatchRequest,
  EditLocationRequest,
  ExternalScheduleRequest,
  ExternalTransferRequest,
  LinkDuplicateRequest,
  ListWorkOrdersQuery,
  ObstructionRequest,
  ProgressRequest,
  ReassignmentRequest,
  RecordWorkOrderRequest,
  RequestSupplementRequest,
} from './api'

/**
 * 工作台数据入口。
 * `staffMock` 打开时走本地替身，关闭后自动改用真实接口，页面代码无需改动。
 */
export const staffMock = USE_MOCK

export const staffApi = {
  listWorkOrders(query: ListWorkOrdersQuery) {
    return staffMock ? mockStaffApi.listWorkOrders(query) : realApi.listWorkOrders(query)
  },
  getWorkOrder(orderNo: string) {
    return staffMock ? mockStaffApi.getWorkOrder(orderNo) : realApi.getWorkOrder(orderNo)
  },
  recordWorkOrder(payload: RecordWorkOrderRequest) {
    return staffMock ? mockStaffApi.recordWorkOrder(payload) : realApi.recordWorkOrder(payload)
  },
  acceptIntake(orderNo: string, expectedVersion: number) {
    return staffMock ? mockStaffApi.acceptIntake(orderNo, expectedVersion) : realApi.acceptIntake(orderNo, expectedVersion)
  },
  requestSupplement(orderNo: string, payload: RequestSupplementRequest) {
    return staffMock
      ? mockStaffApi.requestSupplement(orderNo, payload)
      : realApi.requestSupplement(orderNo, payload)
  },
  linkDuplicate(orderNo: string, payload: LinkDuplicateRequest) {
    return staffMock ? mockStaffApi.linkDuplicate(orderNo, payload) : realApi.linkDuplicate(orderNo, payload)
  },
  dispatchOrder(orderNo: string, roundNo: number, payload: DispatchRequest) {
    return staffMock
      ? mockStaffApi.dispatchOrder(orderNo, roundNo, payload)
      : realApi.dispatchOrder(orderNo, roundNo, payload)
  },
  transferExternally(orderNo: string, roundNo: number, payload: ExternalTransferRequest) {
    return staffMock
      ? mockStaffApi.transferExternally(orderNo, roundNo, payload)
      : realApi.transferExternally(orderNo, roundNo, payload)
  },
  scheduleExternalVisit(orderNo: string, roundNo: number, payload: ExternalScheduleRequest) {
    return staffMock
      ? mockStaffApi.scheduleExternalVisit(orderNo, roundNo, payload)
      : realApi.scheduleExternalVisit(orderNo, roundNo, payload)
  },
  adjustVisit(orderNo: string, roundNo: number, payload: AdjustVisitRequest) {
    return staffMock
      ? mockStaffApi.adjustVisit(orderNo, roundNo, payload)
      : realApi.adjustVisit(orderNo, roundNo, payload)
  },
  reassignRepair(orderNo: string, roundNo: number, payload: ReassignmentRequest) {
    return staffMock
      ? mockStaffApi.reassignRepair(orderNo, roundNo, payload)
      : realApi.reassignRepair(orderNo, roundNo, payload)
  },
  listMyTasks(params: { pendingOnly?: boolean; page?: number; size?: number } = {}) {
    return staffMock ? mockStaffApi.listMyTasks(params) : realApi.listMyTasks(params)
  },
  claimTask(orderNo: string, roundNo: number, expectedVersion: number) {
    return staffMock
      ? mockStaffApi.claimTask(orderNo, roundNo, expectedVersion)
      : realApi.claimTask(orderNo, roundNo, expectedVersion)
  },
  recordExternalStart(orderNo: string, roundNo: number, expectedVersion: number) {
    return staffMock
      ? mockStaffApi.recordExternalStart(orderNo, roundNo, expectedVersion)
      : realApi.recordExternalStart(orderNo, roundNo, expectedVersion)
  },
  recordProgress(orderNo: string, roundNo: number, payload: ProgressRequest) {
    return staffMock
      ? mockStaffApi.recordProgress(orderNo, roundNo, payload)
      : realApi.recordProgress(orderNo, roundNo, payload)
  },
  recordObstruction(orderNo: string, roundNo: number, payload: ObstructionRequest) {
    return staffMock
      ? mockStaffApi.recordObstruction(orderNo, roundNo, payload)
      : realApi.recordObstruction(orderNo, roundNo, payload)
  },
  completeRepair(orderNo: string, roundNo: number, payload: CompletionRequest) {
    return staffMock
      ? mockStaffApi.completeRepair(orderNo, roundNo, payload)
      : realApi.completeRepair(orderNo, roundNo, payload)
  },
  getRepairResult(orderNo: string, roundNo: number) {
    return staffMock ? mockStaffApi.getRepairResult(orderNo, roundNo) : realApi.getRepairResult(orderNo, roundNo)
  },
  uploadAttachment(file: File, purpose: AttachmentPurpose) {
    return staffMock ? mockStaffApi.uploadAttachment(file, purpose) : realApi.uploadAttachment(file, purpose)
  },
  downloadAttachment(attachmentId: string) {
    return staffMock ? mockStaffApi.downloadAttachment(attachmentId) : realApi.downloadAttachment(attachmentId)
  },
  getRepairOptions() {
    return staffMock ? mockStaffApi.getRepairOptions() : realApi.getRepairOptions()
  },
  listBuildings() {
    return staffMock ? mockStaffApi.listBuildings() : realApi.listBuildings()
  },
  listLocations(buildingId: string) {
    return staffMock ? mockStaffApi.listLocations(buildingId) : realApi.listLocations(buildingId)
  },
  createLocation(buildingId: string, payload: CreateLocationRequest) {
    return staffMock
      ? mockStaffApi.createLocation(buildingId, payload)
      : realApi.createLocation(buildingId, payload)
  },
  editLocation(buildingId: string, locationId: string, payload: EditLocationRequest) {
    return staffMock
      ? mockStaffApi.editLocation(buildingId, locationId, payload)
      : realApi.editLocation(buildingId, locationId, payload)
  },
  findReporters(keyword?: string) {
    return staffMock ? mockStaffApi.findReporters(keyword) : realApi.findReporters(keyword)
  },
  findRepairWorkers() {
    return staffMock ? mockStaffApi.findRepairWorkers() : realApi.findRepairWorkers()
  },
}
