<script setup lang="ts">
import { computed, onMounted, ref } from 'vue'
import { useRoute, useRouter } from 'vue-router'
import { ElMessage } from 'element-plus'
import AppIcon from '../../../shared/components/AppIcon.vue'
import StatusBadge from '../../../shared/components/StatusBadge.vue'
import EmptyState from '../../../shared/components/EmptyState.vue'
import PhotoLightbox from '../../../shared/components/PhotoLightbox.vue'
import OrderTimeline from '../components/OrderTimeline.vue'
import {
  ROLE_LABELS,
  formatDateTime,
  formatFileSize,
  formatLocation,
  formatVisit,
  statusLabel,
} from '../../../shared/display'
import { fieldErrorsOf, isConflict, toErrorMessage } from '../../../shared/http'
import { studentApi } from '../api/studentApi'
import type { AcceptanceRequest, AttachmentSummary, WorkOrderDetail } from '../api/types'

const route = useRoute()
const router = useRouter()

const loading = ref(true)
const error = ref('')
const detail = ref<WorkOrderDetail | null>(null)
const preview = ref<{ src: string; alt: string } | null>(null)

/** 分轮维修结果：轮次 → 结果（含公开结果与共享照片）。 */
type RoundResult = { repairResult: string; completedAt: string; photos: AttachmentSummary[] }
const results = ref<Record<number, RoundResult>>({})
const resultRound = ref<number | null>(null)
const resultLoading = ref(false)
const result = computed(() => (resultRound.value == null ? null : results.value[resultRound.value] ?? null))
const resultRounds = computed(() => Object.keys(results.value).map(Number).sort((a, b) => b - a))

/** 补充信息表单 */
const supplementText = ref('')
const supplementError = ref('')
const supplementSubmitting = ref(false)
const supplementStale = ref(false)

/** 验收表单 */
const acceptanceMode = ref<'FIXED' | 'NOT_FIXED' | null>(null)
const notFixedReason = ref('')
const acceptanceError = ref('')
const acceptanceFieldError = ref('')
const acceptanceSubmitting = ref(false)
const acceptanceStale = ref(false)

/** 评价表单 */
const ratingScore = ref(0)
const ratingComment = ref('')
const ratingError = ref('')
const ratingFieldError = ref('')
const ratingSubmitting = ref(false)
const ratingStale = ref(false)

const orderNo = computed(() => String(route.params.orderNo ?? ''))
const isShared = computed(() => detail.value?.visibility === 'SHARED')
const isClosed = computed(() => detail.value?.status === 'CLOSED')
const isOverdue = computed(() => detail.value?.acceptanceOverdue === true)
const canSupplement = computed(
  () => !isShared.value && detail.value?.status === 'PENDING_SUPPLEMENT' && !!detail.value?.requestedInformation,
)
const canAccept = computed(() => detail.value?.canAccept === true && detail.value?.status === 'PENDING_ACCEPTANCE')
const canRate = computed(
  () => !isShared.value && detail.value?.status === 'CLOSED' && !detail.value?.rating && detail.value?.version != null,
)
const canRelapse = computed(() => !isShared.value && detail.value?.status === 'CLOSED')

const faultPhotos = computed(() => (detail.value?.attachments ?? []).filter((a) => a.purpose === 'FAULT_PHOTO'))

function attachmentSrc(item: AttachmentSummary): string {
  return studentApi.attachmentUrl(item.attachmentId)
}

function openPreview(item: AttachmentSummary, label: string): void {
  preview.value = { src: attachmentSrc(item), alt: label }
}

async function loadResults(data: WorkOrderDetail): Promise<void> {
  const rounds = new Set<number>()
  for (const entry of data.timeline) {
    if (entry.result || entry.operationType === 'COMPLETE') rounds.add(entry.roundNo)
  }
  if (data.status === 'PENDING_ACCEPTANCE' || data.status === 'CLOSED') rounds.add(data.roundNo)
  if (!rounds.size) {
    results.value = {}
    resultRound.value = null
    return
  }
  resultLoading.value = true
  const targetNo = data.mainOrderNo ?? data.orderNo
  try {
    const loaded = await Promise.all(
      [...rounds].map(async (roundNo) => {
        try {
          const res = await studentApi.getRepairResult(targetNo, roundNo)
          return [roundNo, { repairResult: res.repairResult, completedAt: res.completedAt, photos: res.photos }] as const
        } catch {
          // 该轮尚无维修结果
          return null
        }
      }),
    )
    const map: Record<number, RoundResult> = {}
    for (const item of loaded) {
      if (item) map[item[0]] = item[1]
    }
    results.value = map
    const available = Object.keys(map).map(Number).sort((a, b) => b - a)
    if (resultRound.value == null || !map[resultRound.value]) {
      resultRound.value = available[0] ?? null
    }
  } finally {
    resultLoading.value = false
  }
}

