<script setup lang="ts">
import { onBeforeUnmount, ref } from 'vue'
import { staffApi } from '../workbench/staffApi'
import { toErrorMessage } from '../workbench/api'
import {
  MAX_PHOTO_BYTES,
  revokePhotoItems,
  type AttachmentPurpose,
  type PhotoUploadItem,
} from '../workbench/types'

const props = withDefaults(
  defineProps<{
    modelValue: PhotoUploadItem[]
    purpose?: AttachmentPurpose
    disabled?: boolean
  }>(),
  { purpose: 'RESULT_PHOTO', disabled: false },
)

const emit = defineEmits<{ 'update:modelValue': [value: PhotoUploadItem[]] }>()

const fileInput = ref<HTMLInputElement | null>(null)
const localError = ref('')

function updateItem(id: string, patch: Partial<PhotoUploadItem>) {
  emit(
    'update:modelValue',
    props.modelValue.map((item) => (item.id === id ? { ...item, ...patch } : item)),
  )
}

async function upload(item: PhotoUploadItem) {
  try {
    const result = await staffApi.uploadAttachment(item.file, props.purpose)
    updateItem(item.id, { status: 'uploaded', uploadRef: result.uploadRef, error: undefined })
  } catch (error) {
    updateItem(item.id, { status: 'failed', error: toErrorMessage(error, '照片上传失败') })
  }
}

function onFileChange(event: Event) {
  const input = event.target as HTMLInputElement
  const files = Array.from(input.files ?? [])
  input.value = ''
  localError.value = ''
  if (!files.length) return

  const accepted: File[] = []
  const rejected: string[] = []
  for (const file of files) {
    if (file.type !== 'image/jpeg' && file.type !== 'image/png') {
      rejected.push(`${file.name} 仅支持 JPG 或 PNG`)
    } else if (file.size <= 0) {
      rejected.push(`${file.name} 是空文件`)
    } else if (file.size > MAX_PHOTO_BYTES) {
      rejected.push(`${file.name} 超过 5 MiB`)
    } else {
      accepted.push(file)
    }
  }
  if (rejected.length) localError.value = rejected.join('；')

  let next = [...props.modelValue]
  for (const file of accepted) {
    const item: PhotoUploadItem = {
      id: `photo-${Date.now()}-${Math.random().toString(36).slice(2, 8)}`,
      fileName: file.name,
      previewUrl: URL.createObjectURL(file),
      status: 'uploading',
      file,
    }
    next = [...next, item]
    emit('update:modelValue', next)
    void upload(item)
  }
}

function pickFile() {
  if (!props.disabled) fileInput.value?.click()
}

function retry(item: PhotoUploadItem) {
  updateItem(item.id, { status: 'uploading', error: undefined })
  void upload(item)
}

function remove(item: PhotoUploadItem) {
  if (item.previewUrl) URL.revokeObjectURL(item.previewUrl)
  emit(
    'update:modelValue',
    props.modelValue.filter((current) => current.id !== item.id),
  )
}

onBeforeUnmount(() => revokePhotoItems(props.modelValue))
</script>

<template>
  <div class="wb-photo-upload">
    <div v-if="modelValue.length" class="wb-photo-upload__list">
      <div v-for="item in modelValue" :key="item.id" class="wb-photo-upload__item">
        <el-image
          :src="item.previewUrl"
          :preview-src-list="[item.previewUrl]"
          preview-teleported
          fit="cover"
          class="wb-photo-upload__image"
          alt="已选择的完工照片"
        />
        <div class="wb-photo-upload__meta">
          <span class="wb-photo-upload__name" :title="item.fileName">{{ item.fileName }}</span>
          <span v-if="item.status === 'uploading'" class="wb-photo-upload__state">上传中…</span>
          <span v-else-if="item.status === 'uploaded'" class="wb-photo-upload__state wb-photo-upload__state--ok">
            已上传
          </span>
          <span v-else class="wb-photo-upload__state wb-photo-upload__state--error">
            {{ item.error || '上传失败' }}
          </span>
        </div>
        <div class="wb-photo-upload__actions">
          <el-button v-if="item.status === 'failed'" link type="primary" :disabled="disabled" @click="retry(item)">
            重试
          </el-button>
          <el-button link type="danger" :disabled="disabled" @click="remove(item)">移除</el-button>
        </div>
      </div>
    </div>

    <div class="wb-toolbar">
      <input
        ref="fileInput"
        type="file"
        accept="image/jpeg,image/png"
        multiple
        class="wb-photo-upload__input"
        @change="onFileChange"
      />
      <el-button :disabled="disabled" @click="pickFile">选择照片</el-button>
      <span class="wb-hint">选填，支持 JPG/PNG，单张不超过 5 MiB</span>
    </div>
    <p v-if="localError" class="wb-photo-upload__error" role="alert">{{ localError }}</p>
  </div>
</template>

<style scoped>
.wb-photo-upload {
  width: 100%;
  display: flex;
  flex-direction: column;
  gap: 8px;
}

.wb-photo-upload__list {
  display: flex;
  flex-wrap: wrap;
  gap: 12px;
}

.wb-photo-upload__item {
  width: 156px;
  border: 1px solid var(--el-border-color-lighter);
  border-radius: 6px;
  padding: 8px;
  background: var(--el-fill-color-blank);
  display: flex;
  flex-direction: column;
  gap: 6px;
}

.wb-photo-upload__image {
  width: 100%;
  height: 96px;
  border-radius: 4px;
  cursor: zoom-in;
}

.wb-photo-upload__meta {
  display: flex;
  flex-direction: column;
  gap: 2px;
  min-width: 0;
}

.wb-photo-upload__name {
  font-size: 12px;
  color: var(--el-text-color-regular);
  overflow: hidden;
  text-overflow: ellipsis;
  white-space: nowrap;
}

.wb-photo-upload__state {
  font-size: 12px;
  color: var(--el-text-color-secondary);
}

.wb-photo-upload__state--ok {
  color: var(--el-color-success);
}

.wb-photo-upload__state--error {
  color: var(--el-color-danger);
  word-break: break-word;
}

.wb-photo-upload__actions {
  display: flex;
  justify-content: flex-end;
  gap: 4px;
}

.wb-photo-upload__input {
  display: none;
}

.wb-photo-upload__error {
  margin: 0;
  font-size: 12px;
  color: var(--el-color-danger);
}
</style>
