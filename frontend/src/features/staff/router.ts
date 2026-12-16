import { createRouter, createWebHashHistory, type RouteRecordRaw } from 'vue-router'
import WorkbenchView from './WorkbenchView.vue'
import WorkerTasksView from './WorkerTasksView.vue'
import LocationsView from './LocationsView.vue'
import './styles/workbench.css'

/**
 * 工作台模块路由，由应用入口装配到根路由。
 * 学生端路由由成员 1 在 features/student 中维护，两者互不引用。
 */
export const staffRoutes: RouteRecordRaw[] = [
  {
    // 预览入口访问 /staff-preview.html 时，先落到工作台页面
    path: '/',
    redirect: '/staff/workbench',
  },
  {
    path: '/staff',
    redirect: '/staff/workbench',
  },
  {
    path: '/staff/workbench',
    name: 'staff-workbench',
    component: WorkbenchView,
    meta: { title: '宿管工作台' },
  },
  {
    path: '/staff/tasks',
    name: 'staff-tasks',
    component: WorkerTasksView,
    meta: { title: '我的任务' },
  },
  {
    path: '/staff/locations',
    name: 'staff-locations',
    component: LocationsView,
    meta: { title: '地点维护' },
  },
]

/** 独立开发时使用：直接挂载工作台路由，便于用 Mock 预览页面。 */
export const staffRouter = createRouter({
  history: createWebHashHistory(),
  routes: staffRoutes,
})

export default staffRouter
