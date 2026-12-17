<script setup lang="ts">
import { computed } from 'vue'
import { STATUS_LABELS, STATUS_TONE, type WorkOrderStatus } from '../workbench/types'

const props = withDefaults(
  defineProps<{
    status: WorkOrderStatus
    overdue?: boolean
  }>(),
  { overdue: false },
)

const tone = computed(() => STATUS_TONE[props.status])
const label = computed(() => STATUS_LABELS[props.status])
</script>

<template>
  <span class="wb-status" :class="`wb-status--${tone}`">{{ label }}</span>
  <span v-if="overdue" class="wb-status wb-status--overdue">验收超时</span>
</template>
