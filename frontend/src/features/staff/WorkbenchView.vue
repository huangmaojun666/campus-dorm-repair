<script setup lang="ts">
import { computed, onBeforeUnmount, onMounted, reactive, ref } from 'vue'
import { useRouter } from 'vue-router'
import { ElMessage, ElMessageBox } from 'element-plus'
import { staffApi } from './workbench/staffApi'
import { isConflict, toErrorMessage } from './workbench/api'
import {
  canAccept,
  canAdjustVisit,
  canComplete,
  canDispatch,
  canLinkDuplicate,
  canReassign,
  canRecordObstruction,
  canRecordProgress,
  canRecordExternalStart,
  canRequestSupplement,
  canScheduleExternal,
  formatDateTime,
  formatLocation,
  STATUS_LABELS,
  type AccountOption,
  type BuildingOption,
  type RepairOptions,
  type WorkOrderDetail,
  type WorkOrderListItem,
  type WorkOrderStatus,
  type DispatchPath,
  type ReassignmentRequest,
  type RepairResultResponse,
} from './workbench/types'
import EmptyState from '../../shared/components/EmptyState.vue'
import PhotoUploader, { type UploadedPhoto } from '../../shared/components/PhotoUploader.vue'
import StatusBadge from '../../shared/components/StatusBadge.vue'
import AttachmentGallery from './components/AttachmentGallery.vue'

const loading = ref(false)
const orders = ref<WorkOrderListItem[]>([])
const total = ref(0)
const buildings = ref<BuildingOption[]>([])
const options = ref<RepairOptions | null>(null)
const selected = ref<WorkOrderDetail | null>(null)
const detailLoading = ref(false)
const roundResults = ref<RepairResultResponse[]>([])
let detailRequestSeq = 0
const workers = ref<AccountOption[]>([])
const reporters = ref<AccountOption[]>([])
const activeTab = ref<'admin' | 'worker'>('admin')

const query = reactive({
  buildingId: undefined as string | undefined,
  status: undefined as WorkOrderStatus | undefined,
  overdueOnly: false,
  page: 1,
  size: 20,
})

const STATUS_FILTER: WorkOrderStatus[] = [
  'PENDING_INTAKE',
  'PENDING_SUPPLEMENT',
  'INTAKE_ACCEPTED',
  'TRANSFERRED',
  'SCHEDULED',
  'IN_REPAIR',
  'PENDING_ACCEPTANCE',
  'PENDING_REWORK',
  'CLOSED',
  'LINKED',
]

/** 代录表单。 */
const recordForm = reactive({
  reporterId: '',
  locationId: '',
  source: 'GROUP_CHAT' as 'GROUP_CHAT' | 'OFFLINE',
  category: undefined as string | undefined,
  description: '',
})
const recordErrors = reactive({ reporterId: '', locationId: '', description: '' })
const recordSubmitting = ref(false)
/** 受理、转交、外部开工等轻量操作共用的提交锁，避免重复点击。 */
const actionBusy = ref(false)

/** 派单表单。 */
const dispatchForm = reactive({
  workerId: '',
  startAt: '',
  endAt: '',
  attendanceRequirement: '',
})
const dispatchErrors = reactive({ workerId: '', startAt: '', endAt: '', attendanceRequirement: '' })
const dispatchSubmitting = ref(false)

const supplementDialogVisible = ref(false)
const supplementForm = reactive({ requestedInformation: '' })
const supplementError = ref('')

const duplicateDialogVisible = ref(false)
const duplicateForm = reactive({ mainOrderNo: '' })
const duplicateError = ref('')

const transferForm = reactive({ externalRecipient: '', transferredAt: '' })
const transferError = ref('')

/** 改派表单：站内须选新维修人员，外部须填总包反馈的人员安排。 */
const reassignDialogVisible = ref(false)
const reassignForm = reactive({
  workerId: '',
  externalArrangement: '',
  reason: '',
})
const reassignErrors = reactive({ workerId: '', externalArrangement: '', reason: '' })
const reassignSubmitting = ref(false)

/** 调整上门时段：站内与外部都只改时段并填原因，状态保持不变。 */
const adjustDialogVisible = ref(false)
const adjustForm = reactive({ startAt: '', endAt: '', attendanceRequirement: '', reason: '' })
const adjustErrors = reactive({ startAt: '', endAt: '', attendanceRequirement: '', reason: '' })
const adjustSubmitting = ref(false)

/** 外部维修由宿管代录进展、受阻和完工结果。 */
const externalProgressDialogVisible = ref(false)
const externalProgressForm = reactive({ publicProgress: '', internalNotes: '' })
const externalProgressError = ref('')
const externalProgressSubmitting = ref(false)

const externalObstructionDialogVisible = ref(false)
const externalObstructionForm = reactive({ reason: '', nextStep: '' })
const externalObstructionError = ref('')
const externalObstructionSubmitting = ref(false)

const externalCompletionDialogVisible = ref(false)
const externalCompletionForm = reactive({ repairResult: '' })
const externalCompletionPhotos = ref<UploadedPhoto[]>([])
const externalCompletionError = ref('')
const externalCompletionSubmitting = ref(false)

const currentStatus = computed(() => selected.value?.status ?? null)

/** T16：超时筛选用单选按钮切换，映射回 query.overdueOnly。 */
const overdueMode = ref<'all' | 'overdue'>('all')

/** T16：当前筛选条件下的积压计数。 */
const counts = reactive({
  PENDING_INTAKE: 0,
  PENDING_SUPPLEMENT: 0,
  INTAKE_ACCEPTED: 0,
  PENDING_ACCEPTANCE: 0,
  PENDING_REWORK: 0,
  overdue: 0,
})

function applyFilters() {
  query.overdueOnly = overdueMode.value === 'overdue'
  query.page = 1
  void loadOrders()
}

/**
 * 计数与列表使用同一楼栋条件：
 * 按状态分别请求同一楼栋范围，超时计数单独请求 overdueOnly。
 */