function selectResultRound(roundNo: number): void {
  resultRound.value = roundNo
}

async function load(showLoading = true): Promise<void> {
  if (showLoading) loading.value = true
  error.value = ''
  try {
    const data = await studentApi.getWorkOrder(orderNo.value)
    detail.value = data
    await loadResults(data)
  } catch (err) {
    error.value = toErrorMessage(err, '工单详情加载失败')
    detail.value = null
  } finally {
    loading.value = false
  }
}

/** 版本或状态冲突：提示刷新并保留已填内容。 */
function handleConflict(err: unknown, stale: { value: boolean }, fallback: string): string {
  if (isConflict(err)) {
    stale.value = true
    return '工单状态已变化，请刷新后查看最新进度'
  }
  return toErrorMessage(err, fallback)
}

async function submitSupplement(): Promise<void> {
  if (!detail.value || detail.value.version == null) return
  supplementError.value = ''
  if (!supplementText.value.trim()) {
    supplementError.value = '请填写补充信息'
    return
  }
  supplementSubmitting.value = true
  try {
    const change = await studentApi.submitSupplement(detail.value.orderNo, {
      expectedVersion: detail.value.version,
      supplementalInformation: supplementText.value.trim(),
    })
    ElMessage({ message: `已补充，工单 ${change.orderNo} 回到「待受理」`, type: 'success', customClass: 'glass-toast' })
    supplementText.value = ''
    supplementStale.value = false
    await load(false)
  } catch (err) {
    const fields = fieldErrorsOf(err)
    supplementError.value = fields.supplementalInformation ?? handleConflict(err, supplementStale, '补充失败，请稍后重试')
  } finally {
    supplementSubmitting.value = false
  }
}

function chooseAcceptance(mode: 'FIXED' | 'NOT_FIXED'): void {
  acceptanceMode.value = mode
  acceptanceError.value = ''
  acceptanceFieldError.value = ''
}

async function submitAcceptance(): Promise<void> {
  if (!detail.value || detail.value.version == null || !acceptanceMode.value) return
  acceptanceError.value = ''
  acceptanceFieldError.value = ''
  if (acceptanceMode.value === 'NOT_FIXED' && !notFixedReason.value.trim()) {
    acceptanceFieldError.value = '请填写未修好的原因'
    return
  }
  acceptanceSubmitting.value = true
  try {
    const expectedVersion = detail.value.version
    const roundNo = detail.value.roundNo
    const payload: AcceptanceRequest =
      acceptanceMode.value === 'FIXED'
        ? { expectedVersion, outcome: 'FIXED', reason: null }
        : { expectedVersion, outcome: 'NOT_FIXED', reason: notFixedReason.value.trim() }
    const change = await studentApi.submitAcceptance(detail.value.orderNo, roundNo, payload)
    ElMessage({
      message:
        acceptanceMode.value === 'FIXED'
          ? `已确认修好，工单 ${change.orderNo} 已关闭`
          : `已反馈未修好，进入第 ${change.roundNo} 轮`,
      type: 'success',
      customClass: 'glass-toast',
    })
    acceptanceMode.value = null
    notFixedReason.value = ''
    acceptanceStale.value = false
    await load(false)
  } catch (err) {
    const fields = fieldErrorsOf(err)
    acceptanceFieldError.value = fields.reason ?? ''
    acceptanceError.value = fields.reason ? '' : handleConflict(err, acceptanceStale, '提交失败，请稍后重试')
  } finally {
    acceptanceSubmitting.value = false
  }
}

function deferAcceptance(): void {
  ElMessage({ message: '已保留验收入口，可稍后在详情中继续验收', type: 'info', customClass: 'glass-toast' })
  void router.push('/orders?tab=PENDING_ACCEPTANCE')
}

