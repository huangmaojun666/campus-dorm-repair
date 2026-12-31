<script setup lang="ts">
import { computed } from 'vue'
import AppIcon from '../../../shared/components/AppIcon.vue'
import { formatDateTime, operationLabel } from '../../../shared/display'
import type { TimelineEntry } from '../api/types'

const props = defineProps<{
  entries: TimelineEntry[]
  /** 关联报修人视图只显示公开进展。 */
  shared?: boolean
}>()

/** 多轮返修时才显示轮次标签，单轮时省略。 */
const showRounds = computed(() => new Set(props.entries.map((entry) => entry.roundNo)).size > 1)
</script>

<template>
  <ol class="timeline">
    <li v-for="(entry, index) in entries" :key="`${entry.roundNo}-${entry.recordedAt}-${index}`" class="timeline__item">
      <span class="timeline__dot" :class="{ 'timeline__dot--latest': index === entries.length - 1 }" aria-hidden="true" />
      <div class="timeline__body glass-card glass-card--sm">
        <div class="timeline__head">
          <span class="timeline__op">{{ operationLabel(entry.operationType) }}</span>
          <span v-if="showRounds" class="timeline__round">第 {{ entry.roundNo }} 轮</span>
          <time class="timeline__time" :datetime="entry.recordedAt">{{ formatDateTime(entry.recordedAt) }}</time>
        </div>
        <p v-if="entry.publicProgress" class="timeline__text">{{ entry.publicProgress }}</p>
        <p v-if="entry.result" class="timeline__text timeline__text--result">
          <AppIcon name="check-circle" :size="14" />
          <span>{{ entry.result }}</span>
        </p>
        <p v-if="entry.obstructionReason" class="timeline__text timeline__text--warn">
          <AppIcon name="alert" :size="14" />
          <span>受阻原因：{{ entry.obstructionReason }}</span>
        </p>
        <p v-if="entry.nextStep && !shared" class="timeline__next">下一步：{{ entry.nextStep }}</p>
      </div>
    </li>
  </ol>
</template>

<style scoped>
.timeline {
  list-style: none;
  margin: 0;
  padding: 0;
  display: flex;
  flex-direction: column;
  gap: 12px;
}

.timeline__item {
  position: relative;
  padding-left: 26px;
}

.timeline__item::before {
  content: '';
  position: absolute;
  left: 7px;
  top: 18px;
  bottom: -14px;
  width: 2px;
  border-radius: 2px;
  background: rgba(148, 178, 214, 0.34);
}

.timeline__item:last-child::before {
  display: none;
}

.timeline__dot {
  position: absolute;
  left: 2px;
  top: 14px;
  width: 12px;
  height: 12px;
  border-radius: 50%;
  background: rgba(255, 255, 255, 0.9);
  border: 2px solid rgba(148, 178, 214, 0.6);
  box-shadow: 0 0 0 3px rgba(255, 255, 255, 0.55);
}

.timeline__dot--latest {
  border-color: var(--c-primary);
  background: var(--c-primary);
  box-shadow: 0 0 0 4px rgba(59, 130, 246, 0.18);
}

.timeline__body {
  display: flex;
  flex-direction: column;
  gap: 6px;
}

.timeline__head {
  display: flex;
  flex-wrap: wrap;
  align-items: center;
  gap: 8px;
}

.timeline__op {
  font-size: 14px;
  font-weight: 700;
  color: var(--c-text);
}

.timeline__round {
  padding: 1px 8px;
  border-radius: 999px;
  background: rgba(37, 99, 235, 0.08);
  font-size: 11px;
  font-weight: 600;
  color: var(--c-primary-deep);
}

.timeline__time {
  margin-left: auto;
  font-size: 12px;
  color: var(--c-text-3);
  font-variant-numeric: tabular-nums;
}

.timeline__text {
  font-size: 13px;
  line-height: 1.65;
  color: var(--c-text-2);
  white-space: pre-wrap;
}

.timeline__text--result,
.timeline__text--warn {
  display: flex;
  align-items: flex-start;
  gap: 6px;
}

.timeline__text--result {
  color: #065f46;
}

.timeline__text--warn {
  color: #92400e;
}

.timeline__next {
  font-size: 12px;
  color: var(--c-text-3);
}
</style>
