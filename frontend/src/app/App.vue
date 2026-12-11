<script setup lang="ts">
import { onMounted, ref } from 'vue'
import { checkHealth } from '../shared/api'

const status = ref('正在检查后端服务')

onMounted(async () => {
  try {
    status.value = (await checkHealth()) ? '后端服务正常' : '后端服务暂不可用'
  } catch {
    status.value = '后端服务暂不可用'
  }
})
</script>

<template>
  <main>
    <h1>校园宿舍报修</h1>
    <p role="status">{{ status }}</p>
  </main>
</template>

<style scoped>
main {
  max-width: 38rem;
  margin: 12vh auto 0;
  padding-inline: 1.5rem;
  font-family: system-ui, sans-serif;
  color: #153653;
}
</style>
