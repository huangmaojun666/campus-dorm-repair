<script setup lang="ts">
import { ref, watch } from 'vue'
import AppIcon from './AppIcon.vue'

const props = defineProps<{
  src: string
  alt?: string
}>()

const emit = defineEmits<{ close: [] }>()

const zoom = ref(1)

watch(
  () => props.src,
  () => {
    zoom.value = 1
  },
)

function close(): void {
  emit('close')
}
</script>

<template>
  <div class="lightbox" role="dialog" aria-modal="true" :aria-label="alt ?? '图片预览'" @click.self="close">
    <div class="lightbox__panel glass-card">
      <header class="lightbox__bar">
        <span class="lightbox__title">{{ alt ?? '图片预览' }}</span>
        <div class="lightbox__tools">
          <button type="button" class="btn btn--ghost btn--sm btn--icon" aria-label="缩小" @click="zoom = Math.max(0.5, +(zoom - 0.25).toFixed(2))">
            <AppIcon name="close" :size="14" class="rotate-45" />
          </button>
          <span class="lightbox__zoom">{{ Math.round(zoom * 100) }}%</span>
          <button type="button" class="btn btn--ghost btn--sm btn--icon" aria-label="放大" @click="zoom = Math.min(3, +(zoom + 0.25).toFixed(2))">
            <AppIcon name="plus" :size="14" />
          </button>
          <button type="button" class="btn btn--ghost btn--sm btn--icon" aria-label="关闭预览" @click="close">
            <AppIcon name="close" :size="15" />
          </button>
        </div>
      </header>
      <div class="lightbox__stage">
        <img :src="src" :alt="alt ?? '图片预览'" :style="{ transform: `scale(${zoom})` }" />
      </div>
    </div>
  </div>
</template>

<style scoped>
.lightbox {
  position: fixed;
  inset: 0;
  z-index: 2000;
  display: grid;
  place-items: center;
  padding: 24px;
  background: rgba(15, 39, 71, 0.42);
  -webkit-backdrop-filter: blur(8px);
  backdrop-filter: blur(8px);
  animation: fade-in 0.22s var(--ease);
}

.lightbox__panel {
  width: min(860px, 100%);
  max-height: 88vh;
  display: flex;
  flex-direction: column;
  padding: 14px;
  background: var(--glass-bg-strong);
}

.lightbox__bar {
  display: flex;
  align-items: center;
  justify-content: space-between;
  gap: 12px;
  padding: 2px 4px 12px;
}

.lightbox__title {
  font-weight: 700;
  font-size: 14px;
  overflow: hidden;
  text-overflow: ellipsis;
  white-space: nowrap;
}

.lightbox__tools {
  display: flex;
  align-items: center;
  gap: 6px;
}

.lightbox__zoom {
  min-width: 44px;
  text-align: center;
  font-size: 12px;
  font-weight: 600;
  color: var(--c-text-2);
  font-variant-numeric: tabular-nums;
}

.lightbox__stage {
  flex: 1;
  min-height: 0;
  display: grid;
  place-items: center;
  overflow: auto;
  border-radius: var(--radius-md);
  background: rgba(255, 255, 255, 0.45);
}

.lightbox__stage img {
  max-height: 72vh;
  border-radius: 12px;
  transition: transform 0.28s var(--ease);
}

.rotate-45 {
  transform: rotate(45deg);
}

@keyframes fade-in {
  from {
    opacity: 0;
  }
}
</style>