async function loadCounts() {
  const base = { buildingId: query.buildingId, size: 1 }
  try {
    const [intake, supplement, accepted, acceptance, rework, overdue] = await Promise.all([
      staffApi.listWorkOrders({ ...base, status: 'PENDING_INTAKE' }),
      staffApi.listWorkOrders({ ...base, status: 'PENDING_SUPPLEMENT' }),
      staffApi.listWorkOrders({ ...base, status: 'INTAKE_ACCEPTED' }),
      staffApi.listWorkOrders({ ...base, status: 'PENDING_ACCEPTANCE' }),
      staffApi.listWorkOrders({ ...base, status: 'PENDING_REWORK' }),
      staffApi.listWorkOrders({ ...base, overdueOnly: true }),
    ])
    counts.PENDING_INTAKE = intake.total
    counts.PENDING_SUPPLEMENT = supplement.total
    counts.INTAKE_ACCEPTED = accepted.total
    counts.PENDING_ACCEPTANCE = acceptance.total
    counts.PENDING_REWORK = rework.total
    counts.overdue = overdue.total
  } catch (error) {
    ElMessage.error(toErrorMessage(error, '积压统计加载失败'))
  }
}

async function loadOrders() {
  loading.value = true
  try {
    const page = await staffApi.listWorkOrders(query)
    orders.value = page.items
    total.value = page.total
  } catch (error) {
    ElMessage.error(toErrorMessage(error, '工单列表加载失败'))
  } finally {
    loading.value = false
  }
}

async function loadBaseData() {
  try {
    const [buildingList, optionData, workerList, reporterList] = await Promise.all([
      staffApi.listBuildings(),
      staffApi.getRepairOptions(),
      staffApi.findRepairWorkers(),
      staffApi.findReporters(),
    ])
    buildings.value = buildingList
    options.value = optionData
    workers.value = workerList
    reporters.value = reporterList
  } catch (error) {
    ElMessage.error(toErrorMessage(error, '基础数据加载失败'))
  }
}

async function openOrder(orderNo: string) {
  const requestSeq = ++detailRequestSeq
  detailLoading.value = true
  try {
    const detail = await staffApi.getWorkOrder(orderNo)
    if (requestSeq !== detailRequestSeq) return
    selected.value = detail
    roundResults.value = []
    transferForm.externalRecipient = ''
    transferForm.transferredAt = ''
    transferError.value = ''
    dispatchForm.workerId = ''
    dispatchForm.startAt = ''
    dispatchForm.endAt = ''
    dispatchForm.attendanceRequirement = ''
    await loadRepairResults(detail)
  } catch (error) {
    if (requestSeq === detailRequestSeq) ElMessage.error(toErrorMessage(error, '工单详情加载失败'))
  } finally {
    if (requestSeq === detailRequestSeq) detailLoading.value = false
  }
}

/** 读取已提交完工结果的轮次及其照片；具体照片通过授权接口加载。 */
async function loadRepairResults(detail: WorkOrderDetail) {
  const rounds = Array.from(
    new Set(
      detail.timeline
        .filter((entry) => entry.nextStatus === 'PENDING_ACCEPTANCE')
        .map((entry) => entry.roundNo),
    ),
  ).sort((a, b) => a - b)
  const results = await Promise.all(
    rounds.map(async (roundNo) => {
      try {
        return await staffApi.getRepairResult(detail.orderNo, roundNo)
      } catch {
        // 该轮尚无结果，或接口尚未接入；不阻断工单详情展示
        return null
      }
    }),
  )
  if (selected.value?.orderNo === detail.orderNo) {
    roundResults.value = results.filter((result): result is RepairResultResponse => result !== null)
  }
}

function refreshAfterChange(change: { orderNo: string; nextStep: string }) {
  ElMessage.success(`已保存，当前下一步：${change.nextStep}`)
  void loadOrders()
  void loadCounts()
  void openOrder(change.orderNo)
}

function validateRecord(): boolean {
  recordErrors.reporterId = recordForm.reporterId ? '' : '请选择报修学生'
  recordErrors.locationId = recordForm.locationId ? '' : '请选择报修地点'
  recordErrors.description = recordForm.description.trim() ? '' : '请填写故障描述'
  return !recordErrors.reporterId && !recordErrors.locationId && !recordErrors.description
}

async function submitRecord() {
  if (!validateRecord()) return
  if (recordSubmitting.value) return
  recordSubmitting.value = true
  try {
    const change = await staffApi.recordWorkOrder({
      reporterId: recordForm.reporterId,
      locationId: recordForm.locationId,
      source: recordForm.source,
      category: recordForm.category ?? null,
      description: recordForm.description.trim(),
    })
    ElMessage.success(`已代录，工单号 ${change.orderNo}，状态「${STATUS_LABELS[change.status]}」`)
    recordForm.description = ''
    recordForm.category = undefined
    await loadOrders()
    await openOrder(change.orderNo)
  } catch (error) {
    ElMessage.error(toErrorMessage(error, '代录失败'))
  } finally {
    recordSubmitting.value = false
  }
}

async function acceptOrder() {
  if (!selected.value?.version && selected.value?.version !== 0) return
  if (actionBusy.value) return
  actionBusy.value = true
  try {
    const change = await staffApi.acceptIntake(selected.value.orderNo, selected.value.version ?? 0)
    refreshAfterChange(change)
  } catch (error) {
    if (isConflict(error)) {
      ElMessage.warning('工单状态已变化，已刷新最新状态')
      await openOrder(selected.value.orderNo)
      return
    }
    ElMessage.error(toErrorMessage(error, '受理失败'))
  } finally {
    actionBusy.value = false
  }
}

function openSupplement() {
  supplementForm.requestedInformation = ''
  supplementError.value = ''
  supplementDialogVisible.value = true
}

async function submitSupplement() {
  if (!selected.value) return
  if (!supplementForm.requestedInformation.trim()) {
    supplementError.value = '请填写需要补充的信息'
    return
  }
  if (actionBusy.value) return
  actionBusy.value = true
  try {
    const change = await staffApi.requestSupplement(selected.value.orderNo, {
      expectedVersion: selected.value.version ?? 0,
      requestedInformation: supplementForm.requestedInformation.trim(),
    })
    supplementDialogVisible.value = false
    refreshAfterChange(change)
  } catch (error) {
    supplementError.value = toErrorMessage(error, '退回失败')
  } finally {
    actionBusy.value = false
  }
}

function openDuplicate() {
  duplicateForm.mainOrderNo = ''
  duplicateError.value = ''
  duplicateDialogVisible.value = true
}

