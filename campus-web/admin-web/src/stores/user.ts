import { defineStore } from 'pinia'
import { ref } from 'vue'
import { login as loginApi, me as meApi } from '@/api/auth'

export const useUserStore = defineStore('user', () => {
  const token = ref(localStorage.getItem('campus_token') || '')
  const userId = ref<number | null>(Number(localStorage.getItem('campus_uid') || 0) || null)
  const realName = ref(localStorage.getItem('campus_name') || '')
  const role = ref(localStorage.getItem('campus_role') || '')
  const perms = ref<string[]>(JSON.parse(localStorage.getItem('campus_perms') || '[]'))
  const roles = ref<string[]>(JSON.parse(localStorage.getItem('campus_roles') || '[]'))

  async function login(username: string, password: string) {
    const data = await loginApi(username, password)
    token.value = data.token
    realName.value = data.realName
    role.value = data.role
    userId.value = data.userId ?? null
    localStorage.setItem('campus_token', data.token)
    localStorage.setItem('campus_uid', String(data.userId ?? ''))
    localStorage.setItem('campus_name', data.realName)
    localStorage.setItem('campus_role', data.role)
    applyAuth(data)
  }

  /** 用后端下发的真实权限码覆盖本地状态（表驱动，无需前端写死） */
  function applyAuth(data: { role: string; roles?: string[]; perms?: string[] }) {
    roles.value = data.roles ?? [data.role]
    perms.value = data.perms ?? []
    localStorage.setItem('campus_roles', JSON.stringify(roles.value))
    localStorage.setItem('campus_perms', JSON.stringify(perms.value))
  }

  /** 刷新页面后同步权限（权限矩阵变更后无需重新登录） */
  async function refreshMe() {
    if (!token.value) return
    try {
      const data = await meApi()
      realName.value = data.realName
      role.value = data.role
      localStorage.setItem('campus_name', data.realName)
      localStorage.setItem('campus_role', data.role)
      applyAuth(data)
    } catch { /* token 失效由拦截器统一处理 */ }
  }

  function logout() {
    token.value = ''
    userId.value = null
    realName.value = ''
    role.value = ''
    perms.value = []
    roles.value = []
    localStorage.removeItem('campus_token')
    localStorage.removeItem('campus_uid')
    localStorage.removeItem('campus_roles')
    localStorage.removeItem('campus_name')
    localStorage.removeItem('campus_role')
    localStorage.removeItem('campus_perms')
  }

  function hasPerm(code: string) {
    return perms.value.includes(code)
  }

  return { token, userId, realName, role, roles, perms, login, logout, hasPerm, refreshMe }
})

