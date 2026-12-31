<script setup lang="ts">
import AppIcon from './AppIcon.vue'

withDefaults(
  defineProps<{
    icon?: string
    title: string
    description?: string
    tone?: 'neutral' | 'danger'
  }>(),
  { icon: 'inbox', tone: 'neutral' },
)
</script>

<template>
  <div class="empty-state" :class="`empty-state--${tone}`" role="status">
    <span class="empty-state__icon">
      <AppIcon :name="icon" :size="26" />
    </span>
    <p class="empty-state__title">{{ title }}</p>
    <p v-if="description" class="empty-state__desc">{{ description }}</p>
    <div v-if="$slots.default" class="empty-state__actions">
      <slot />
    </div>
  </div>
</template>

<style scoped>
.empty-state {
  display: flex;
  flex-direction: column;
  align-items: center;
  gap: 8px;
  padding: 44px 24px;
  text-align: center;
}

.empty-state__icon {
  display: grid;
  place-items: center;
  width: 56px;
  height: 56px;
  margin-bottom: 6px;
  border-radius: 18px;
  color: var(--c-primary);
  background: rgba(255, 255, 255, 0.66);
  border: 1px solid rgba(255, 255, 255, 0.9);
  box-shadow: 0 12px 24px -16px rgba(30, 64, 120, 0.4);
}

.empty-state--danger .empty-state__icon {
  color: var(--c-danger);
}

.empty-state__title {
  font-size: 15px;
  font-weight: 700;
  color: var(--c-text);
}

.empty-state__desc {
  max-width: 30em;
  font-size: 13px;
  color: var(--c-text-3);
}

.empty-state__actions {
  display: flex;
  flex-wrap: wrap;
  justify-content: center;
  gap: 10px;
  margin-top: 10px;
}
</style>