async function submitDuplicate() {
  if (!selected.value) return
  const mainOrderNo = duplicateForm.mainOrderNo.trim()
  if (!mainOrderNo) {
    duplicateError.value = '请填写主工单号'
    return
  }
  if (actionBusy.value) return
  actionBusy.value = true
  try {
    const change = await staffApi.linkDuplicate(selected.value.orderNo, {
      expectedVersion: selected.value.version ?? 0,
      mainOrderNo,
    })
    duplicateDialogVisible.value = false
    refreshAfterChange(change)
  } catch (error) {
    duplicateError.value = toErrorMessage(error, '关联失败')
  } finally {
    actionBusy.value = false
  }
}

function validateDispatch(): boolean {
  dispatchErrors.workerId = dispatchForm.workerId ? '' : '请选择维修人员'
  dispatchErrors.startAt = dispatchForm.startAt ? '' : '请选择上门开始时间'
  dispatchErrors.endAt = dispatchForm.endAt ? '' : '请选择上门结束时间'
  if (dispatchForm.startAt && dispatchForm.endAt && dispatchForm.endAt <= dispatchForm.startAt) {
    dispatchErrors.endAt = '结束时间必须晚于开始时间'
  }
  dispatchErrors.attendanceRequirement = dispatchForm.attendanceRequirement.trim() ? '' : '请填写在场要求'
  return !dispatchErrors.workerId && !dispatchErrors.startAt && !dispatchErrors.endAt && !dispatchErrors.attendanceRequirement
}

async function submitDispatch() {
  if (!selected.value || !validateDispatch()) return
  if (dispatchSubmitting.value) return
  dispatchSubmitting.value = true
  try {
    const change = await staffApi.dispatchOrder(selected.value.orderNo, selected.value.roundNo, {
      expectedVersion: selected.value.version ?? 0,
      workerId: dispatchForm.workerId,
      visit: {
        startAt: new Date(dispatchForm.startAt).toISOString(),
        endAt: new Date(dispatchForm.endAt).toISOString(),
        attendanceRequirement: dispatchForm.attendanceRequirement.trim(),
      },
    })
    refreshAfterChange(change)
  } catch (error) {
    if (isConflict(error)) {
      ElMessage.warning('工单状态已变化，已刷新最新状态')
      await openOrder(selected.value.orderNo)
      return
    }
    ElMessage.error(toErrorMessage(error, '派单失败'))
  } finally {
    dispatchSubmitting.value = false
  }
}

async function submitTransfer() {
  if (!selected.value) return
  if (!transferForm.externalRecipient.trim()) {
    transferError.value = '请填写接收方'
    return
  }
  if (!transferForm.transferredAt) {
    transferError.value = '请选择实际转交时间'
    return
  }
  if (actionBusy.value) return
  actionBusy.value = true
  try {
    const change = await staffApi.transferExternally(selected.value.orderNo, selected.value.roundNo, {
      expectedVersion: selected.value.version ?? 0,
      externalRecipient: transferForm.externalRecipient.trim(),
      transferredAt: new Date(transferForm.transferredAt).toISOString(),
    })
    refreshAfterChange(change)
  } catch (error) {
    transferError.value = toErrorMessage(error, '转交登记失败')
  } finally {
    actionBusy.value = false
  }
}

async function scheduleExternal() {
  if (!selected.value) return
  const visit = await promptVisit()
  if (!visit) return
  if (actionBusy.value) return
  actionBusy.value = true
  try {
    const change = await staffApi.scheduleExternalVisit(selected.value.orderNo, selected.value.roundNo, {
      expectedVersion: selected.value.version ?? 0,
      visit,
      externalArrangement: null,
    })
    refreshAfterChange(change)
  } catch (error) {
    ElMessage.error(toErrorMessage(error, '保存时段失败'))
  } finally {
    actionBusy.value = false
  }
}

async function promptVisit() {
  try {
    const { value } = await ElMessageBox.prompt('请输入预计上门时段，格式：2026-12-03 14:00-16:00', '登记上门时段', {
      inputPlaceholder: 'YYYY-MM-DD HH:mm-HH:mm',
      inputValidator: (input) => /^\d{4}-\d{2}-\d{2} \d{2}:\d{2}-\d{2}:\d{2}$/.test(input?.trim() ?? '') || '格式不正确',
    })
    const [date, range] = value.trim().split(' ')
    const [start, end] = range.split('-')
    return {
      startAt: new Date(`${date}T${start}:00`).toISOString(),
      endAt: new Date(`${date}T${end}:00`).toISOString(),
      attendanceRequirement: '待确认',
    }
  } catch {
    return null
  }
}

async function externalStart() {
  if (!selected.value) return
  if (actionBusy.value) return
  actionBusy.value = true
  try {
    const change = await staffApi.recordExternalStart(selected.value.orderNo, selected.value.roundNo, selected.value.version ?? 0)
    refreshAfterChange(change)
  } catch (error) {
    ElMessage.error(toErrorMessage(error, '代录开工失败'))
  } finally {
    actionBusy.value = false
  }
}

// ---------- 外部维修代录：进展、受阻、完工 ----------

function openExternalProgress() {
  externalProgressForm.publicProgress = ''
  externalProgressForm.internalNotes = ''
  externalProgressError.value = ''
  externalProgressDialogVisible.value = true
}

async function submitExternalProgress() {
  if (!selected.value) return
  if (!externalProgressForm.publicProgress.trim() && !externalProgressForm.internalNotes.trim()) {
    externalProgressError.value = '请至少填写公开进展或内部协调记录'
    return
  }
  if (externalProgressSubmitting.value) return
  const order = selected.value
  externalProgressSubmitting.value = true
  try {
    const change = await staffApi.recordProgress(order.orderNo, order.roundNo, {
      expectedVersion: order.version ?? 0,
      publicProgress: externalProgressForm.publicProgress.trim() || null,
      internalNotes: externalProgressForm.internalNotes.trim() || null,
    } as never)
    externalProgressDialogVisible.value = false
    refreshAfterChange(change)
  } catch (error) {
    if (isConflict(error)) {
      externalProgressDialogVisible.value = false
      ElMessage.warning('工单状态已变化，已刷新最新状态')
      await openOrder(order.orderNo)
      return
    }
    externalProgressError.value = toErrorMessage(error, '保存进展失败')
  } finally {
    externalProgressSubmitting.value = false
  }
}

function openExternalObstruction() {
  externalObstructionForm.reason = ''
  externalObstructionForm.nextStep = ''
  externalObstructionError.value = ''
  externalObstructionDialogVisible.value = true
}

