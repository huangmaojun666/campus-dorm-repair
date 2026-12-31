import { defineStore } from 'pinia'
import { ref } from 'vue'
import { studentApi } from '../api/studentApi'
import type { AccountRole } from '../api/types'

const ROLE_HOME: Record<AccountRole, string> = {
  STUDENT: '/home',
  DORM_ADMIN: '/staff/workbench',
  REPAIR_WORKER: '/staff/tasks',
}

export function homeOf(role: AccountRole): string {
  return ROLE_HOME[role]
}

export const useSessionStore = defineStore('session', () => {
  const accountId = ref<string | null>(null)
  const role = ref<AccountRole | null>(null)
  const ready = ref(false)

  function apply(session: { accountId: string; role: AccountRole }): void {
    accountId.value = session.accountId
    role.value = session.role
  }

  function clear(): void {
    accountId.value = null
    role.value = null
  }

  /** 登录；失败时抛出 ApiFailure，由页面展示通用提示。 */
  async function login(loginId: string, password: string): Promise<AccountRole> {
    const session = await studentApi.login({ loginId, password })
    apply(session)
    return session.role
  }

  /** 刷新页面时恢复会话；未登录不视为错误。 */
  async function restore(): Promise<AccountRole | null> {
    if (ready.value) return role.value
    try {
      const session = await studentApi.getSession()
      apply(session)
    } catch {
      clear()
    } finally {
      ready.value = true
    }
    return role.value
  }

  async function logout(): Promise<void> {
    try {
      await studentApi.logout()
    } catch {
      // 退出失败也清除本地会话
    }
    clear()
  }

  return { accountId, role, ready, login, restore, logout, clear }
})
