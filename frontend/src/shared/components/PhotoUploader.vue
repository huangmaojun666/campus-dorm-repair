<script setup lang="ts">
import { ref } from 'vue'
import AppIcon from './AppIcon.vue'
import { formatFileSize } from '../display'
import { toErrorMessage } from '../http'

export interface UploadedPhoto {
  uploadRef: string
  previewUrl: string
  name: string
  size: number
}

const MAX_BYTES = 5 * 1024 * 1024
const ACCEPTED = ['image/jpeg', 'image/png']

const props = withDefaults(
  defineProps<{
    modelValue: UploadedPhoto[]
    upload: (file: File) => Promise<{ uploadRef: string }>
    max?: number
    label?: string
    hint?: string
  }>(),
  { max: 6, label: '故障照片', hint: 'JPG / PNG，单张不超过 5 MiB' },
)

const emit = defineEmits<{ 'update:modelValue': [value: UploadedPhoto[]] }>()

const inputRef = ref<HTMLInputElement | null>(null)
const uploading = ref(false)
const errors = ref<string[]>([])

function openPicker(): void {
  inputRef.value?.click()
}

async function handleFiles(event: Event): Promise<void> {
  const input = event.target as HTMLInputElement
  const files = Array.from(input.files ?? [])
  input.value = ''
  if (!files.length) return

  const nextErrors: string[] = []
  const accepted: File[] = []
  for (const file of files) {
    if (!ACCEPTED.includes(file.type)) {
      nextErrors.push(`${file.name}：仅支持 JPG 或 PNG 图片`)
      continue
    }
    if (file.size > MAX_BYTES) {
      nextErrors.push(`${file.name}：超过 5 MiB 上限（${formatFileSize(file.size)}）`)
      continue
    }
    accepted.push(file)
  }

  const remaining = props.max - props.modelValue.length
  const toUpload = accepted.slice(0, Math.max(remaining, 0))
  if (accepted.length > toUpload.length) {
    nextErrors.push(`最多上传 ${props.max} 张照片，超出部分未添加`)
  }

  const uploaded: UploadedPhoto[] = []
  for (const file of toUpload) {
    uploading.value = true
    try {
      const result = await props.upload(file)
      uploaded.push({
        uploadRef: result.uploadRef,
        previewUrl: URL.createObjectURL(file),
        name: file.name,
        size: file.size,
      })
    } catch (error) {
      nextErrors.push(`${file.name}：${toErrorMessage(error, '上传失败，请重试')}`)
    } finally {
      uploading.value = false
    }
  }

  errors.value = nextErrors
  if (uploaded.length) emit('update:modelValue', [...props.modelValue, ...uploaded])
}

function removePhoto(index: number): void {
  const photo = props.modelValue[index]
  if (photo) URL.revokeObjectURL(photo.previewUrl)
  emit(
    'update:modelValue',
    props.modelValue.filter((_, i) => i !== index),
  )
  errors.value = []
}
</script>

<template>
  <div class="uploader">
    <div class="field__label">
      <span>{{ label }}</span>
      <small>{{ hint }}</small>
    </div>

    <div class="uploader__grid">
      <figure v-for="(photo, index) in modelValue" :key="photo.uploadRef" class="uploader__item">
        <img :src="photo.previewUrl" :alt="photo.name" />
        <figcaption class="uploader__meta">
          <span class="uploader__name">{{ photo.name }}</span>
          <span>{{ formatFileSize(photo.size) }}</span>
        </figcaption>
        <button type="button" class="uploader__remove" :aria-label="`移除照片 ${photo.name}`" @click="removePhoto(index)">
          <AppIcon name="close" :size="14" :stroke-width="2.4" />
        </button>
      </figure>

      <button
        v-if="modelValue.length < max"
        type="button"
        class="uploader__add"
        :disabled="uploading"
        @click="openPicker"
      >
        <AppIcon :name="uploading ? 'refresh' : 'camera'" :size="22" :class="{ spin: uploading }" />
        <span>{{ uploading ? '上传中…' : '添加照片' }}</span>
        <small>{{ modelValue.length }}/{{ max }}</small>
      </button>
    </div>

    <input
      ref="inputRef"
      class="sr-only"
      type="file"
      accept="image/jpeg,image/png"
      multiple
      tabindex="-1"
      aria-hidden="true"
      @change="handleFiles"
    />

    <ul v-if="errors.length" class="uploader__errors" role="alert">
      <li v-for="message in errors" :key="message">
        <AppIcon name="alert" :size="14" />
        <span>{{ message }}</span>
      </li>
    </ul>
  </div>