async function submitRating(): Promise<void> {
  if (!detail.value || detail.value.version == null) return
  ratingError.value = ''
  ratingFieldError.value = ''
  if (ratingScore.value < 1 || ratingScore.value > 5) {
    ratingFieldError.value = '请选择 1–5 星'
    return
  }
  ratingSubmitting.value = true
  try {
    await studentApi.submitRating(detail.value.orderNo, {
      expectedVersion: detail.value.version,
      score: ratingScore.value,
      comment: ratingComment.value.trim() || null,
    })
    ElMessage({ message: '评价已提交', type: 'success', customClass: 'glass-toast' })
    ratingComment.value = ''
    ratingStale.value = false
    await load(false)
  } catch (err) {
    const fields = fieldErrorsOf(err)
    ratingFieldError.value = fields.score ?? ''
    ratingError.value = fields.score ? '' : handleConflict(err, ratingStale, '评价失败，请稍后重试')
  } finally {
    ratingSubmitting.value = false
  }
}

onMounted(() => load())
</script>

<template>
  <div class="detail-page">
    <RouterLink to="/orders" class="link">
      <AppIcon name="arrow-left" :size="14" />
      <span>返回我的报修</span>
    </RouterLink>

    <div v-if="loading" class="glass-card glass-card--lg detail-loading">
      <div class="skeleton" style="height: 36px; width: 50%" />
      <div class="skeleton" style="height: 96px" />
      <div class="skeleton" style="height: 180px" />
    </div>

    <div v-else-if="error || !detail" class="glass-card glass-card--md">
      <EmptyState icon="alert" tone="danger" title="无法加载工单" :description="error || '工单不存在或不可见'">
        <button type="button" class="btn btn--ghost btn--sm" @click="load()">
          <AppIcon name="refresh" :size="14" />
          <span>重试</span>
        </button>
        <RouterLink to="/orders" class="btn btn--ghost btn--sm">返回列表</RouterLink>
      </EmptyState>
    </div>

    <template v-else>
      <!-- 顶部概览 -->
      <section class="glass-card glass-card--lg detail-hero">
        <div class="detail-hero__top">
          <div>
            <p class="detail-hero__label">工单号</p>
            <h1 class="mono">{{ detail.orderNo }}</h1>
          </div>
          <StatusBadge :status="detail.sharedStatus ?? detail.status" :overdue="detail.acceptanceOverdue" />
        </div>

        <div class="detail-hero__location">
          <AppIcon name="map-pin" :size="18" />
          <span>{{ formatLocation(detail.location) }}</span>
          <span class="detail-hero__type">{{ detail.location.locationType === 'ROOM' ? '房间' : '公共区域' }}</span>
        </div>

        <div class="detail-hero__next">
          <span class="detail-hero__next-label">下一步</span>
          <span>{{ detail.nextStep }}</span>
        </div>

        <dl class="detail-meta">
          <div>
            <dt>当前状态</dt>
            <dd>{{ statusLabel(detail.sharedStatus ?? detail.status) }}</dd>
          </div>
          <div>
            <dt>当前轮次</dt>
            <dd>第 {{ detail.roundNo }} 轮</dd>
          </div>
          <div>
            <dt>负责角色</dt>
            <dd>{{ detail.responsibleRole ? ROLE_LABELS[detail.responsibleRole] : '—' }}</dd>
          </div>
          <div>
            <dt>最近更新</dt>
            <dd>{{ formatDateTime(detail.updatedAt) }}</dd>
          </div>
        </dl>
      </section>

      <!-- 验收超时提示 -->
      <p v-if="isOverdue" class="callout callout--danger" role="status">
        <AppIcon name="alert" :size="16" class="callout__icon" />
        <span class="callout__body"><strong class="callout__title">验收已超时：</strong>请尽快确认是否修好</span>
      </p>

      <!-- 关联重复单：共享进度提示 -->
      <p v-if="isShared" class="callout callout--info" role="status">
        <AppIcon name="info" :size="16" class="callout__icon" />
        <span class="callout__body">
          <strong class="callout__title">已关联至主工单</strong>
          <span v-if="detail.mainOrderNo" class="mono"> {{ detail.mainOrderNo }}</span>
          <template v-if="detail.sharedStatus">，当前共享状态：{{ statusLabel(detail.sharedStatus) }}</template>
        </span>
      </p>

      <!-- 待补充：补充事项与表单 -->
      <section v-if="canSupplement" class="glass-card glass-card--lg detail-section">
        <header class="detail-section__head">
          <h2><AppIcon name="edit" :size="18" />需要补充信息</h2>
        </header>
        <div class="callout callout--warning">
          <AppIcon name="info" :size="16" class="callout__icon" />
          <span class="callout__body"><strong class="callout__title">宿管要求：</strong>{{ detail.requestedInformation }}</span>
        </div>
        <div class="field">
          <label class="field__label" for="supplement">
            <span>补充内容</span>
            <small>{{ supplementText.length }}/4000</small>
          </label>
          <textarea
            id="supplement"
            v-model="supplementText"
            class="textarea"
            :class="{ 'textarea--invalid': !!supplementError }"
            maxlength="4000"
            placeholder="请补充故障位置、现象等详细信息"
            :aria-invalid="!!supplementError"
            @input="supplementError = ''"
          />
          <span v-if="supplementError" class="field__error" role="alert">{{ supplementError }}</span>
        </div>
        <p v-if="supplementStale" class="callout callout--warning" role="alert">
          <AppIcon name="alert" :size="16" class="callout__icon" />
          <span class="callout__body">工单状态已变化，请刷新后查看最新进度</span>
        </p>
        <div class="detail-actions">
          <button type="button" class="btn btn--primary" :disabled="supplementSubmitting" @click="submitSupplement">
            <AppIcon v-if="supplementSubmitting" name="refresh" :size="15" class="spin" />
            <AppIcon v-else name="send" :size="15" />
            <span>{{ supplementSubmitting ? '提交中…' : '提交补充' }}</span>
          </button>
          <button type="button" class="btn btn--ghost" :disabled="supplementSubmitting" @click="load(false)">
            <AppIcon name="refresh" :size="15" />
            <span>刷新状态</span>
          </button>
        </div>
      </section>

      <!-- 故障信息 -->
      <section v-if="!isShared" class="glass-card glass-card--lg detail-section">
        <header class="detail-section__head">
          <h2><AppIcon name="info" :size="18" />故障信息</h2>
        </header>
        <dl class="detail-grid">
          <div>
            <dt>故障类别</dt>
            <dd>{{ detail.category ?? '未填写' }}</dd>
          </div>
          <div>
            <dt>报修时间</dt>
            <dd>{{ formatDateTime(detail.createdAt) }}</dd>
          </div>
          <div v-if="detail.originalOrderNo">
            <dt>关联原工单</dt>
            <dd class="mono">{{ detail.originalOrderNo }}</dd>
          </div>
          <div v-if="detail.visit" class="detail-grid__full">
            <dt>预计上门时段</dt>
            <dd>
              <span class="detail-visit">
                <AppIcon name="clock" :size="15" />
                {{ formatVisit(detail.visit.startAt, detail.visit.endAt) }}
              </span>
              <span class="detail-visit__req">在场要求：{{ detail.visit.attendanceRequirement }}</span>
            </dd>
          </div>
          <div v-if="detail.dispatchPath === 'EXTERNAL' && !detail.visit" class="detail-grid__full">
            <dt>预计上门时段</dt>
            <dd><span class="badge badge--info">待安排</span></dd>
          </div>
          <div class="detail-grid__full">
            <dt>故障描述</dt>
            <dd class="detail-pre">{{ detail.description ?? '—' }}</dd>
          </div>
        </dl>

        <div class="detail-photos">
          <p class="detail-photos__title">故障照片</p>
          <p v-if="!faultPhotos.length" class="detail-photos__empty">无附件</p>
          <div v-else class="detail-photos__grid">
            <button
              v-for="(item, index) in faultPhotos"
              :key="item.attachmentId"
              type="button"
              class="photo-thumb"
              :aria-label="`查看故障照片 ${index + 1}`"
              @click="openPreview(item, `故障照片 ${index + 1}`)"
            >
              <img :src="attachmentSrc(item)" :alt="`故障照片 ${index + 1}`" loading="lazy" />
              <span class="photo-thumb__meta">{{ formatFileSize(item.byteCount) }}</span>
            </button>
          </div>
        </div>
      </section>

      <!-- 维修结果与验收 -->
      <section
        v-if="resultRounds.length || resultLoading || detail.status === 'PENDING_ACCEPTANCE' || detail.status === 'PENDING_REWORK' || isClosed"
        class="glass-card glass-card--lg detail-section"
      >
        <header class="detail-section__head">
          <h2><AppIcon name="wrench2" :size="18" />维修结果</h2>
          <span v-if="resultRound" class="detail-section__tag">第 {{ resultRound }} 轮</span>
          <span v-else-if="detail.roundNo && !isShared" class="detail-section__tag">第 {{ detail.roundNo }} 轮</span>
        </header>

        <div v-if="resultRounds.length > 1" class="seg result-rounds" role="tablist" aria-label="维修轮次">
          <button
            v-for="roundNo in resultRounds"
            :key="roundNo"
            type="button"
            role="tab"
            class="seg__item"
            :class="{ 'seg__item--active': resultRound === roundNo }"
            :aria-selected="resultRound === roundNo"
            @click="selectResultRound(roundNo)"
          >
            第 {{ roundNo }} 轮
          </button>
        </div>

        <template v-if="result">
          <p class="detail-result">{{ result.repairResult }}</p>
          <p class="detail-result__time">完工时间：{{ formatDateTime(result.completedAt) }}</p>
          <div v-if="result.photos.length" class="detail-photos__grid">
            <button
              v-for="(item, index) in result.photos"
              :key="item.attachmentId"
              type="button"
              class="photo-thumb"
              :aria-label="`查看维修结果照片 ${index + 1}`"
              @click="openPreview(item, `维修结果照片 ${index + 1}`)"
            >
              <img :src="attachmentSrc(item)" :alt="`维修结果照片 ${index + 1}`" loading="lazy" />
              <span class="photo-thumb__meta">{{ formatFileSize(item.byteCount) }}</span>
            </button>
          </div>
        </template>
        <p v-else-if="resultLoading" class="detail-photos__empty">正在加载维修结果…</p>
        <p v-else class="detail-photos__empty">当前轮次尚无维修结果</p>

        <!-- 主单报修人验收 -->
        <template v-if="canAccept">
          <div class="detail-accept">
            <p class="detail-accept__ask">这次修好了吗？</p>
            <div class="detail-accept__choices">
              <button
                type="button"
                class="accept-choice"
                :class="{ 'accept-choice--active': acceptanceMode === 'FIXED' }"
                :aria-pressed="acceptanceMode === 'FIXED'"
                @click="chooseAcceptance('FIXED')"
              >
                <span class="accept-choice__icon accept-choice__icon--ok"><AppIcon name="check" :size="20" :stroke-width="2.6" /></span>
                <span>
                  <strong>已修好</strong>
                  <small>确认后工单关闭</small>
                </span>
              </button>
              <button
                type="button"
                class="accept-choice"
                :class="{ 'accept-choice--active': acceptanceMode === 'NOT_FIXED' }"
                :aria-pressed="acceptanceMode === 'NOT_FIXED'"
                @click="chooseAcceptance('NOT_FIXED')"
              >
                <span class="accept-choice__icon accept-choice__icon--bad"><AppIcon name="close" :size="20" :stroke-width="2.6" /></span>
                <span>
                  <strong>未修好</strong>
                  <small>填写原因并申请返修</small>
                </span>
              </button>
            </div>

            <div v-if="acceptanceMode === 'NOT_FIXED'" class="field">
              <label class="field__label" for="not-fixed-reason">未修好的原因</label>
              <textarea
                id="not-fixed-reason"
                v-model="notFixedReason"
                class="textarea"
                :class="{ 'textarea--invalid': !!acceptanceFieldError }"
                maxlength="1000"
                placeholder="请说明仍存在的问题，便于维修人员返修"
                :aria-invalid="!!acceptanceFieldError"
                @input="acceptanceFieldError = ''"
              />
              <span v-if="acceptanceFieldError" class="field__error" role="alert">{{ acceptanceFieldError }}</span>
            </div>

            <p v-if="acceptanceError" class="callout callout--danger" role="alert">
              <AppIcon name="alert" :size="16" class="callout__icon" />
              <span class="callout__body">{{ acceptanceError }}</span>
            </p>

            <div class="detail-actions">
              <button
                v-if="acceptanceMode"
                type="button"
                class="btn"
                :class="acceptanceMode === 'NOT_FIXED' ? 'btn--danger-solid' : 'btn--success'"
                :disabled="acceptanceSubmitting"
                @click="submitAcceptance"
              >
                <AppIcon v-if="acceptanceSubmitting" name="refresh" :size="15" class="spin" />
                <span>{{ acceptanceMode === 'NOT_FIXED' ? '提交返修' : '确认修好' }}</span>
              </button>
              <button type="button" class="btn btn--ghost" :disabled="acceptanceSubmitting" @click="deferAcceptance">
                <AppIcon name="clock" :size="15" />
                <span>稍后验收</span>
              </button>
              <span v-if="!acceptanceMode" class="detail-accept__hint">请选择上方验收结果</span>
            </div>
          </div>
        </template>
      </section>

      <!-- 已关闭：复发报修入口与评价 -->
      <section v-if="isClosed && !isShared" class="glass-card glass-card--lg detail-section">
        <header class="detail-section__head">
          <h2><AppIcon name="star" :size="18" />维修评价</h2>
        </header>

        <div v-if="detail.rating" class="rating-result">
          <div class="rating-result__score">
            <span class="stars" aria-hidden="true">
              <AppIcon
                v-for="n in 5"
                :key="n"
                name="star"
                :size="20"
                :class="n <= detail.rating.score ? 'star star--on' : 'star'"
              />
            </span>
            <strong>{{ detail.rating.score }} 星</strong>
            <span class="rating-result__time">{{ formatDateTime(detail.rating.submittedAt) }}</span>
          </div>
          <p v-if="detail.rating.comment" class="rating-result__comment">{{ detail.rating.comment }}</p>
        </div>

        <div v-else-if="canRate" class="rating-form">
          <div class="field">
            <span class="field__label">评分</span>
            <div class="star-picker" role="radiogroup" aria-label="评分">
              <button
                v-for="n in 5"
                :key="n"
                type="button"
                role="radio"
                class="star-btn"
                :aria-checked="ratingScore === n"
                :aria-label="`${n} 星`"
                @click="ratingScore = n; ratingFieldError = ''"
              >
                <AppIcon name="star" :size="28" :class="n <= ratingScore ? 'star star--on' : 'star'" />
              </button>
              <span class="star-picker__label">{{ ratingScore ? `${ratingScore} 星` : '请选择' }}</span>
            </div>
            <span v-if="ratingFieldError" class="field__error" role="alert">{{ ratingFieldError }}</span>
          </div>
          <div class="field">
            <label class="field__label" for="rating-comment">
              <span>评价内容（选填）</span>
              <small>{{ ratingComment.length }}/1000</small>
            </label>
            <textarea
              id="rating-comment"
              v-model="ratingComment"
              class="textarea"
              maxlength="1000"
              placeholder="说说本次维修体验"
            />
          </div>
          <p v-if="ratingError" class="callout callout--danger" role="alert">
            <AppIcon name="alert" :size="16" class="callout__icon" />
            <span class="callout__body">{{ ratingError }}</span>
          </p>
          <div class="detail-actions">
            <button type="button" class="btn btn--primary" :disabled="ratingSubmitting" @click="submitRating">
              <AppIcon v-if="ratingSubmitting" name="refresh" :size="15" class="spin" />
              <span>{{ ratingSubmitting ? '提交中…' : '提交评价' }}</span>
            </button>
          </div>
        </div>
      </section>

      <!-- 复发报修入口 -->
      <section v-if="canRelapse" class="glass-card glass-card--md detail-relapse">
        <div>
          <p class="detail-relapse__title">故障又出现了？</p>
          <p class="detail-relapse__desc">提交后会生成新工单，并关联本工单</p>
        </div>
        <RouterLink :to="{ path: '/repair', query: { original: detail.orderNo } }" class="btn btn--ghost btn--sm">
          <AppIcon name="refresh" :size="15" />
          <span>申请复发报修</span>
        </RouterLink>
      </section>

      <!-- 处理时间线 -->
      <section class="glass-card glass-card--lg detail-section">
        <header class="detail-section__head">
          <h2><AppIcon name="clock" :size="18" />处理进度</h2>
          <button type="button" class="link" @click="load(false)">
            <AppIcon name="refresh" :size="14" />
            <span>刷新</span>
          </button>
        </header>
        <OrderTimeline :entries="detail.timeline" :shared="isShared" />
      </section>
    </template>

    <PhotoLightbox v-if="preview" :src="preview.src" :alt="preview.alt" @close="preview = null" />
  </div>
