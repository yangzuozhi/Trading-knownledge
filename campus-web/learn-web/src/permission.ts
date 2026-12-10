/**
 * 学员端路由守卫（PRD 5.1 一个账号 = 一套专属学习路径）：
 * 路由 meta.roles 声明可访问角色；无权限返回 404 而非 403（降低越权探测）。
 */
import router from './router'
import { useUserStore } from './stores/user'

router.beforeEach((to) => {
  const { roles } = useUserStore()
  const need = to.meta.roles as string[] | undefined
  if (need && !need.some((r) => roles.includes(r))) return { path: '/404' }
  // 「权限即视图」：菜单与首页内容同样按 roles 过滤渲染
})