</template>

<style scoped>
.uploader {
  display: flex;
  flex-direction: column;
  gap: 10px;
}

.uploader__grid {
  display: grid;
  grid-template-columns: repeat(auto-fill, minmax(128px, 1fr));
  gap: 12px;
}

.uploader__item {
  position: relative;
  margin: 0;
  overflow: hidden;
  border-radius: var(--radius-md);
  border: 1px solid rgba(255, 255, 255, 0.9);
  background: rgba(255, 255, 255, 0.6);
  box-shadow: 0 10px 22px -16px rgba(30, 64, 120, 0.45);
  aspect-ratio: 4 / 3;
}

.uploader__item img {
  width: 100%;
  height: 100%;
  object-fit: cover;
}

.uploader__meta {
  position: absolute;
  inset: auto 0 0 0;
  display: flex;
  flex-direction: column;
  padding: 18px 8px 6px;
  font-size: 11px;
  color: #fff;
  background: linear-gradient(transparent, rgba(15, 39, 71, 0.72));
}

.uploader__name {
  overflow: hidden;
  text-overflow: ellipsis;
  white-space: nowrap;
}

.uploader__remove {
  position: absolute;
  top: 6px;
  right: 6px;
  display: grid;
  place-items: center;
  width: 26px;
  height: 26px;
  border: none;
  border-radius: 50%;
  color: #fff;
  background: rgba(15, 39, 71, 0.62);
  -webkit-backdrop-filter: blur(8px);
  backdrop-filter: blur(8px);
  cursor: pointer;
  transition:
    background 0.2s var(--ease),
    transform 0.2s var(--ease);
}

.uploader__remove:hover {
  background: rgba(220, 38, 38, 0.85);
  transform: scale(1.06);
}

.uploader__remove:focus-visible {
  outline: 2px solid #fff;
  outline-offset: 1px;
}

.uploader__add {
  display: flex;
  flex-direction: column;
  align-items: center;
  justify-content: center;
  gap: 4px;
  aspect-ratio: 4 / 3;
  border-radius: var(--radius-md);
  border: 1.5px dashed rgba(125, 146, 173, 0.45);
  background: rgba(255, 255, 255, 0.4);
  color: var(--c-text-2);
  font-size: 13px;
  font-weight: 600;
  cursor: pointer;
  transition:
    border-color 0.26s var(--ease),
    background 0.26s var(--ease),
    color 0.26s var(--ease),
    transform 0.26s var(--ease);
}

.uploader__add:hover:not(:disabled) {
  border-color: var(--c-primary-bright);
  background: rgba(255, 255, 255, 0.72);
  color: var(--c-primary-deep);
  transform: translateY(-1px);
}

.uploader__add:focus-visible {
  outline: 2px solid var(--c-primary-bright);
  outline-offset: 2px;
}

.uploader__add:disabled {
  cursor: progress;
  opacity: 0.75;
}

.uploader__add small {
  font-size: 11px;
  font-weight: 500;
  color: var(--c-text-3);
}

.uploader__errors {
  list-style: none;
  margin: 0;
  padding: 0;
  display: flex;
  flex-direction: column;
  gap: 4px;
  font-size: 12px;
  color: var(--c-danger);
}

.uploader__errors li {
  display: flex;
  align-items: center;
  gap: 6px;
}

.spin {
  animation: spin 0.9s linear infinite;
}

@keyframes spin {
  to {
    transform: rotate(360deg);
  }
}
</style>
