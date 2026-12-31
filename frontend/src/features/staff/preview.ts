import { createApp, h } from 'vue'
import { RouterView, createRouter, createWebHashHistory } from 'vue-router'
import ElementPlus from 'element-plus'
import 'element-plus/dist/index.css'
import zhCn from 'element-plus/es/locale/lang/zh-cn'
import { staffRoutes } from './router'

/**
 * 工作台独立预览入口（不参与应用装配）。
 * 用途：用 Mock 数据单独预览工作台页面。
 * 启动：npm --prefix frontend run dev，访问 /staff-preview.html
 * 已装配到根路由后，根入口 /staff/* 即可访问工作台。
 */
const previewRouter = createRouter({
  history: createWebHashHistory(),
  routes: [{ path: '/', redirect: '/staff/workbench' }, ...staffRoutes],
})

const app = createApp({
  render: () => h(RouterView),
})

app.use(ElementPlus, { locale: zhCn })
app.use(previewRouter)
app.mount('#app')
