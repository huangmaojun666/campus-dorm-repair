<script setup lang="ts">
import { computed, onMounted, reactive, ref, watch } from 'vue'
import { useRoute, useRouter } from 'vue-router'
import { ElMessage } from 'element-plus'
import AppIcon from '../../../shared/components/AppIcon.vue'
import PhotoUploader, { type UploadedPhoto } from '../../../shared/components/PhotoUploader.vue'
import { LOCATION_TYPE_LABELS, createSubmissionKey } from '../../../shared/display'
import { fieldErrorsOf, toErrorMessage } from '../../../shared/http'
import { studentApi } from '../api/studentApi'
import type { LocationOption, LocationType, StudentRepairOptions } from '../api/types'

const route = useRoute()
const router = useRouter()

const loading = ref(true)
const loadError = ref('')
const options = ref<StudentRepairOptions | null>(null)

const originalOrderNo = computed(() => (typeof route.query.original === 'string' ? route.query.original : null))
const submitting = ref(false)
const submitError = ref('')
const created = ref<{ orderNo: string; status: string; nextStep: string } | null>(null)

const form = reactive({
  locationType: 'ROOM' as LocationType,
  locationId: '',
  category: '',
  description: '',
  photos: [] as UploadedPhoto[],
})

const errors = reactive({ locationId: '', category: '', description: '', form: '' })

/** 同一份填写内容重试时沿用同一提交标识。 */
let submissionKey = createSubmissionKey()
watch(
  () => [form.locationId, form.category, form.description],
  () => {
    submissionKey = createSubmissionKey()
  },
)

const locationsOfType = computed<LocationOption[]>(() =>
  (options.value?.locations ?? []).filter((item) => item.locationType === form.locationType && item.enabled),
)

/** 按楼栋分组展示；接口未返回楼栋名时归为一组。 */
const locationGroups = computed(() => {
  const groups = new Map<string, LocationOption[]>()
  for (const item of locationsOfType.value) {
    const key = item.buildingName ?? '可报修地点'
    if (!groups.has(key)) groups.set(key, [])
    groups.get(key)!.push(item)
  }
  return Array.from(groups, ([name, items]) => ({ name, items }))
})

const typeCounts = computed(() => ({
  ROOM: (options.value?.locations ?? []).filter((l) => l.locationType === 'ROOM' && l.enabled).length,
  PUBLIC_AREA: (options.value?.locations ?? []).filter((l) => l.locationType === 'PUBLIC_AREA' && l.enabled).length,
}))

function switchType(type: LocationType): void {
  if (form.locationType === type) return
  form.locationType = type
  form.locationId = ''
  errors.locationId = ''
}

function pickLocation(id: string): void {
  form.locationId = id
  errors.locationId = ''
}

function pickCategory(name: string): void {
  form.category = name
  errors.category = ''
}

async function load(): Promise<void> {
  loading.value = true
  loadError.value = ''
  try {
    options.value = await studentApi.getRepairOptions()
  } catch (error) {
    loadError.value = toErrorMessage(error, '报修选项加载失败')
  } finally {
    loading.value = false
  }
}

async function uploadPhoto(file: File): Promise<{ uploadRef: string }> {
  const result = await studentApi.uploadAttachment(file, 'FAULT_PHOTO')
  return { uploadRef: result.uploadRef }
}

function validate(): boolean {
  errors.locationId = form.locationId ? '' : '请选择报修地点'
  errors.category = form.category ? '' : '请选择故障类别'
  errors.description = form.description.trim() ? '' : '请填写故障描述'
  return !errors.locationId && !errors.category && !errors.description
}

async function submit(): Promise<void> {
  submitError.value = ''
  errors.form = ''
  if (!validate()) return
  submitting.value = true
  try {
    const change = await studentApi.createWorkOrder({
      submissionKey,
      locationId: form.locationId,
      category: form.category,
      description: form.description.trim(),
      photoRefs: form.photos.map((photo) => photo.uploadRef),
      originalOrderNo: originalOrderNo.value,
    })
    created.value = { orderNo: change.orderNo, status: change.status, nextStep: change.nextStep }
    ElMessage({ message: '报修已提交', type: 'success', customClass: 'glass-toast' })
    window.scrollTo({ top: 0, behavior: 'smooth' })
  } catch (error) {
    const fields = fieldErrorsOf(error)
    errors.locationId = fields.locationId ?? ''
    errors.category = fields.category ?? ''
    errors.description = fields.description ?? ''
    errors.form = fields.photoRefs || fields.originalOrderNo || toErrorMessage(error, '提交失败，请稍后重试')
  } finally {
    submitting.value = false
  }
}

