import { get, post } from '@/utils/request'

export interface LoginResp {
  token: string
  userId: number
  role: string
  roles: string[]
  realName: string
  perms: string[]
}

export function login(username: string, password: string) {
  return post<LoginResp>('/auth/login', { username, password })
}

/** 刷新页面后用 token 恢复会话（拿到最新权限码） */
export function me() {
  return get<LoginResp>('/auth/me')
}

export interface SysUser {
  id: number
  username: string
  realName: string
  mainRoleCode: string
  orgId: number
  status: number
  createTime?: string
  /** 关联的会员档案（一个账号一份，未建档为空） */
  memberId?: number
  memberNo?: string
  teamCode?: string
  teamName?: string
  memberStatus?: string
  memberLevel?: string
  headline?: string
}

export interface Page<T> {
  records: T[]
  total: number
  current: number
  size: number
}

export function pageUsers(params: { page?: number; size?: number; roleCode?: string; keyword?: string }) {
  return get<Page<SysUser>>('/users', params)
}

export function createUser(data: {
  username: string
  password: string
  realName: string
  mainRoleCode: string
  orgId?: number
}) {
  return post<{ userId: number }>('/users', data)
}

export function changeUserStatus(id: number, status: number) {
  return post<void>(`/users/${id}/status/${status}`)
}

export function resetPassword(id: number, newPassword: string) {
  return post<void>(`/users/${id}/reset-password?newPassword=${encodeURIComponent(newPassword)}`)
}
