import type { RouteRecordRaw } from 'vue-router'
import WorkbenchView from './WorkbenchView.vue'
import WorkerTasksView from './WorkerTasksView.vue'
import LocationsView from './LocationsView.vue'
import './styles/workbench.css'

/**
 * 工作台模块路由，由应用入口装配到根路由。
 * 学生端路由由成员 1 在 features/student 中维护，两者互不引用。
 * 仅导出路由表，不在此处创建 router 实例，避免模块加载时改写地址栏。
 */
export const staffRoutes: RouteRecordRaw[] = [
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

export default staffRoutes