async function submitExternalObstruction() {
  if (!selected.value) return
  if (!externalObstructionForm.reason.trim() || !externalObstructionForm.nextStep.trim()) {
    externalObstructionError.value = '受阻原因与下一步都必须填写'
    return
  }
  if (externalObstructionSubmitting.value) return
  const order = selected.value
  externalObstructionSubmitting.value = true
  try {
    const change = await staffApi.recordObstruction(order.orderNo, order.roundNo, {
      expectedVersion: order.version ?? 0,
      reason: externalObstructionForm.reason.trim(),
      nextStep: externalObstructionForm.nextStep.trim(),
    })
    externalObstructionDialogVisible.value = false
    refreshAfterChange(change)
  } catch (error) {
    if (isConflict(error)) {
      externalObstructionDialogVisible.value = false
      ElMessage.warning('工单状态已变化，已刷新最新状态')
      await openOrder(order.orderNo)
      return
    }
    externalObstructionError.value = toErrorMessage(error, '登记受阻失败')
  } finally {
    externalObstructionSubmitting.value = false
  }
}

function resetExternalCompletionPhotos() {
  for (const photo of externalCompletionPhotos.value) URL.revokeObjectURL(photo.previewUrl)
  externalCompletionPhotos.value = []
}

async function uploadResultPhoto(file: File): Promise<{ uploadRef: string }> {
  const result = await staffApi.uploadAttachment(file, 'RESULT_PHOTO')
  return { uploadRef: result.uploadRef }
}

function openExternalCompletion() {
  externalCompletionForm.repairResult = ''
  resetExternalCompletionPhotos()
  externalCompletionError.value = ''
  externalCompletionDialogVisible.value = true
}

async function submitExternalCompletion() {
  if (!selected.value) return
  const error = externalCompletionError
  error.value = ''
  if (!externalCompletionForm.repairResult.trim()) {
    error.value = '请填写维修结果'
    return
  }
  if (externalCompletionSubmitting.value) return
  const photoRefs = externalCompletionPhotos.value
    .map((item) => item.uploadRef)
    .filter((ref): ref is string => Boolean(ref))
  const order = selected.value
  externalCompletionSubmitting.value = true
  try {
    const change = await staffApi.completeRepair(order.orderNo, order.roundNo, {
      expectedVersion: order.version ?? 0,
      repairResult: externalCompletionForm.repairResult.trim(),
      photoRefs: photoRefs.length ? photoRefs : null,
    })
    externalCompletionDialogVisible.value = false
    resetExternalCompletionPhotos()
    refreshAfterChange(change)
  } catch (err) {
    if (isConflict(err)) {
      externalCompletionDialogVisible.value = false
      ElMessage.warning('工单状态已变化，已刷新最新状态')
      await openOrder(order.orderNo)
      return
    }
    error.value = toErrorMessage(err, '提交完工失败')
  } finally {
    externalCompletionSubmitting.value = false
  }
}

// ---------- 改派 ----------

function openReassign() {
  reassignForm.workerId = ''
  reassignForm.externalArrangement = ''
  reassignForm.reason = ''
  reassignErrors.workerId = ''
  reassignErrors.externalArrangement = ''
  reassignErrors.reason = ''
  reassignDialogVisible.value = true
}

function validateReassign(path: DispatchPath | null): boolean {
  reassignErrors.reason = reassignForm.reason.trim() ? '' : '改派必须填写原因'
  if (path === 'INTERNAL') {
    reassignErrors.workerId = reassignForm.workerId ? '' : '请选择新的维修人员'
    reassignErrors.externalArrangement = ''
  } else {
    reassignErrors.externalArrangement = reassignForm.externalArrangement.trim() ? '' : '请填写总包反馈的人员安排'
    reassignErrors.workerId = ''
  }
  return !reassignErrors.reason && !reassignErrors.workerId && !reassignErrors.externalArrangement
}

async function submitReassign() {
  if (!selected.value) return
  const order = selected.value
  const path: DispatchPath = order.dispatchPath ?? 'INTERNAL'
  if (!validateReassign(path)) return
  if (reassignSubmitting.value) return
  reassignSubmitting.value = true
  try {
    // 契约按路径区分必填字段：站内须给新维修人员，外部须给人员安排
    const payload: ReassignmentRequest =
      path === 'INTERNAL'
        ? {
            expectedVersion: order.version ?? 0,
            path: 'INTERNAL',
            workerId: reassignForm.workerId,
            visit: null,
            reason: reassignForm.reason.trim(),
          }
        : {
            expectedVersion: order.version ?? 0,
            path: 'EXTERNAL',
            externalArrangement: reassignForm.externalArrangement.trim(),
            visit: null,
            reason: reassignForm.reason.trim(),
          }
    const change = await staffApi.reassignRepair(order.orderNo, order.roundNo, payload)
    reassignDialogVisible.value = false
    refreshAfterChange(change)
  } catch (error) {
    if (isConflict(error)) {
      reassignDialogVisible.value = false
      ElMessage.warning('工单状态已变化，已刷新最新状态')
      await openOrder(order.orderNo)
      return
    }
    reassignErrors.reason = toErrorMessage(error, '改派失败')
  } finally {
    reassignSubmitting.value = false
  }
}

// ---------- 调整上门时段 ----------

function toDateTimeInput(value: string | undefined): string {
  if (!value) return ''
  const date = new Date(value)
  if (Number.isNaN(date.getTime())) return ''
  const pad = (n: number) => String(n).padStart(2, '0')
  return `${date.getFullYear()}-${pad(date.getMonth() + 1)}-${pad(date.getDate())}T${pad(date.getHours())}:${pad(date.getMinutes())}:00`
}

function openAdjust() {
  const visit = selected.value?.visit
  adjustForm.startAt = toDateTimeInput(visit?.startAt)
  adjustForm.endAt = toDateTimeInput(visit?.endAt)
  adjustForm.attendanceRequirement = visit?.attendanceRequirement ?? ''
  adjustForm.reason = ''
  adjustErrors.startAt = ''
  adjustErrors.endAt = ''
  adjustErrors.attendanceRequirement = ''
  adjustErrors.reason = ''
  adjustDialogVisible.value = true
}

