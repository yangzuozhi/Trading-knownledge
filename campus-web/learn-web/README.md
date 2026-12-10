# learn-web（已合并 · 归档）

> ⚠️ 2026-11-23 起学习端已合并进统一门户 `admin-web`（三端合一：运营端 + 教学端 + 学习端）。
> 本目录仅作历史归档，不再构建、不再部署。

- 页面已迁移至：`admin-web/src/views/learn/`
- 布局：`admin-web/src/layout/LearnLayout.vue`（样式作用域 `.learn-scope`，见 `admin-web/src/styles/learn.css`）
- 组件：`admin-web/src/components/learn/`（TaskCard / HomeworkCenterPanel / FileViewer）
- 接口：`admin-web/src/api/learn.ts`、`learnCenter.ts`
- 路由：`/learn/*`（admin-web hash 路由）
- 旧地址 `http://…/learn/` 由 nginx 301 到 `/#/learn/workbench`
