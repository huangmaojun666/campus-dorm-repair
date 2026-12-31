<script setup lang="ts">
import { onBeforeUnmount, onMounted } from 'vue'
import { useRouter } from 'vue-router'
import { ElMessage } from 'element-plus'
import AppBackdrop from '../shared/components/AppBackdrop.vue'
import StudentShell from '../features/student/StudentShell.vue'
import { onUnauthorized } from '../shared/http'
import { useSessionStore } from '../features/student/stores/session'

const router = useRouter()
const session = useSessionStore()

let dispose: (() => void) | null = null

onMounted(() => {
  // 受保护接口返回 401：清除原会话数据并引导重新登录
  dispose = onUnauthorized(() => {
    if (!session.role) return
    session.clear()
    ElMessage({ message: '登录已失效，请重新登录', type: 'warning', customClass: 'glass-toast' })
    const current = router.currentRoute.value
    void router.replace({ path: '/login', query: current.path === '/login' ? undefined : { redirect: current.fullPath } })
  })
})

onBeforeUnmount(() => {
  dispose?.()
})
</script>

<template>
  <AppBackdrop />
  <StudentShell />
</template>