function validateAdjust(): boolean {
  adjustErrors.startAt = adjustForm.startAt ? '' : '请选择上门开始时间'
  adjustErrors.endAt = adjustForm.endAt ? '' : '请选择上门结束时间'
  if (adjustForm.startAt && adjustForm.endAt && adjustForm.endAt <= adjustForm.startAt) {
    adjustErrors.endAt = '结束时间必须晚于开始时间'
  }
  adjustErrors.attendanceRequirement = adjustForm.attendanceRequirement.trim() ? '' : '请填写在场要求'
  adjustErrors.reason = adjustForm.reason.trim() ? '' : '调整时段必须填写原因'
  return (
    !adjustErrors.startAt &&
    !adjustErrors.endAt &&
    !adjustErrors.attendanceRequirement &&
    !adjustErrors.reason
  )
}

async function submitAdjust() {
  if (!selected.value) return
  const order = selected.value
  if (!validateAdjust()) return
  if (adjustSubmitting.value) return
  adjustSubmitting.value = true
  try {
    const change = await staffApi.adjustVisit(order.orderNo, order.roundNo, {
      expectedVersion: order.version ?? 0,
      visit: {
        startAt: new Date(adjustForm.startAt).toISOString(),
        endAt: new Date(adjustForm.endAt).toISOString(),
        attendanceRequirement: adjustForm.attendanceRequirement.trim(),
      },
      reason: adjustForm.reason.trim(),
    })
    adjustDialogVisible.value = false
    refreshAfterChange(change)
  } catch (error) {
    if (isConflict(error)) {
      adjustDialogVisible.value = false
      ElMessage.warning('工单状态已变化，已刷新最新状态')
      await openOrder(order.orderNo)
      return
    }
    adjustErrors.reason = toErrorMessage(error, '调整时段失败')
  } finally {
    adjustSubmitting.value = false
  }
}

const router = useRouter()

/** 地点维护是独立页面，跳转到工作台模块路由。 */
function openLocations() {
  void router.push('/staff/locations')
}

function switchTab(tab: 'admin' | 'worker') {
  activeTab.value = tab
  selected.value = null
}

onBeforeUnmount(() => {
  resetExternalCompletionPhotos()
})

onMounted(async () => {
  await loadBaseData()
  await loadOrders()
  await loadCounts()
})
</script>