</template>

<style scoped>
.detail-page {
  max-width: 860px;
  margin: 0 auto;
  display: flex;
  flex-direction: column;
  gap: 16px;
}

.detail-loading {
  display: flex;
  flex-direction: column;
  gap: 16px;
}

.detail-hero {
  display: flex;
  flex-direction: column;
  gap: 14px;
  background:
    radial-gradient(110% 130% at 100% 0%, rgba(59, 130, 246, 0.16), transparent 55%),
    var(--glass-bg);
}

.detail-hero__top {
  display: flex;
  align-items: flex-start;
  justify-content: space-between;
  gap: 12px;
}

.detail-hero__label {
  font-size: 12px;
  font-weight: 600;
  color: var(--c-text-3);
}

.detail-hero__top h1 {
  font-size: clamp(20px, 2.6vw, 26px);
  font-weight: 800;
}

.detail-hero__location {
  display: flex;
  align-items: center;
  flex-wrap: wrap;
  gap: 8px;
  font-size: 16px;
  font-weight: 700;
}

.detail-hero__location :deep(.app-icon) {
  color: var(--c-primary);
}

.detail-hero__type {
  padding: 2px 8px;
  border-radius: 999px;
  background: rgba(37, 99, 235, 0.08);
  font-size: 11px;
  font-weight: 600;
  color: var(--c-primary-deep);
}

