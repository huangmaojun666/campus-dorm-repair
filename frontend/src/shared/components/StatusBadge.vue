<script setup lang="ts">
import { computed } from 'vue'
import { STATUS_LABELS, STATUS_TONE, type WorkOrderStatus } from '../display'

const props = withDefaults(
  defineProps<{
    status: WorkOrderStatus
    overdue?: boolean
  }>(),
  { overdue: false },
)

const label = computed(() => STATUS_LABELS[props.status] ?? props.status)
const tone = computed(() => STATUS_TONE[props.status] ?? 'info')
</script>

<template>
  <span class="status-group">
    <span class="badge" :class="`badge--${tone}`">{{ label }}</span>
    <span v-if="overdue" class="badge badge--danger">验收超时</span>
  </span>
</template>

<style scoped>
.status-group {
  display: inline-flex;
  align-items: center;
  gap: 6px;
  flex-wrap: wrap;
}
</style>
