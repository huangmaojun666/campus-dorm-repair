import { createRouter, createWebHistory, type RouteRecordRaw } from 'vue-router'
import { staffRoutes } from '../features/staff/router'
import { studentRoutes } from '../features/student/router'
import { useSessionStore } from '../features/student/stores/session'

declare module 'vue-router' {
  interface RouteMeta {
    title?: string
    /** 允许未登录访问。 */
    public?: boolean
    /** 仅学生端壳层使用（底部导航、顶部栏）。 */
    shell?: 'student' | 'bare'
    /** 允许访问的角色；未指定表示已登录即可。 */
    roles?: Array<'STUDENT' | 'DORM_ADMIN' | 'REPAIR_WORKER'>
  }
}

/** 学生端路由以根路径挂载；工作台路由由成员二维护，统一挂在 /staff 下。 */
const staffRoutesWithRoles: RouteRecordRaw[] = staffRoutes
  .filter((route) => route.path !== '/' && route.path !== '/staff')
  .map((route) => ({
    ...route,
    meta: {
      ...route.meta,
      roles: route.path.startsWith('/staff/tasks') ? ['REPAIR_WORKER'] : ['DORM_ADMIN'],
    },
  })) as RouteRecordRaw[]

const routes: RouteRecordRaw[] = [
  ...studentRoutes,
  ...staffRoutesWithRoles,
  {
    path: '/staff',
    redirect: '/staff/workbench',
  },
  {
    path: '/:pathMatch(.*)*',
    redirect: '/home',
  },
]

export const router = createRouter({
  history: createWebHistory(),
  routes,
  scrollBehavior: () => ({ top: 0 }),
})

router.beforeEach(async (to) => {
  const session = useSessionStore()
  if (!session.ready) {
    await session.restore()
  }

  if (to.meta.public) {
    return true
  }

  if (!session.role) {
    return { path: '/login', query: { redirect: to.fullPath } }
  }

  const allowed = to.meta.roles
  if (allowed && !allowed.includes(session.role)) {
    const home = session.role === 'STUDENT' ? '/home' : session.role === 'DORM_ADMIN' ? '/staff/workbench' : '/staff/tasks'
    return { path: home }
  }

  return true
})

router.afterEach((to) => {
  document.title = to.meta.title ? `${to.meta.title} · 校园宿舍报修` : '校园宿舍报修'
})