.detail-hero__next {
  display: flex;
  align-items: baseline;
  gap: 10px;
  padding: 12px 14px;
  border-radius: var(--radius-md);
  background: rgba(255, 255, 255, 0.6);
  border: 1px solid rgba(255, 255, 255, 0.85);
  font-size: 14px;
  font-weight: 600;
  color: var(--c-text);
}

.detail-hero__next-label {
  flex: none;
  font-size: 12px;
  font-weight: 700;
  color: var(--c-primary);
}

.detail-meta {
  display: grid;
  grid-template-columns: repeat(4, minmax(0, 1fr));
  gap: 12px;
  margin: 0;
}

.detail-meta dt,
.detail-grid dt {
  font-size: 12px;
  font-weight: 600;
  color: var(--c-text-3);
}

.detail-meta dd,
.detail-grid dd {
  margin: 2px 0 0;
  font-size: 14px;
  font-weight: 600;
  color: var(--c-text);
}

.detail-section {
  display: flex;
  flex-direction: column;
  gap: 16px;
}

.detail-section__head {
  display: flex;
  align-items: center;
  justify-content: space-between;
  gap: 10px;
}

.detail-section__head h2 {
  display: inline-flex;
  align-items: center;
  gap: 8px;
  font-size: 16px;
  font-weight: 700;
}

