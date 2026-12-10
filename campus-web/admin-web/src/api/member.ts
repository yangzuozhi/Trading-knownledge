import request, { get, post, put, del } from '@/utils/request'
import type { Page } from './auth'

/** 五个团 */
export interface Team {
  code: string
  name: string
  side: string
  desc: string
}

export interface Member {
  id: number
  memberNo: string
  userId: number
  teamCode: string
  teamName?: string
  realName: string
  username?: string
  phone?: string
  email?: string
  company?: string
  position?: string
  city?: string
  level: string
  levelName?: string
  points: number
  status: string
  source: string
  joinDate?: string
  remark?: string
  createTime?: string
  // 名片与档案字段
  avatar?: string
  photo?: string
  nickname?: string
  gender?: string
  title?: string
  industry?: string
  startupStage?: string
  headline?: string
  intro?: string
  viewCount?: number
  featured?: number
  accountStatus?: number
}

export interface MemberOverview {
  total: number
  active: number
  points: number
  selfRegistered: number
  adminCreated: number
  pendingApply: number
  teams: (Team & { total: number; active: number; points: number; percent: number })[]
}

export interface MemberApply {
  id: number
  username: string
  realName: string
  phone: string
  email?: string
  teamCode: string
  teamName?: string
  company?: string
  position?: string
  city?: string
  reason?: string
  status: string
  auditTime?: string
  auditName?: string
  auditNote?: string
  createTime?: string
}

export function memberTeams() {
  return get<{ teams: Team[]; levels: { code: string; name: string }[] }>('/members/teams')
}

export function memberOverview() {
  return get<MemberOverview>('/members/overview')
}

export function listMembers(params: {
  teamCode?: string
  status?: string
  level?: string
  keyword?: string
  page?: number
  size?: number
}) {
  return get<Page<Member>>('/members', params)
}

export function createMember(body: {
  username: string
  password: string
  realName: string
  teamCode: string
  phone?: string
  email?: string
  company?: string
  position?: string
  city?: string
  level?: string
  remark?: string
}) {
  return post<{ memberId: number; userId: number; memberNo: string }>('/members', body)
}

export function updateMember(id: number, body: Partial<Member>) {
  return put<void>(`/members/${id}`, body)
}

export function changeMemberTeam(id: number, teamCode: string) {
  return put<void>(`/members/${id}/team?teamCode=${teamCode}`)
}

export function changeMemberStatus(id: number, status: 'ACTIVE' | 'DISABLED') {
  return put<void>(`/members/${id}/status?status=${status}`)
}

export function deleteMember(id: number) {
  return del<void>(`/members/${id}`)
}

/** 批量删除（名录勾选）。响应拦截器已拆包 R<T> */
export function batchDeleteMembers(ids: number[]) {
  return request.delete('/members/batch', { data: { ids } }) as unknown as Promise<{ deleted: number }>
}

/** 上传会员头像（管理端） */
export async function uploadMemberAvatar(id: number, file: File) {
  const fd = new FormData()
  fd.append('file', file)
  return request.post(`/members/${id}/avatar`, fd, {
    headers: { 'Content-Type': 'multipart/form-data' },
    timeout: 0
  }) as unknown as Promise<{ url: string; size: number }>
}

/** 上传自己的头像（我的中心） */
export async function uploadMyAvatar(file: File) {
  const fd = new FormData()
  fd.append('file', file)
  return request.post('/members/me/avatar', fd, {
    headers: { 'Content-Type': 'multipart/form-data' },
    timeout: 0
  }) as unknown as Promise<{ url: string; size: number }>
}

/** 可吸纳的已有账号 */
export function memberCandidates() {
  return get<{ userId: number; username: string; realName: string; roleCode: string }[]>('/members/candidates')
}

export function bindMember(userId: number, level?: string) {
  return post<{ memberId: number; memberNo: string }>(
    `/members/bind?userId=${userId}${level ? `&level=${level}` : ''}`
  )
}

/** 自助注册（公开接口，无需登录） */
export function registerMember(body: {
  username: string
  password: string
  realName: string
  phone: string
  email?: string
  teamCode: string
  company?: string
  position?: string
  city?: string
  reason?: string
}) {
  return post<{ applyId: number; status: string; message: string }>('/members/register', body)
}

export function listApplies(params: { status?: string; teamCode?: string; page?: number; size?: number }) {
  return get<Page<MemberApply>>('/members/applies', params)
}

export function auditApply(id: number, approved: boolean, note?: string) {
  return post<{ status: string; memberNo?: string }>(`/members/applies/${id}/audit`, { approved, note })
}
