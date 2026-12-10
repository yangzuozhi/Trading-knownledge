import { get, post, del } from '@/utils/request'

/** ---------------- 学员端 V2：学习中心 / 数据中心 / 会员中心 / 设置中心 ---------------- */

/** 统一任务模型（章节 / 作业 / 课次 / 目标） */
export interface LearnTask {
  taskType: 'CHAPTER' | 'HOMEWORK' | 'SESSION' | 'GOAL'
  bizId: number
  textbookId?: number | null
  chapterId?: number | null
  title: string
  bookTitle?: string | null
  chapterTitle?: string | null
  mainAttr?: string | null
  contentType?: string | null
  className?: string | null
  teacherName?: string | null
  sessionTitle?: string | null
  hwType?: string | null
  goalType?: string | null
  priority?: string | null
  chapterIndex?: number
  chapterCount?: number
  duration?: number | null
  targetMinutes?: number | null
  progress: number
  status: 'TODO' | 'DOING' | 'DONE'
  deadline?: string | null
  expired?: boolean
  score?: number | null
  startTime?: string | null
  lastLearnAt?: string | null
  submitTime?: string | null
  actionUrl?: string | null
  actionText?: string
  sortNo?: number
}

export interface TypeCount {
  todo: number
  doing: number
  done: number
}

export interface CenterResp {
  tab: string
  counts: { todo: number; doing: number; done: number; total: number }
  typeCounts: Record<string, TypeCount>
  todo: LearnTask[]
  doing: LearnTask[]
  done: LearnTask[]
  urgent: LearnTask | null
  weekDone: number
  weekGoal: number
}

export function learnCenter(params?: { tab?: string; keyword?: string; type?: string }) {
  return get<CenterResp>('/learn/center', params)
}

/** ---------------- 学习目标 ---------------- */
export interface GoalRow {
  id: number
  title: string
  goalType: string
  textbookId?: number | null
  chapterId?: number | null
  textbookTitle?: string | null
  chapterTitle?: string | null
  targetMinutes?: number
  targetDate?: string | null
  priority: string
  status: string
  createTime?: string
}

export function myGoals() {
  return get<GoalRow[]>('/learn/goals')
}

export function createGoal(body: Partial<GoalRow> & { title: string }) {
  return post<GoalRow>('/learn/goals', body)
}

export function updateGoal(id: number, body: Partial<GoalRow>) {
  return post<void>(`/learn/goals/${id}`, body)
}

export function doneGoal(id: number) {
  return post<{ points: number; totalPoints: number }>(`/learn/goals/${id}/done`)
}

export function deleteGoal(id: number) {
  return del<void>(`/learn/goals/${id}`)
}

/** ---------------- 数据中心 ---------------- */
export interface TrendPoint {
  date: string
  label: string
  minutes: number
  chapters: number
}

export interface AbilityRow {
  attr: string
  label: string
  total: number
  finished: number
  score: number
}

export interface CalendarCell {
  date: string
  minutes: number
  level: number
}

export interface PointFlow {
  id: number
  changeVal: number
  reason: string
  bizType?: string
  createTime: string
}

export interface DataCenterResp {
  kpi: {
    totalMinutes: number
    spanMinutes: number
    activeDays: number
    streak: number
    chapterDone: number
    chapterAll: number
    hwDone: number
    hwAll: number
    doneCnt: number
    doingCnt: number
    todoCnt: number
  }
  trend: TrendPoint[]
  calendar: CalendarCell[]
  abilities: AbilityRow[]
  scoreDist: { label: string; count: number }[]
  avgScore: number
  bestScore: number
  points: number
  rank: number
  pointsFlow: PointFlow[]
  span: number
}

export function dataCenter(days = 14) {
  return get<DataCenterResp>('/learn/data', { days })
}

/** ---------------- 会员中心 ---------------- */
export interface RightRow {
  name: string
  needLevel: number
  icon: string
  state: string
  unlocked: boolean
}

export interface ShopItem {
  name: string
  price: number
  icon: string
  desc: string
}

export interface MissionRow {
  name: string
  points: number
  bizType: string
  state: string
  desc: string
}