.detail-section__head h2 :deep(.app-icon) {
  color: var(--c-primary);
}

.detail-section__tag {
  padding: 3px 10px;
  border-radius: 999px;
  background: rgba(37, 99, 235, 0.08);
  font-size: 12px;
  font-weight: 600;
  color: var(--c-primary-deep);
}

.detail-grid {
  display: grid;
  grid-template-columns: repeat(2, minmax(0, 1fr));
  gap: 14px 18px;
  margin: 0;
}

.detail-grid__full {
  grid-column: 1 / -1;
}

.detail-pre {
  white-space: pre-wrap;
  font-weight: 500 !important;
  line-height: 1.7;
  color: var(--c-text-2) !important;
}

.detail-visit {
  display: inline-flex;
  align-items: center;
  gap: 6px;
  color: var(--c-primary-deep);
}

.detail-visit__req {
  display: block;
  margin-top: 4px;
  font-size: 13px;
  font-weight: 500;
  color: var(--c-text-2);
}

.detail-photos {
  display: flex;
  flex-direction: column;
  gap: 8px;
}

.detail-photos__title {
  font-size: 12px;
  font-weight: 600;
  color: var(--c-text-3);
}

.detail-photos__empty {
  font-size: 13px;
  color: var(--c-text-3);
}

.detail-photos__grid {
  display: grid;
  grid-template-columns: repeat(auto-fill, minmax(128px, 1fr));
  gap: 12px;
}