function submitAnother(): void {
  created.value = null
  form.locationId = ''
  form.category = ''
  form.description = ''
  form.photos = []
  submissionKey = createSubmissionKey()
}

onMounted(load)
</script>

<template>
  <div class="repair-page">
    <!-- 提交成功 -->
    <section v-if="created" class="repair-success glass-card glass-card--lg">
      <span class="repair-success__icon"><AppIcon name="check-circle" :size="34" /></span>
      <h1>报修已提交</h1>
      <p class="repair-success__no mono">{{ created.orderNo }}</p>
      <p class="repair-success__status">
        <span class="badge badge--warning">待受理</span>
        <span>{{ created.nextStep }}</span>
      </p>
      <div class="repair-success__actions">
        <RouterLink :to="`/orders/${created.orderNo}`" class="btn btn--primary">
          <span>查看工单</span>
          <AppIcon name="arrow-right" :size="16" />
        </RouterLink>
        <button type="button" class="btn btn--ghost" @click="submitAnother">再报一单</button>
        <RouterLink to="/orders" class="btn btn--ghost">我的报修</RouterLink>
      </div>
    </section>

    <template v-else>
      <header class="repair-head">
        <RouterLink to="/orders" class="link">
          <AppIcon name="arrow-left" :size="14" />
          <span>我的报修</span>
        </RouterLink>
        <h1>{{ originalOrderNo ? '故障复发报修' : '提交报修' }}</h1>
        <p v-if="originalOrderNo" class="callout callout--info">
          <AppIcon name="info" :size="16" class="callout__icon" />
          <span class="callout__body">关联原工单 <strong class="mono">{{ originalOrderNo }}</strong>，提交后生成新工单</span>
        </p>
      </header>

      <p v-if="options?.emergencyContact" class="callout callout--warning">
        <AppIcon name="phone" :size="16" class="callout__icon" />
        <span class="callout__body"><strong class="callout__title">紧急故障：</strong>{{ options.emergencyContact }}</span>
      </p>

      <div v-if="loading" class="glass-card glass-card--lg repair-loading">
        <div class="skeleton" style="height: 40px" />
        <div class="skeleton" style="height: 140px" />
        <div class="skeleton" style="height: 120px" />
      </div>

      <div v-else-if="loadError" class="glass-card glass-card--lg">
        <div class="callout callout--danger" role="alert">
          <AppIcon name="alert" :size="16" class="callout__icon" />
          <span class="callout__body">{{ loadError }}</span>
        </div>
        <button type="button" class="btn btn--ghost btn--sm" style="margin-top: 14px" @click="load">
          <AppIcon name="refresh" :size="14" />
          <span>重试</span>
        </button>
      </div>

      <form v-else class="repair-form" novalidate @submit.prevent="submit">
        <!-- 报修地点 -->
        <section class="glass-card glass-card--lg repair-section">
          <header class="repair-section__head">
            <h2><span class="step">1</span>报修地点</h2>
            <div class="seg" role="tablist" aria-label="地点类型">
              <button
                v-for="type in (['ROOM', 'PUBLIC_AREA'] as LocationType[])"
                :key="type"
                type="button"
                role="tab"
                class="seg__item"
                :class="{ 'seg__item--active': form.locationType === type }"
                :aria-selected="form.locationType === type"
                @click="switchType(type)"
              >
                {{ LOCATION_TYPE_LABELS[type] }}
                <span class="seg__count">{{ typeCounts[type] }}</span>
              </button>
            </div>
          </header>

          <div v-if="locationGroups.length" class="location-groups">
            <div v-for="group in locationGroups" :key="group.name" class="location-group">
              <p class="location-group__name">
                <AppIcon name="map-pin" :size="14" />
                {{ group.name }}
              </p>
              <div class="location-group__grid" role="radiogroup" :aria-label="group.name">
                <button
                  v-for="loc in group.items"
                  :key="loc.locationId"
                  type="button"
                  role="radio"
                  class="location-option"
                  :class="{ 'location-option--active': form.locationId === loc.locationId }"
                  :aria-checked="form.locationId === loc.locationId"
                  @click="pickLocation(loc.locationId)"
                >
                  <span class="location-option__check">
                    <AppIcon v-if="form.locationId === loc.locationId" name="check" :size="12" :stroke-width="3" />
                  </span>
                  <span>{{ loc.locationNumber }}</span>
                </button>
              </div>
            </div>
          </div>
          <p v-else class="field__hint">该类型下暂无可报修地点</p>

          <span v-if="errors.locationId" class="field__error" role="alert">{{ errors.locationId }}</span>
        </section>

        <!-- 故障信息 -->
        <section class="glass-card glass-card--lg repair-section">
          <header class="repair-section__head">
            <h2><span class="step">2</span>故障信息</h2>
          </header>

          <div class="field">
            <span class="field__label">故障类别</span>
            <div class="chip-row" role="radiogroup" aria-label="故障类别">
              <button
                v-for="name in options?.categories ?? []"
                :key="name"
                type="button"
                role="radio"
                class="chip"
                :class="{ 'chip--active': form.category === name }"
                :aria-checked="form.category === name"
                @click="pickCategory(name)"
              >
                {{ name }}
              </button>
            </div>
            <span v-if="errors.category" class="field__error" role="alert">{{ errors.category }}</span>
          </div>

          <div class="field">
            <label class="field__label" for="description">
              <span>故障描述</span>
              <small>{{ form.description.length }}/4000</small>
            </label>
            <textarea
              id="description"
              v-model="form.description"
              class="textarea"
              :class="{ 'textarea--invalid': errors.description }"
              maxlength="4000"
              placeholder="请描述故障现象、位置和出现时间，例如：水槽下方滴水，晚上用水时明显"
              :aria-invalid="!!errors.description"
              @input="errors.description = ''"
            />
            <span v-if="errors.description" class="field__error" role="alert">{{ errors.description }}</span>
          </div>

          <PhotoUploader v-model="form.photos" :upload="uploadPhoto" label="故障照片（选填）" />
        </section>

        <p v-if="errors.form || submitError" class="callout callout--danger" role="alert">
          <AppIcon name="alert" :size="16" class="callout__icon" />
          <span class="callout__body">{{ errors.form || submitError }}</span>
        </p>

        <div class="repair-submit glass-card glass-card--md">
          <p class="repair-submit__hint">
            <AppIcon name="info" :size="15" />
            <span>提交后可在「我的报修」查看受理进度</span>
          </p>
          <button type="submit" class="btn btn--primary btn--lg" :disabled="submitting">
            <AppIcon v-if="submitting" name="refresh" :size="16" class="spin" />
            <AppIcon v-else name="send" :size="16" />
            <span>{{ submitting ? '提交中…' : '提交报修' }}</span>
          </button>
        </div>
      </form>
    </template>
  </div>