export interface LeaderRow {
  rank: number
  userId: string
  realName?: string
  points: number
}

export interface MemberCenterResp {
  points: number
  level: number
  levelName: string
  levelIcon: string
  nextLevel: number
  nextLevelName: string
  nextNeed: number | null
  currentBase: number
  toNext: number
  rank: number
  memberNo?: string | null
  joinDate?: string | null
  teamCode?: string | null
  rights: RightRow[]
  shop: ShopItem[]
  missions: MissionRow[]
  leaderboard: LeaderRow[]
  levels: { rows: { level: number; name: string; icon: string; base: number }[] }
}

export function memberCenter() {
  return get<MemberCenterResp>('/learn/member')
}

/** ---------------- 设置中心 ---------------- */
export interface ProfileRow {
  memberNo?: string
  realName?: string
  nickname?: string
  phone?: string
  email?: string
  company?: string
  position?: string
  city?: string
  industry?: string
  joinDate?: string
  avatar?: string
  headline?: string
}

export interface SettingRow {
  dailyMinutes: number
  remindTime: string
  remindEnabled: number
  emailEnabled: number
  smsEnabled: number
  homeworkNotice: number
  liveNotice: number
  gradeNotice: number
  playSpeed: string
  subtitleOn: number
  theme: string
  fontSize: string
}

export interface SettingsResp {
  profile: ProfileRow
  setting: SettingRow
  unreadNotice: number
  security: {
    lastLogin: string
    loginCount: number
    deviceCount: number
    passwordLevel: string
  }
}

export function getSettings() {
  return get<SettingsResp>('/learn/settings')
}

export function saveSettings(body: Partial<SettingRow>) {
  return post<SettingRow>('/learn/settings', body)
}

export function saveProfile(body: Partial<ProfileRow>) {
  return post<void>('/learn/settings/profile', body)
}

/** ---------------- 笔记 ---------------- */
export interface NoteRow {
  id?: number
  textbookId?: number | null
  chapterId?: number | null
  title: string
  content?: string
  tags?: string
  minuteSec?: number
  pinned?: number
  createTime?: string
}

export function myNotes(textbookId?: number) {
  return get<NoteRow[]>('/learn/notes', textbookId ? { textbookId } : undefined)
}

export function saveNote(body: NoteRow) {
  return post<NoteRow>('/learn/notes', body)
}

export function deleteNote(id: number) {
  return del<void>(`/learn/notes/${id}`)
}

/** ---------------- 收藏 ---------------- */
export interface FavoriteRow {
  id: number
  bizType: string
  bizId: number
  title?: string
  createTime?: string
}

export function myFavorites() {
  return get<FavoriteRow[]>('/learn/favorites')
}

export function toggleFavorite(bizType: string, bizId: number, title?: string) {
  return post<{ favorite: boolean }>('/learn/favorites/toggle', { bizType, bizId, title })
}

/** ---------------- 作业中心 ---------------- */
export interface HwCenterRow {
  id: number
  title: string
  hwType: string
  description?: string
  deadline?: string | null
  sessionTitle?: string
  chapterTitle?: string
  textbookTitle?: string
  submitCount?: number
  myStatus: 'TODO' | 'SUBMITTED' | 'GRADED'
  mySubmitId?: number | null
  myScore?: number | null
  myComment?: string | null
  myLevel?: string | null
  submitTime?: string | null
  gradedTime?: string | null
  expired?: boolean
  /** 距截止小时数（负数=已过期） */
  leftHours?: number | null
  engine?: 'ai' | 'teacher' | null
}

export interface HwCenter {
  kpi: {
    todo: number
    pending: number
    graded: number
    total: number
    expiredTodo: number
    avgScore: number
    bestScore: number
    onTimeRate: number
    submitRate: number
  }
  list: HwCenterRow[]
  byType: { type: string; label?: string; total: number; done: number; todo: number; progress: number; avgScore: number }[]
  byBook: { bookTitle: string; total: number; done: number; progress: number; avgScore: number }[]
  trend: { title: string; score: number; time?: string; type: string }[]
  upcoming: HwCenterRow[]
}

export function homeworkCenter() {
  return get<HwCenter>('/learn/homework-center')
}