.photo-thumb {
  position: relative;
  aspect-ratio: 4 / 3;
  padding: 0;
  overflow: hidden;
  border-radius: var(--radius-md);
  border: 1px solid rgba(255, 255, 255, 0.9);
  background: rgba(255, 255, 255, 0.5);
  cursor: zoom-in;
  box-shadow: 0 10px 22px -16px rgba(30, 64, 120, 0.45);
  transition:
    transform 0.28s var(--ease),
    box-shadow 0.28s var(--ease);
}

.photo-thumb:hover {
  transform: translateY(-2px);
  box-shadow: 0 16px 28px -18px rgba(30, 64, 120, 0.55);
}

.photo-thumb:focus-visible {
  outline: 2px solid var(--c-primary-bright);
  outline-offset: 2px;
}

.photo-thumb img {
  width: 100%;
  height: 100%;
  object-fit: cover;
}

.photo-thumb__meta {
  position: absolute;
  right: 6px;
  bottom: 6px;
  padding: 1px 6px;
  border-radius: 999px;
  background: rgba(15, 39, 71, 0.56);
  color: #fff;
  font-size: 11px;
}

.detail-result {
  font-size: 15px;
  font-weight: 600;
  line-height: 1.7;
  color: var(--c-text);
  white-space: pre-wrap;
}

.result-rounds {
  align-self: flex-start;
}

.detail-result__time {
  font-size: 12px;
  color: var(--c-text-3);
}

