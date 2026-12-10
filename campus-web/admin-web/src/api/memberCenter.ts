import { get, post, put } from '@/utils/request'
import type { Page } from './auth'

/** 会员名片（会员主页卡片 / 会员简介） */
export interface MemberCard {
  id: number
  memberNo: string
  realName: string
  nickname?: string
  avatar?: string
  photo?: string
  gender?: string
  birthday?: string
  workYears?: number
  title?: string
  teamCode: string
  teamName?: string
  company?: string
  position?: string
  city?: string
  industry?: string
  startupStage?: string
  stageName?: string
  headline?: string
  intro?: string
  companyIntro?: string
  school?: string
  expertise?: string
  expertiseList?: string[]
  offer?: string
  offerList?: string[]
  need?: string
  needList?: string[]
  tags?: string
  tagsList?: string[]
  wechat?: string
  website?: string
  phone?: string
  email?: string
  level?: string
  levelName?: string
  points?: number
  status?: string
  source?: string
  joinDate?: string
  viewCount?: number
  featured?: number
  username?: string
  accountStatus?: string
  roleCode?: string
  contribution?: { materialCount: number; passedCount: number; pendingCount: number; totalSize: number }
  completeness?: { percent: number; filled: number; total: number; missing: string[] }
  joinDays?: number
  self?: boolean
  canEdit?: boolean
  recentMaterials?: {
    id: number; title: string; fileType: string; fileSize: number
    auditStatus: string; mainAttr?: string; level?: string; createTime?: string
  }[]
  customFields?: { fieldId: number; fieldKey: string; fieldName: string; fieldType: string; value: string }[]
}

export interface MemberHomeData {
  stats: {
    total: number; active: number; pending: number; monthNew: number
    featuredCount: number; industryCount: number; points: number
  }
  teamDistribution: { teamCode: string; teamName: string; cnt: number }[]
  featured: MemberCard[]
  latest: MemberCard[]
  total: number
}

export interface MemberFilters {
  teams: { code: string; name: string; side: string; desc: string }[]
  levels: { code: string; name: string }[]
  stages: { code: string; name: string }[]
  industries: { industry: string; cnt: number }[]
}

export function memberCenterFilters() {
  return get<MemberFilters>('/member-center/filters')
}

export function memberHome() {
  return get<MemberHomeData>('/member-center/home')
}

export function memberCards(params: {
  keyword?: string; teamCode?: string; industry?: string; stage?: string; level?: string
  page?: number; size?: number
}) {
  return get<Page<MemberCard>>('/member-center/members', params)
}

/** 会员简介（对外名片） */
export function memberIntro(id: number) {
  return get<MemberCard>(`/member-center/members/${id}`)
}

/** 会员详情（完整档案） */
export function memberDetail(id: number) {
  return get<MemberCard>(`/member-center/members/${id}/detail`)
}

/** 我的名片 */
export function myMemberCard() {
  return get<{ member: MemberCard | null; message?: string }>('/member-center/me')
}

/** 编辑档案（本人或管理员） */
export function updateMemberProfile(id: number, body: Record<string, unknown>) {
  return put<void>(`/member-center/members/${id}/profile`, body)
}

/** 管理员以会员视角浏览其「我的中心」 */
export interface MemberWorkspace {
  account: {
    userId?: number; username?: string; realName?: string; avatar?: string
    roleCode?: string; roleName?: string; memberNo?: string; teamName?: string
    levelName?: string; title?: string; accountStatus?: string; statusText?: string
    status?: number; createTime?: string
  }
  member: MemberCard | null
  perms: { code: string; name: string }[]
  stats: {
    points?: number; rank?: number; materialTotal?: number; materialPassed?: number
    materialPending?: number; studyCount?: number; studyFinished?: number
    examCount?: number; examPassed?: number
  }
}

export function memberWorkspace(id: number) {
  return get<MemberWorkspace>(`/member-center/members/${id}/workspace`)
}

/** 名片访问量 +1 */
export function incrMemberView(id: number) {
  return post<void>(`/member-center/members/${id}/view`)
}
