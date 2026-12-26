<script setup lang="ts">
import { onBeforeUnmount, ref, watch } from 'vue'
import { staffApi } from '../workbench/staffApi'
import { toErrorMessage } from '../workbench/api'
import type { AttachmentSummary } from '../workbench/types'

const props = withDefaults(
  defineProps<{
    attachments: AttachmentSummary[]
    emptyText?: string
  }>(),
  { emptyText: '无附件' },
)

interface GalleryItem {
  id: string
  url: string
  error: string
  loading: boolean
}

const items = ref<GalleryItem[]>([])
let urls: string[] = []
let loadToken = 0

function clearUrls() {
  for (const url of urls) URL.revokeObjectURL(url)
  urls = []
}

async function load() {
  const token = ++loadToken
  clearUrls()
  items.value = props.attachments.map((attachment) => ({
    id: attachment.attachmentId,
    url: '',
    error: '',
    loading: true,
  }))

  await Promise.all(
    props.attachments.map(async (attachment, index) => {
      try {
        const blob = await staffApi.downloadAttachment(attachment.attachmentId)
        if (token !== loadToken) return
        const url = URL.createObjectURL(blob)
        urls.push(url)
        items.value[index].url = url
      } catch (error) {
        if (token === loadToken) items.value[index].error = toErrorMessage(error, '照片加载失败')
      } finally {
        if (token === loadToken) items.value[index].loading = false
      }
    }),
  )
}

watch(
  () => props.attachments.map((attachment) => attachment.attachmentId).join(','),
  () => {
    void load()
  },
  { immediate: true },
)

onBeforeUnmount(() => {
  loadToken += 1
  clearUrls()
})
</script>

<template>
  <div class="wb-attachment-gallery">
    <span v-if="!attachments.length" class="wb-hint">{{ emptyText }}</span>
    <div v-else class="wb-attachment-gallery__list">
      <div v-for="item in items" :key="item.id" class="wb-attachment-gallery__item">
        <span v-if="item.loading" class="wb-attachment-gallery__placeholder">加载中…</span>
        <span v-else-if="item.error" class="wb-attachment-gallery__error">{{ item.error }}</span>
        <el-image
          v-else
          :src="item.url"
          :preview-src-list="[item.url]"
          preview-teleported
          fit="cover"
          class="wb-attachment-gallery__image"
          alt="维修结果照片"
        />
      </div>
    </div>
  </div>
</template>

<style scoped>
.wb-attachment-gallery__list {
  display: flex;
  flex-wrap: wrap;
  gap: 10px;
}

.wb-attachment-gallery__item {
  width: 140px;
  height: 104px;
  border: 1px solid var(--el-border-color-lighter);
  border-radius: 6px;
  overflow: hidden;
  display: flex;
  align-items: center;
  justify-content: center;
  background: var(--el-fill-color-lighter);
}

.wb-attachment-gallery__image {
  width: 100%;
  height: 100%;
  cursor: zoom-in;
}

.wb-attachment-gallery__placeholder,
.wb-attachment-gallery__error {
  padding: 8px;
  font-size: 12px;
  color: var(--el-text-color-secondary);
  text-align: center;
}

.wb-attachment-gallery__error {
  color: var(--el-color-danger);
}
</style>
