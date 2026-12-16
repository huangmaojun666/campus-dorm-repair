import { createApp, h } from 'vue'
import { RouterView } from 'vue-router'
import ElementPlus from 'element-plus'
import 'element-plus/dist/index.css'
import zhCn from 'element-plus/es/locale/lang/zh-cn'
import { staffRouter } from './router'

/**
 * 工作台独立预览入口（不参与应用装配）。
 * 用途：在成员 1 完成根路由装配前，用 Mock 数据单独预览工作台页面。
 * 启动：npm --prefix frontend run dev，访问 /staff-preview.html
 * 装配完成后可删除本文件与根目录的 staff-preview.html。
 */
const app = createApp({
  render: () => h(RouterView),
})

app.use(ElementPlus, { locale: zhCn })
app.use(staffRouter)
app.mount('#app')