<template>
  <div class="wb-page">
    <header class="wb-page__header">
      <div>
        <h1 class="wb-page__title">工作台</h1>
        <p class="wb-page__subtitle">宿管处理报修与维修人员执行任务</p>
      </div>
      <div class="wb-tabs">
        <button
          class="wb-tabs__item"
          :class="{ 'wb-tabs__item--active': activeTab === 'admin' }"
          type="button"
          @click="switchTab('admin')"
        >
          宿管工作台
        </button>
        <button
          class="wb-tabs__item"
          :class="{ 'wb-tabs__item--active': activeTab === 'worker' }"
          type="button"
          @click="switchTab('worker')"
        >
          维修任务
        </button>
        <button
          class="wb-tabs__item"
          type="button"
          @click="openLocations"
        >
          地点维护
        </button>
      </div>
    </header>

    <template v-if="activeTab === 'admin'">
      <!-- T16：积压与超时。列表与计数使用同一筛选条件 -->
      <section class="wb-card">
        <div class="wb-toolbar">
          <el-select v-model="query.buildingId" placeholder="全部楼栋" clearable style="width: 160px" @change="applyFilters">
            <el-option v-for="building in buildings" :key="building.buildingId" :label="building.name" :value="building.buildingId" />
          </el-select>
          <el-select v-model="query.status" placeholder="全部状态" clearable style="width: 160px" @change="applyFilters">
            <el-option v-for="status in STATUS_FILTER" :key="status" :label="STATUS_LABELS[status]" :value="status" />
          </el-select>
          <el-radio-group v-model="overdueMode" size="small" @change="applyFilters">
            <el-radio-button value="all">全部</el-radio-button>
            <el-radio-button value="overdue">只看验收超时</el-radio-button>
          </el-radio-group>
          <span class="wb-toolbar__spacer" />
          <span class="wb-hint">共 {{ total }} 条</span>
          <el-button @click="loadOrders">刷新</el-button>
        </div>
      </section>

      <!-- 当前筛选条件下的积压计数 -->
      <section class="wb-card wb-stats">
        <div class="wb-stats__item">
          <span class="wb-stats__label">待受理</span>
          <span class="wb-stats__value">{{ counts.PENDING_INTAKE }}</span>
        </div>
        <div class="wb-stats__item">
          <span class="wb-stats__label">待补充</span>
          <span class="wb-stats__value">{{ counts.PENDING_SUPPLEMENT }}</span>
        </div>
        <div class="wb-stats__item">
          <span class="wb-stats__label">已受理未安排</span>
          <span class="wb-stats__value">{{ counts.INTAKE_ACCEPTED }}</span>
        </div>
        <div class="wb-stats__item">
          <span class="wb-stats__label">待验收</span>
          <span class="wb-stats__value">{{ counts.PENDING_ACCEPTANCE }}</span>
        </div>
        <div class="wb-stats__item">
          <span class="wb-stats__label">待返修</span>
          <span class="wb-stats__value">{{ counts.PENDING_REWORK }}</span>
        </div>
        <div class="wb-stats__item wb-stats__item--danger">
          <span class="wb-stats__label">验收超时</span>
          <span class="wb-stats__value">{{ counts.overdue }}</span>
        </div>
      </section>

      <section class="wb-card">
        <el-table v-loading="loading" :data="orders" row-key="orderNo" @row-click="(row: WorkOrderListItem) => openOrder(row.orderNo)">
          <template #empty>
            <EmptyState icon="inbox" title="暂无工单" description="当前筛选条件下没有符合条件的工单" />
          </template>
          <el-table-column prop="orderNo" label="工单号" width="160" />
          <el-table-column label="地点" min-width="200">
            <template #default="{ row }">{{ formatLocation(row.location) }}</template>
          </el-table-column>
          <el-table-column label="状态" width="180">
            <template #default="{ row }">
              <StatusBadge :status="row.status" :overdue="row.acceptanceOverdue" />
            </template>
          </el-table-column>
          <el-table-column label="更新时间" width="170">
            <template #default="{ row }">{{ formatDateTime(row.updatedAt) }}</template>
          </el-table-column>
        </el-table>
      </section>

      <section v-if="detailLoading" class="wb-card">正在加载工单详情…</section>

      <section v-else-if="selected" class="wb-card">
        <div class="wb-page__header">
          <div>
            <h2 class="wb-page__title">{{ selected.orderNo }}</h2>
            <p class="wb-page__subtitle">
              {{ formatLocation(selected.location) }} · 第 {{ selected.roundNo }} 轮 · 更新于 {{ formatDateTime(selected.updatedAt) }}
            </p>
          </div>
          <StatusBadge :status="selected.status" :overdue="selected.acceptanceOverdue" />
        </div>

        <el-descriptions :column="2" border style="margin-top: 16px">
          <el-descriptions-item label="故障类别">{{ selected.category ?? '未填写' }}</el-descriptions-item>
          <el-descriptions-item label="来源">{{ selected.source ?? '—' }}</el-descriptions-item>
          <el-descriptions-item label="故障描述" :span="2">{{ selected.description ?? '—' }}</el-descriptions-item>
          <el-descriptions-item label="下一步" :span="2">{{ selected.nextStep }}</el-descriptions-item>
          <el-descriptions-item label="预计上门" :span="2">
            <template v-if="selected.visit">
              {{ formatDateTime(selected.visit.startAt) }} 至 {{ formatDateTime(selected.visit.endAt) }}（{{ selected.visit.attendanceRequirement }}）
            </template>
            <template v-else>—</template>
          </el-descriptions-item>
          <el-descriptions-item v-if="selected.requestedInformation" label="补充事项" :span="2">
            {{ selected.requestedInformation }}
          </el-descriptions-item>
        </el-descriptions>

        <!-- T43：展示学生提交的维修评价；未评价或接口不返回时不显示 -->
        <template v-if="selected.rating">
          <el-divider content-position="left">维修评价</el-divider>
          <div class="wb-rating">
            <div class="wb-rating__score">
              <el-rate :model-value="selected.rating.score" disabled show-score score-template="{value} 星" />
              <span class="wb-hint">{{ formatDateTime(selected.rating.submittedAt) }}</span>
            </div>
          </div>
        </template>
        <template v-else-if="selected.status === 'CLOSED'">
          <el-divider content-position="left">维修评价</el-divider>
          <p class="wb-hint">暂未评价</p>
        </template>

        <!-- T45：按轮次展示维修结果和授权可见的完工照片 -->
        <template v-if="roundResults.length">
          <el-divider content-position="left">维修结果与照片</el-divider>
          <div class="wb-result-list">
            <div v-for="result in roundResults" :key="result.roundNo" class="wb-result">
              <p class="wb-result__meta">
                第 {{ result.roundNo }} 轮 · 完工于 {{ formatDateTime(result.completedAt) }}
              </p>
              <p class="wb-result__text">{{ result.repairResult }}</p>
              <AttachmentGallery :attachments="result.photos" empty-text="无完工照片" />
            </div>
          </div>
        </template>

        <!-- 受理与退回 -->
        <div v-if="currentStatus && (canAccept(currentStatus) || canRequestSupplement(currentStatus))" class="wb-actions" style="margin-top: 16px">
          <el-button type="primary" :loading="actionBusy" @click="acceptOrder">受理</el-button>
          <el-button @click="openSupplement">退回补充</el-button>
          <el-button v-if="canLinkDuplicate(currentStatus)" @click="openDuplicate">关联重复报修</el-button>
        </div>

        <!-- 派发 -->
        <template v-if="currentStatus && canDispatch(currentStatus)">
          <el-divider content-position="left">安排维修</el-divider>
          <el-form label-width="110px" class="wb-card" @submit.prevent>
            <el-form-item label="维修人员" :error="dispatchErrors.workerId">
              <el-select v-model="dispatchForm.workerId" placeholder="选择维修人员" style="width: 260px">
                <el-option v-for="worker in workers" :key="worker.accountId" :label="worker.loginId" :value="worker.accountId" />
              </el-select>
            </el-form-item>
            <el-form-item label="上门开始" :error="dispatchErrors.startAt">
              <el-date-picker v-model="dispatchForm.startAt" type="datetime" value-format="YYYY-MM-DDTHH:mm:ss" placeholder="选择开始时间" />
            </el-form-item>
            <el-form-item label="上门结束" :error="dispatchErrors.endAt">
              <el-date-picker v-model="dispatchForm.endAt" type="datetime" value-format="YYYY-MM-DDTHH:mm:ss" placeholder="选择结束时间" />
            </el-form-item>
            <el-form-item label="在场要求" :error="dispatchErrors.attendanceRequirement">
              <el-input v-model="dispatchForm.attendanceRequirement" maxlength="500" placeholder="例如：需要有人在寝室开门" />
            </el-form-item>
            <el-form-item>
              <el-button type="primary" :loading="dispatchSubmitting" @click="submitDispatch">站内派单</el-button>
            </el-form-item>
          </el-form>

          <el-divider content-position="left">或采用外部维修</el-divider>
          <el-form label-width="110px" @submit.prevent>
            <el-form-item label="接收方" :error="transferError">
              <el-input v-model="transferForm.externalRecipient" maxlength="128" placeholder="例如：后勤维修总包" />
            </el-form-item>
            <el-form-item label="实际转交时间">
              <el-date-picker v-model="transferForm.transferredAt" type="datetime" value-format="YYYY-MM-DDTHH:mm:ss" placeholder="选择转交时间" />
            </el-form-item>
            <el-form-item>
              <el-button :loading="actionBusy" @click="submitTransfer">登记向总包转交</el-button>
            </el-form-item>
          </el-form>
        </template>

        <!-- 已转交：登记外部时段或代录开工 -->
        <div v-if="currentStatus === 'TRANSFERRED'" class="wb-actions" style="margin-top: 16px">
          <span class="wb-hint">总包尚未给出时段时，学生端显示「待安排」。</span>
          <el-button v-if="canScheduleExternal(currentStatus)" type="primary" :loading="actionBusy" @click="scheduleExternal">登记总包反馈时段</el-button>
        </div>

        <div v-if="currentStatus && canRecordExternalStart(currentStatus) && selected.externalRepair" class="wb-actions" style="margin-top: 16px">
          <el-button :loading="actionBusy" @click="externalStart">代录外部开工</el-button>
        </div>

        <!-- T25/T45：宿管按总包反馈代录外部维修的进展、受阻和完工结果 -->
        <div
          v-if="currentStatus && selected.externalRepair && (canRecordProgress(currentStatus) || canRecordObstruction(currentStatus) || canComplete(currentStatus))"
          class="wb-actions"
          style="margin-top: 16px"
        >
          <el-button v-if="canRecordProgress(currentStatus)" @click="openExternalProgress">代录维修进展</el-button>
          <el-button v-if="canRecordObstruction(currentStatus)" @click="openExternalObstruction">登记受阻</el-button>
          <el-button v-if="canComplete(currentStatus)" type="primary" @click="openExternalCompletion">
            代录完工结果
          </el-button>
          <span class="wb-hint">外部维修的进展、受阻和完工由宿管按总包反馈代录。</span>
        </div>

        <!-- 已安排 / 维修中：改派与调整上门时段 -->
        <div
          v-if="currentStatus && (canReassign(currentStatus) || canAdjustVisit(currentStatus))"
          class="wb-actions"
          style="margin-top: 16px"
        >
          <el-button v-if="canReassign(currentStatus)" @click="openReassign">改派维修人员</el-button>
          <el-button v-if="canAdjustVisit(currentStatus)" @click="openAdjust">调整上门时段</el-button>
          <span class="wb-hint">
            改派与调整时段均须填写原因，记录旧值、新值、操作人和时间。
            <template v-if="selected.externalRepair">外部维修按总包反馈登记。</template>
            <template v-else>站内改派后任务进入新维修人员的待接单列表。</template>
          </span>
        </div>

        <el-divider content-position="left">处理记录</el-divider>
        <ol class="wb-timeline">
          <li v-for="(entry, index) in selected.timeline" :key="index" class="wb-timeline__item">
            <span class="wb-timeline__time">第 {{ entry.roundNo }} 轮 · {{ formatDateTime(entry.recordedAt) }}</span>
            <span>
              <strong>{{ entry.operationType }}</strong>
              <span class="wb-hint"> → {{ STATUS_LABELS[entry.nextStatus] }}</span>
              <template v-if="entry.publicProgress"><br />{{ entry.publicProgress }}</template>
            </span>
          </li>
        </ol>
      </section>
    </template>

    <template v-else>
      <section class="wb-card">
        <h2 class="wb-page__title">维修任务</h2>
        <p class="wb-page__subtitle">当前指派给本人的待接单与进行中任务</p>
      </section>
    </template>

    <!-- 代录表单放在列表下方，便于先看列表再代录 -->
    <section v-if="activeTab === 'admin'" class="wb-card">
      <h2 class="wb-page__title">代录报修</h2>
      <p class="wb-page__subtitle">用于群聊或线下报修，须关联可识别的报修学生</p>
      <el-form label-width="110px" style="margin-top: 12px" @submit.prevent>
        <el-form-item label="报修学生" :error="recordErrors.reporterId">
          <el-select v-model="recordForm.reporterId" filterable placeholder="选择学生" style="width: 260px">
            <el-option v-for="reporter in reporters" :key="reporter.accountId" :label="reporter.loginId" :value="reporter.accountId" />
          </el-select>
        </el-form-item>
        <el-form-item label="报修来源">
          <el-radio-group v-model="recordForm.source">
            <el-radio value="GROUP_CHAT">群聊报修</el-radio>
            <el-radio value="OFFLINE">线下报修</el-radio>
          </el-radio-group>
        </el-form-item>
        <el-form-item label="报修地点" :error="recordErrors.locationId">
          <el-select v-model="recordForm.locationId" placeholder="选择房间或公共区域" style="width: 320px">
            <el-option
              v-for="location in options?.locations ?? []"
              :key="location.locationId"
              :label="`${location.locationNumber}（${location.locationType === 'ROOM' ? '房间' : '公共区域'}）`"
              :value="location.locationId"
            />
          </el-select>
        </el-form-item>
        <el-form-item label="故障类别">
          <el-select v-model="recordForm.category" clearable placeholder="无法判断可选「其他」" style="width: 260px">
            <el-option v-for="category in options?.categories ?? []" :key="category" :label="category" :value="category" />
          </el-select>
        </el-form-item>
        <el-form-item label="故障描述" :error="recordErrors.description">
          <el-input v-model="recordForm.description" type="textarea" :rows="3" maxlength="4000" show-word-limit placeholder="描述故障现象和位置" />
        </el-form-item>
        <el-form-item>
          <el-button type="primary" :loading="recordSubmitting" @click="submitRecord">提交代录</el-button>
        </el-form-item>
      </el-form>
    </section>

    <el-dialog v-model="supplementDialogVisible" title="退回补充" width="480px">
      <el-input v-model="supplementForm.requestedInformation" type="textarea" :rows="4" maxlength="1000" show-word-limit placeholder="填写需要报修人补充的信息" />
      <p v-if="supplementError" class="wb-hint" style="color: var(--el-color-danger)">{{ supplementError }}</p>
      <template #footer>
        <el-button @click="supplementDialogVisible = false">取消</el-button>
        <el-button type="primary" :loading="actionBusy" @click="submitSupplement">确认退回</el-button>
      </template>
    </el-dialog>

    <el-dialog v-model="duplicateDialogVisible" title="关联重复报修" width="480px">
      <el-input v-model="duplicateForm.mainOrderNo" placeholder="填写同一地点、同一故障的主工单号" />
      <p v-if="duplicateError" class="wb-hint" style="color: var(--el-color-danger)">{{ duplicateError }}</p>
      <template #footer>
        <el-button @click="duplicateDialogVisible = false">取消</el-button>
        <el-button type="primary" :loading="actionBusy" @click="submitDuplicate">确认关联</el-button>
      </template>
    </el-dialog>

    <!-- 改派 -->
    <el-dialog v-model="reassignDialogVisible" title="改派维修人员" width="520px">
      <p class="wb-hint" style="margin-top: 0">
        <template v-if="selected?.externalRepair">
          当前为外部维修，按总包反馈登记人员安排；保存后工单保持「已转交」以外的当前安排流程。
        </template>
        <template v-else>
          站内改派后，工单回到「已安排」，原维修人员失去当前任务访问权，任务进入新维修人员的待接单列表。
        </template>
      </p>
      <el-form label-width="110px" @submit.prevent>
        <el-form-item v-if="selected?.externalRepair" label="人员安排" :error="reassignErrors.externalArrangement">
          <el-input
            v-model="reassignForm.externalArrangement"
            maxlength="1000"
            placeholder="填写总包反馈的人员安排"
          />
        </el-form-item>
        <el-form-item v-else label="新维修人员" :error="reassignErrors.workerId">
          <el-select v-model="reassignForm.workerId" placeholder="选择维修人员" style="width: 260px">
            <el-option
              v-for="worker in workers"
              :key="worker.accountId"
              :label="worker.loginId"
              :value="worker.accountId"
            />
          </el-select>
        </el-form-item>
        <el-form-item label="改派原因" :error="reassignErrors.reason">
          <el-input
            v-model="reassignForm.reason"
            type="textarea"
            :rows="2"
            maxlength="1000"
            show-word-limit
            placeholder="必填，例如：原维修人员请假，改派给陈师傅"
          />
        </el-form-item>
      </el-form>
      <template #footer>
        <el-button @click="reassignDialogVisible = false">取消</el-button>
        <el-button type="primary" :loading="reassignSubmitting" @click="submitReassign">确认改派</el-button>
      </template>
    </el-dialog>

    <!-- 调整上门时段 -->
    <el-dialog v-model="adjustDialogVisible" title="调整上门时段" width="520px">
      <p class="wb-hint" style="margin-top: 0">
        调整时段只更新安排并通知报修人，工单状态保持不变；必须填写原因。
      </p>
      <el-form label-width="110px" @submit.prevent>
        <el-form-item label="上门开始" :error="adjustErrors.startAt">
          <el-date-picker
            v-model="adjustForm.startAt"
            type="datetime"
            value-format="YYYY-MM-DDTHH:mm:ss"
            placeholder="选择开始时间"
          />
        </el-form-item>
        <el-form-item label="上门结束" :error="adjustErrors.endAt">
          <el-date-picker
            v-model="adjustForm.endAt"
            type="datetime"
            value-format="YYYY-MM-DDTHH:mm:ss"
            placeholder="选择结束时间"
          />
        </el-form-item>
        <el-form-item label="在场要求" :error="adjustErrors.attendanceRequirement">
          <el-input
            v-model="adjustForm.attendanceRequirement"
            maxlength="500"
            placeholder="例如：需要有人在寝室开门"
          />
        </el-form-item>
        <el-form-item label="调整原因" :error="adjustErrors.reason">
          <el-input
            v-model="adjustForm.reason"
            type="textarea"
            :rows="2"
            maxlength="1000"
            show-word-limit
            placeholder="必填，例如：报修人当天有课，改到下午"
          />
        </el-form-item>
      </el-form>
      <template #footer>
        <el-button @click="adjustDialogVisible = false">取消</el-button>
        <el-button type="primary" :loading="adjustSubmitting" @click="submitAdjust">保存时段</el-button>
      </template>
    </el-dialog>

    <!-- 外部维修代录进展 -->
    <el-dialog v-model="externalProgressDialogVisible" title="代录外部维修进展" width="520px">
      <p class="wb-hint" style="margin-top: 0">公开进展学生可见；内部协调记录仅授权宿管可见。</p>
      <el-form label-width="110px" @submit.prevent>
        <el-form-item label="公开进展">
          <el-input
            v-model="externalProgressForm.publicProgress"
            type="textarea"
            :rows="2"
            maxlength="4000"
            placeholder="例如：总包反馈已到场排查"
          />
        </el-form-item>
        <el-form-item label="内部协调记录">
          <el-input
            v-model="externalProgressForm.internalNotes"
            type="textarea"
            :rows="2"
            maxlength="4000"
            placeholder="仅宿管可见，选填"
          />
        </el-form-item>
      </el-form>
      <p v-if="externalProgressError" class="wb-hint" style="color: var(--el-color-danger)">
        {{ externalProgressError }}
      </p>
      <template #footer>
        <el-button @click="externalProgressDialogVisible = false">取消</el-button>
        <el-button type="primary" :loading="externalProgressSubmitting" @click="submitExternalProgress">保存进展</el-button>
      </template>
    </el-dialog>

    <!-- 外部维修登记受阻 -->
    <el-dialog v-model="externalObstructionDialogVisible" title="登记外部维修受阻" width="520px">
      <p class="wb-hint" style="margin-top: 0">受阻时工单状态保持不变，须填写原因和下一步。</p>
      <el-form label-width="110px" @submit.prevent>
        <el-form-item label="受阻原因">
          <el-input
            v-model="externalObstructionForm.reason"
            maxlength="1000"
            placeholder="例如：入室受阻、缺配件、时段不便"
          />
        </el-form-item>
        <el-form-item label="下一步">
          <el-input
            v-model="externalObstructionForm.nextStep"
            maxlength="1000"
            placeholder="例如：明天上午再上门"
          />
        </el-form-item>
      </el-form>
      <p v-if="externalObstructionError" class="wb-hint" style="color: var(--el-color-danger)">
        {{ externalObstructionError }}
      </p>
      <template #footer>
        <el-button @click="externalObstructionDialogVisible = false">取消</el-button>
        <el-button type="primary" :loading="externalObstructionSubmitting" @click="submitExternalObstruction">
          保存受阻记录
        </el-button>
      </template>
    </el-dialog>

    <!-- 外部维修代录完工结果（T45 完工照片可选） -->
    <el-dialog v-model="externalCompletionDialogVisible" title="代录外部维修完工" width="600px">
      <p class="wb-hint" style="margin-top: 0">完工后工单进入「待验收」；照片选填，未上传照片也可以提交。</p>
      <el-form label-width="110px" @submit.prevent>
        <el-form-item label="维修结果">
          <el-input
            v-model="externalCompletionForm.repairResult"
            type="textarea"
            :rows="3"
            maxlength="4000"
            show-word-limit
            placeholder="说明修了什么，例如：更换软管并拧紧密封"
          />
        </el-form-item>
        <el-form-item label="完工照片">
          <PhotoUploader
            v-model="externalCompletionPhotos"
            :upload="uploadResultPhoto"
            label="完工照片（选填）"
          />
        </el-form-item>
      </el-form>
      <p v-if="externalCompletionError" class="wb-hint" style="color: var(--el-color-danger)">
        {{ externalCompletionError }}
      </p>
      <template #footer>
        <el-button @click="externalCompletionDialogVisible = false">取消</el-button>
        <el-button
          type="primary"
          :loading="externalCompletionSubmitting"
          @click="submitExternalCompletion"
        >
          提交完工结果
        </el-button>
      </template>
    </el-dialog>
  </div>
</template>