</template>

<style scoped>
.repair-page {
  max-width: 860px;
  margin: 0 auto;
  display: flex;
  flex-direction: column;
  gap: 18px;
}

.repair-head {
  display: flex;
  flex-direction: column;
  gap: 8px;
}

.repair-head h1 {
  font-size: clamp(22px, 2.6vw, 28px);
  font-weight: 800;
  letter-spacing: -0.01em;
}

.repair-loading {
  display: flex;
  flex-direction: column;
  gap: 16px;
}

.repair-form {
  display: flex;
  flex-direction: column;
  gap: 18px;
}

.repair-section {
  display: flex;
  flex-direction: column;
  gap: 18px;
}

.repair-section__head {
  display: flex;
  flex-wrap: wrap;
  align-items: center;
  justify-content: space-between;
  gap: 12px;
}

.repair-section__head h2 {
  display: inline-flex;
  align-items: center;
  gap: 10px;
  font-size: 16px;
  font-weight: 700;
}

.step {
  display: grid;
  place-items: center;
  width: 26px;
  height: 26px;
  border-radius: 9px;
  font-size: 13px;
  font-weight: 800;
  color: #fff;
  background: linear-gradient(135deg, #3b82f6, #4f46e5);
  box-shadow: 0 8px 14px -8px rgba(37, 99, 235, 0.7);
}

.location-groups {
  display: flex;
  flex-direction: column;
  gap: 16px;
}

.location-group__name {
  display: inline-flex;
  align-items: center;
  gap: 6px;
  margin-bottom: 8px;
  font-size: 13px;
  font-weight: 600;
  color: var(--c-text-2);
}

.location-group__grid {
  display: grid;
  grid-template-columns: repeat(auto-fill, minmax(150px, 1fr));
  gap: 10px;
}

.location-option {
  display: flex;
  align-items: center;
  gap: 10px;
  padding: 12px 14px;
  border-radius: 14px;
  border: 1px solid rgba(255, 255, 255, 0.88);
  background: rgba(255, 255, 255, 0.55);
  font-size: 14px;
  font-weight: 600;
  color: var(--c-text);
  text-align: left;
  cursor: pointer;
  transition:
    background 0.26s var(--ease),
    border-color 0.26s var(--ease),
    box-shadow 0.26s var(--ease),
    transform 0.26s var(--ease);
}

.location-option:hover {
  background: rgba(255, 255, 255, 0.86);
  transform: translateY(-1px);
}

.location-option:focus-visible {
  outline: 2px solid var(--c-primary-bright);
  outline-offset: 2px;
}

.location-option__check {
  display: grid;
  place-items: center;
  width: 18px;
  height: 18px;
  border-radius: 6px;
  border: 1.5px solid rgba(125, 146, 173, 0.5);
  color: #fff;
  transition:
    background 0.24s var(--ease),
    border-color 0.24s var(--ease);
}

.location-option--active {
  border-color: rgba(59, 130, 246, 0.7);
  background: rgba(255, 255, 255, 0.94);
  box-shadow: 0 0 0 3px rgba(59, 130, 246, 0.14), 0 10px 20px -16px rgba(37, 99, 235, 0.6);
}

.location-option--active .location-option__check {
  border-color: transparent;
  background: linear-gradient(135deg, #3b82f6, #4f46e5);
}

.chip-row {
  display: flex;
  flex-wrap: wrap;
  gap: 8px;
}

.repair-submit {
  display: flex;
  flex-wrap: wrap;
  align-items: center;
  justify-content: space-between;
  gap: 14px;
  position: sticky;
  bottom: 16px;
  z-index: 5;
  background: var(--glass-bg-strong);
}

.repair-submit__hint {
  display: inline-flex;
  align-items: center;
  gap: 8px;
  font-size: 13px;
  color: var(--c-text-2);
}

/* 成功态 */
.repair-success {
  display: flex;
  flex-direction: column;
  align-items: center;
  gap: 10px;
  text-align: center;
  padding-block: 48px;
}

.repair-success__icon {
  display: grid;
  place-items: center;
  width: 76px;
  height: 76px;
  border-radius: 26px;
  color: #fff;
  background: linear-gradient(135deg, #10b981, #0f9d6e);
  box-shadow: 0 20px 34px -18px rgba(15, 157, 110, 0.75), inset 0 1px 0 rgba(255, 255, 255, 0.35);
}

.repair-success h1 {
  font-size: 24px;
  font-weight: 800;
}

.repair-success__no {
  font-size: 20px;
  font-weight: 700;
  color: var(--c-primary-deep);
}

.repair-success__status {
  display: inline-flex;
  align-items: center;
  flex-wrap: wrap;
  justify-content: center;
  gap: 10px;
  font-size: 13px;
  color: var(--c-text-2);
}

.repair-success__actions {
  display: flex;
  flex-wrap: wrap;
  justify-content: center;
  gap: 10px;
  margin-top: 14px;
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
  .repair-submit {
    bottom: calc(var(--tabbar-height) + 10px);
  }

  .repair-submit .btn {
    flex: 1;
  }

  .location-group__grid {
    grid-template-columns: repeat(2, minmax(0, 1fr));
  }
}
</style>
