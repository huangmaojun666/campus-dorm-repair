<script setup lang="ts">
import { computed, onMounted, reactive, ref } from 'vue'
import { ElMessage } from 'element-plus'
import { staffApi } from './workbench/staffApi'
import { isConflict, toErrorMessage } from './workbench/api'
import {
  canComplete,
  canRecordObstruction,
  canRecordProgress,
  formatDateTime,
  formatLocation,
  STATUS_LABELS,
  type RepairTaskItem,
} from './workbench/types'
import EmptyState from '../../shared/components/EmptyState.vue'
import PhotoUploader, { type UploadedPhoto } from '../../shared/components/PhotoUploader.vue'
import StatusBadge from '../../shared/components/StatusBadge.vue'

const loading = ref(false)
const tasks = ref<RepairTaskItem[]>([])
const selected = ref<RepairTaskItem | null>(null)
const pendingOnly = ref(false)

const progressForm = reactive({ publicProgress: '', internalNotes: '' })
const progressError = ref('')

const obstructionForm = reactive({ reason: '', nextStep: '' })
const obstructionError = ref('')

const completionForm = reactive({ repairResult: '' })
const completionPhotos = ref<UploadedPhoto[]>([])
const completionError = ref('')

const submitting = ref(false)

const currentStatus = computed(() => selected.value?.status ?? null)

async function loadTasks() {
  loading.value = true
  try {
    const page = await staffApi.listMyTasks({ pendingOnly: pendingOnly.value })
    tasks.value = page.items
    if (selected.value) {
      const latest = tasks.value.find((task) => task.orderNo === selected.value?.orderNo)
      selected.value = latest ?? null
    }
  } catch (error) {
    ElMessage.error(toErrorMessage(error, '任务列表加载失败'))
  } finally {
    loading.value = false
  }
}

function selectTask(task: RepairTaskItem) {
  resetCompletionPhotos()
  selected.value = task
  progressForm.publicProgress = ''
  progressForm.internalNotes = ''
  obstructionForm.reason = ''
  obstructionForm.nextStep = ''
  completionForm.repairResult = ''
  progressError.value = ''
  obstructionError.value = ''
  completionError.value = ''
}

function resetCompletionPhotos() {
  for (const photo of completionPhotos.value) URL.revokeObjectURL(photo.previewUrl)
  completionPhotos.value = []
}

async function uploadResultPhoto(file: File): Promise<{ uploadRef: string }> {
  const result = await staffApi.uploadAttachment(file, 'RESULT_PHOTO')
  return { uploadRef: result.uploadRef }
}

async function run(action: () => Promise<void>, fallback: string) {
  if (submitting.value) return
  submitting.value = true
  try {
    await action()
    await loadTasks()
  } catch (error) {
    if (isConflict(error)) {
      ElMessage.warning('任务状态已变化，已刷新列表')
      await loadTasks()
      return
    }
    ElMessage.error(toErrorMessage(error, fallback))
  } finally {
    submitting.value = false
  }
}

function claim() {
  if (!selected.value) return
  const task = selected.value
  void run(async () => {
    const change = await staffApi.claimTask(task.orderNo, task.roundNo, task.version)
    ElMessage.success(`已接单，工单进入「${STATUS_LABELS[change.status]}」`)
  }, '接单失败')
}

function submitProgress() {
  if (!selected.value) return
  if (!progressForm.publicProgress.trim() && !progressForm.internalNotes.trim()) {
    progressError.value = '请至少填写公开进展或内部协调记录'
    return
  }
  const task = selected.value
  progressError.value = ''
  void run(async () => {
    await staffApi.recordProgress(task.orderNo, task.roundNo, {
      expectedVersion: task.version,
      publicProgress: progressForm.publicProgress.trim() || null,
      internalNotes: progressForm.internalNotes.trim() || null,
    } as never)
    ElMessage.success('进展已保存，状态保持维修中')
  }, '保存进展失败')
}

function submitObstruction() {
  if (!selected.value) return
  if (!obstructionForm.reason.trim() || !obstructionForm.nextStep.trim()) {
    obstructionError.value = '受阻原因与下一步都必须填写'
    return
  }
  const task = selected.value
  obstructionError.value = ''
  void run(async () => {
    await staffApi.recordObstruction(task.orderNo, task.roundNo, {
      expectedVersion: task.version,
      reason: obstructionForm.reason.trim(),
      nextStep: obstructionForm.nextStep.trim(),
    })
    ElMessage.success('受阻情况已登记，状态保持不变')
  }, '登记受阻失败')
}

function submitCompletion() {
  if (!selected.value) return
  if (!completionForm.repairResult.trim()) {
    completionError.value = '请填写维修结果'
    return
  }
  const photoRefs = completionPhotos.value.map((item) => item.uploadRef)
  const task = selected.value
  completionError.value = ''
  void run(async () => {
    const change = await staffApi.completeRepair(task.orderNo, task.roundNo, {
      expectedVersion: task.version,
      repairResult: completionForm.repairResult.trim(),
      photoRefs: photoRefs.length ? photoRefs : null,
    })
    ElMessage.success(`完工已提交，工单进入「${STATUS_LABELS[change.status]}」`)
    completionForm.repairResult = ''
    resetCompletionPhotos()
  }, '提交完工失败')
}

