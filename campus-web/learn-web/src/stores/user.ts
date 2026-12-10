import { defineStore } from 'pinia'
import { ref } from 'vue'
import { post } from '@/utils/request'

export interface LoginData {
  token: string
  userId: number
  realName: string
  role: string
  roles?: string[]
  perms?: string[]
}

export const useUserStore = defineStore('user', () => {
  const token = ref(localStorage.getItem('campus_token') || '')
  const userId = ref<number | null>(Number(localStorage.getItem('campus_uid') || 0) || null)
  const realName = ref(localStorage.getItem('campus_name') || '')
  const role = ref(localStorage.getItem('campus_role') || '')
  const perms = ref<string[]>(JSON.parse(localStorage.getItem('campus_perms') || '[]'))
  const roles = ref<string[]>(JSON.parse(localStorage.getItem('campus_roles') || '[]'))

  /** 登录：学员端只允许有 learn:study 权限的账号进入 */
  async function doLogin(username: string, password: string) {
    const data = await post<LoginData>('/auth/login', { username, password })
    token.value = data.token
    realName.value = data.realName
    role.value = data.role
    userId.value = data.userId ?? null
    roles.value = data.roles ?? [data.role]
    perms.value = data.perms ?? []
    localStorage.setItem('campus_token', data.token)
    localStorage.setItem('campus_uid', String(data.userId ?? ''))
    localStorage.setItem('campus_name', data.realName)
    localStorage.setItem('campus_role', data.role)
    localStorage.setItem('campus_roles', JSON.stringify(roles.value))
    localStorage.setItem('campus_perms', JSON.stringify(perms.value))
    return data
  }

  function hasPerm(code: string) {
    return perms.value.includes(code)
  }

  function logout() {
    token.value = ''
    userId.value = null
    realName.value = ''
    role.value = ''
    perms.value = []
    roles.value = []
    ;['campus_token', 'campus_uid', 'campus_name', 'campus_role', 'campus_roles', 'campus_perms']
      .forEach((k) => localStorage.removeItem(k))
  }

  return { token, userId, realName, role, roles, perms, doLogin, hasPerm, logout }
})