.detail-accept {
  display: flex;
  flex-direction: column;
  gap: 14px;
  padding-top: 16px;
  border-top: 1px dashed rgba(148, 178, 214, 0.34);
}

.detail-accept__ask {
  font-size: 15px;
  font-weight: 700;
}

.detail-accept__choices {
  display: grid;
  grid-template-columns: repeat(2, minmax(0, 1fr));
  gap: 12px;
}

.accept-choice {
  display: flex;
  align-items: center;
  gap: 12px;
  padding: 14px 16px;
  border-radius: var(--radius-md);
  border: 1px solid rgba(255, 255, 255, 0.9);
  background: rgba(255, 255, 255, 0.55);
  text-align: left;
  cursor: pointer;
  transition:
    background 0.26s var(--ease),
    border-color 0.26s var(--ease),
    box-shadow 0.26s var(--ease),
    transform 0.26s var(--ease);
}

.accept-choice:hover {
  background: rgba(255, 255, 255, 0.86);
  transform: translateY(-1px);
}

.accept-choice:focus-visible {
  outline: 2px solid var(--c-primary-bright);
  outline-offset: 2px;
}

.accept-choice strong {
  display: block;
  font-size: 14px;
}

.accept-choice small {
  font-size: 12px;
  color: var(--c-text-3);
}

.accept-choice__icon {
  display: grid;
  place-items: center;
  width: 38px;
  height: 38px;
  border-radius: 12px;
  color: #fff;
  flex: none;
}

.accept-choice__icon--ok {
  background: linear-gradient(135deg, #10b981, #0f9d6e);
}

.accept-choice__icon--bad {
  background: linear-gradient(135deg, #f87171, #dc2626);
}

.accept-choice--active {
  border-color: rgba(59, 130, 246, 0.65);
  background: rgba(255, 255, 255, 0.94);
  box-shadow: 0 0 0 3px rgba(59, 130, 246, 0.15);
}

.detail-actions {
  display: flex;
  flex-wrap: wrap;
  align-items: center;
  gap: 10px;
}

.detail-accept__hint {
  font-size: 12px;
  color: var(--c-text-3);
}

.detail-relapse {
  display: flex;
  flex-wrap: wrap;
  align-items: center;
  justify-content: space-between;
  gap: 12px;
}

.detail-relapse__title {
  font-size: 15px;
  font-weight: 700;
}

.detail-relapse__desc {
  margin-top: 2px;
  font-size: 12px;
  color: var(--c-text-3);
}

/* 评价 */
.rating-result {
  display: flex;
  flex-direction: column;
  gap: 8px;
}

.rating-result__score {
  display: flex;
  flex-wrap: wrap;
  align-items: center;
  gap: 10px;
}

.rating-result__time {
  margin-left: auto;
  font-size: 12px;
  color: var(--c-text-3);
}

.rating-result__comment {
  padding: 12px 14px;
  border-radius: var(--radius-md);
  background: rgba(255, 255, 255, 0.6);
  font-size: 13px;
  line-height: 1.65;
  color: var(--c-text-2);
  white-space: pre-wrap;
}

.rating-form {
  display: flex;
  flex-direction: column;
  gap: 14px;
}

.stars {
  display: inline-flex;
  gap: 2px;
}

.star {
  color: rgba(148, 178, 214, 0.55);
  transition:
    color 0.2s var(--ease),
    transform 0.2s var(--ease);
}

.star--on {
  color: #f59e0b;
  fill: rgba(245, 158, 11, 0.22);
}

.star-picker {
  display: flex;
  align-items: center;
  gap: 4px;
}

.star-btn {
  display: grid;
  place-items: center;
  padding: 4px;
  border: none;
  border-radius: 10px;
  background: transparent;
  cursor: pointer;
  transition: transform 0.2s var(--ease);
}

.star-btn:hover {
  transform: scale(1.12);
}

.star-btn:focus-visible {
  outline: 2px solid var(--c-primary-bright);
  outline-offset: 1px;
}

.star-picker__label {
  margin-left: 8px;
  font-size: 13px;
  font-weight: 600;
  color: var(--c-text-2);
}

.spin {
  animation: spin 0.9s linear infinite;
}

@keyframes spin {
  to {
    transform: rotate(360deg);
  }
}

@media (max-width: 768px) {
  .detail-meta {
    grid-template-columns: repeat(2, minmax(0, 1fr));
  }

  .detail-grid {
    grid-template-columns: 1fr;
  }

  .detail-accept__choices {
    grid-template-columns: 1fr;
  }

  .detail-actions .btn {
    flex: 1;
  }
}
</style>
