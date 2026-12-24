# 部署图绘制记录

| 图示 | 来源 | 用途 | 产物 |
| --- | --- | --- | --- |
| 单机部署及网络拓扑 | compose.yaml、frontend/nginx.conf、ADR-006 | 详细设计的运行环境说明 | [源图](../figures/deployment.drawio)、[预览](../figures/deployment.png)、[打印版](../figures/deployment.pdf) |

按同一组节点、坐标和连线生成 draw.io XML 与 PyMuPDF 矢量图，另输出 PNG。环境未找到 draw.io CLI，未在桌面编辑器中验证。已核对端口、挂载方向、中文标签和预览布局。后续编辑源图后需同步重新导出 PDF 和 PNG。

本轮只绘制部署拓扑。业务流程沿用已有状态图和顺序图，未另绘数学建模路线图。