onMounted(loadTasks)
</script>

<template>
  <div class="wb-page">
    <header class="wb-page__header">
      <div>
        <h1 class="wb-page__title">我的任务</h1>
        <p class="wb-page__subtitle">当前指派给本人的维修任务</p>
      </div>
      <div class="wb-toolbar">
        <el-checkbox v-model="pendingOnly" @change="loadTasks">只看待接单</el-checkbox>
        <el-button @click="loadTasks">刷新</el-button>
      </div>
    </header>

    <section class="wb-card">
      <el-table
        v-loading="loading"
        :data="tasks"
        row-key="orderNo"
        highlight-current-row
        @row-click="selectTask"
      >
        <template #empty>
          <EmptyState icon="inbox" title="暂无任务" description="当前没有指派给你的任务" />
        </template>
        <el-table-column prop="orderNo" label="工单号" width="160" />
        <el-table-column label="地点" min-width="200">
          <template #default="{ row }">{{ formatLocation(row.location) }}</template>
        </el-table-column>
        <el-table-column label="状态" width="140">
          <template #default="{ row }">
            <StatusBadge :status="row.status" />
          </template>
        </el-table-column>
        <el-table-column label="上门时段" min-width="220">
          <template #default="{ row }">
            {{ formatDateTime(row.visit.startAt) }} 至 {{ formatDateTime(row.visit.endAt) }}
          </template>
        </el-table-column>
      </el-table>
    </section>

    <section v-if="selected" class="wb-card">
      <div class="wb-page__header">
        <div>
          <h2 class="wb-page__title">{{ selected.orderNo }}</h2>
          <p class="wb-page__subtitle">
            {{ formatLocation(selected.location) }} · 第 {{ selected.roundNo }} 轮
          </p>
        </div>
        <StatusBadge :status="selected.status" />
      </div>

      <el-descriptions :column="2" border style="margin-top: 16px">
        <el-descriptions-item label="故障类别">{{ selected.category ?? '未填写' }}</el-descriptions-item>
        <el-descriptions-item label="在场要求">{{ selected.visit.attendanceRequirement }}</el-descriptions-item>
        <el-descriptions-item label="故障描述" :span="2">{{ selected.description }}</el-descriptions-item>
      </el-descriptions>

      <div v-if="currentStatus === 'SCHEDULED'" class="wb-actions" style="margin-top: 16px">
        <el-button type="primary" :loading="submitting" @click="claim">接单</el-button>
      </div>

      <template v-if="currentStatus && canRecordProgress(currentStatus)">
        <el-divider content-position="left">登记进展</el-divider>
        <el-form label-width="110px" @submit.prevent>
          <el-form-item label="公开进展" :error="progressError">
            <el-input v-model="progressForm.publicProgress" type="textarea" :rows="2" maxlength="4000" placeholder="学生可见，例如：已到达现场，正在排查" />
          </el-form-item>
          <el-form-item label="内部协调记录">
            <el-input v-model="progressForm.internalNotes" type="textarea" :rows="2" maxlength="4000" placeholder="仅宿管可见，选填" />
          </el-form-item>
          <el-form-item>
            <el-button :loading="submitting" @click="submitProgress">保存进展</el-button>
          </el-form-item>
        </el-form>
      </template>

      <template v-if="currentStatus && canRecordObstruction(currentStatus)">
        <el-divider content-position="left">登记受阻</el-divider>
        <el-form label-width="110px" @submit.prevent>
          <el-form-item label="受阻原因" :error="obstructionError">
            <el-input v-model="obstructionForm.reason" maxlength="1000" placeholder="例如：入室受阻、缺配件、时段不便" />
          </el-form-item>
          <el-form-item label="下一步">
            <el-input v-model="obstructionForm.nextStep" maxlength="1000" placeholder="例如：明天上午再上门" />
          </el-form-item>
          <el-form-item>
            <el-button :loading="submitting" @click="submitObstruction">保存受阻记录</el-button>
          </el-form-item>
        </el-form>
      </template>

      <template v-if="currentStatus && canComplete(currentStatus)">
        <el-divider content-position="left">提交完工</el-divider>
        <el-form label-width="110px" @submit.prevent>
          <el-form-item label="维修结果" :error="completionError">
            <el-input v-model="completionForm.repairResult" type="textarea" :rows="3" maxlength="4000" show-word-limit placeholder="说明修了什么，例如：更换软管并拧紧密封" />
          </el-form-item>
          <el-form-item label="完工照片">
            <PhotoUploader v-model="completionPhotos" :upload="uploadResultPhoto" label="完工照片（选填）" />
          </el-form-item>
          <el-form-item>
            <el-button type="primary" :loading="submitting" @click="submitCompletion">提交完工结果</el-button>
          </el-form-item>
        </el-form>
      </template>
    </section>
  </div>
</template>
