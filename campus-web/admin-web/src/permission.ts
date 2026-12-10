/**
 * 后端运营端路由守卫（已并入 router/index.ts beforeEach）。
 * 审核工作台、账号管理等页面需对应 permission code（与后端 @ss.hasPerm 同源）：
 *   material:upload / material:audit / textbook:publish / user:manage
 * 保留此文件便于按页面做细粒度按钮级权限：v-if="hasPerm('material:audit')"
 */
import { useUserStore } from '@/stores/user'

export function usePerm() {
  const store = useUserStore()
  return {
    hasPerm: (code: string) => store.hasPerm(code)
  }
}
