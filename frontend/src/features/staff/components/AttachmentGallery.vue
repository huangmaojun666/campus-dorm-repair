<script setup lang="ts">
import { onBeforeUnmount, ref, watch } from 'vue'
import PhotoLightbox from '../../../shared/components/PhotoLightbox.vue'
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
const preview = ref<{ src: string; alt: string } | null>(null)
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

function openPreview(item: GalleryItem) {
  if (item.url) preview.value = { src: item.url, alt: '维修结果照片' }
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
        <button
          v-else
          type="button"
          class="wb-attachment-gallery__button"
          aria-label="查看维修结果照片"
          @click="openPreview(item)"
        >
          <img :src="item.url" alt="维修结果照片" />
        </button>
      </div>
    </div>
    <PhotoLightbox v-if="preview" :src="preview.src" :alt="preview.alt" @close="preview = null" />
  </div>
</template>

<style scoped>
.wb-attachment-gallery__list {
  display: flex;
  flex-wrap: wrap;
  gap: 10px;
}

.wb-attachment-gallery__item {
  width: 136px;
  height: 100px;
  overflow: hidden;
  display: flex;
  align-items: center;
  justify-content: center;
  border: 1px solid var(--glass-line);
  border-radius: var(--radius-md);
  background: var(--glass-bg-soft);
  box-shadow: var(--glass-shadow);
}

.wb-attachment-gallery__button {
  width: 100%;
  height: 100%;
  padding: 0;
  border: none;
  background: none;
  cursor: zoom-in;
}

.wb-attachment-gallery__button:focus-visible {
  outline: 2px solid var(--c-primary-bright);
  outline-offset: -2px;
}

.wb-attachment-gallery__button img {
  width: 100%;
  height: 100%;
  object-fit: cover;
  display: block;
}

.wb-attachment-gallery__placeholder,
.wb-attachment-gallery__error {
  padding: 8px;
  font-size: 12px;
  color: var(--c-text-3);
  text-align: center;
}

.wb-attachment-gallery__error {
  color: var(--c-danger);
}
</style>
