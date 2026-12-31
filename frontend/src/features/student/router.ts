import type { RouteRecordRaw } from 'vue-router'
import LoginView from './views/LoginView.vue'
import HomeView from './views/HomeView.vue'
import RepairFormView from './views/RepairFormView.vue'
import OrderListView from './views/OrderListView.vue'
import OrderDetailView from './views/OrderDetailView.vue'

/**
 * 学生端路由。由应用入口在 src/app/router.ts 装配到根路由。
 * 工作台路由见 features/staff/router.ts，由成员二维护。
 */
export const studentRoutes: RouteRecordRaw[] = [
  {
    path: '/',
    redirect: '/home',
  },
  {
    path: '/login',
    name: 'login',
    component: LoginView,
    meta: { title: '登录', public: true, shell: 'bare' },
  },
  {
    path: '/home',
    name: 'student-home',
    component: HomeView,
    meta: { title: '首页', shell: 'student', roles: ['STUDENT'] },
  },
  {
    path: '/repair',
    name: 'student-repair',
    component: RepairFormView,
    meta: { title: '提交报修', shell: 'student', roles: ['STUDENT'] },
  },
  {
    path: '/orders',
    name: 'student-orders',
    component: OrderListView,
    meta: { title: '我的报修', shell: 'student', roles: ['STUDENT'] },
  },
  {
    path: '/orders/:orderNo',
    name: 'student-order-detail',
    component: OrderDetailView,
    meta: { title: '工单详情', shell: 'student', roles: ['STUDENT'] },
  },
]
