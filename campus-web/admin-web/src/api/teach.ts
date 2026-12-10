import { get, post, put, del } from '@/utils/request'

export interface TeachClass {
  id: number
  classCode: string
  name: string
  textbookId: number | null
  textbookTitle?: string
  teacherId: number
  teacherName?: string
  startDate?: string
  endDate?: string
  capacity: number
  studentCount: number
  status: 'PLANNING' | 'ONGOING' | 'FINISHED'
  description?: string
  sessionCount: number
  finishedCount: number
  nextTime?: string
}

export interface TeachSession {
  id: number
  classId: number
  className?: string
  title: string
  textbookId: number | null
  textbookTitle?: string
  chapterId: number | null
  chapterTitle?: string
  lessonNo: number
  mode: 'LIVE' | 'FACE' | 'RECORDED'
  room?: string
  liveUrl?: string
  startTime: string
  duration: number
  status: 'SCHEDULED' | 'ONGOING' | 'FINISHED' | 'CANCELED'
  teacherId: number
  teacherName?: string
  videoId: number | null
  videoStatus?: string
  replayUrl?: string
  homework?: string
}

export interface TeachOverview {
  totalSessions: number
  finishedSessions: number
  upcomingSessions: number
  finishedMinutes: number
  classCount: number
  studentCount: number
  classes: TeachClass[]
  upcoming: TeachSession[]
}

export function teachOverview() {
  return get<TeachOverview>('/teach/overview')
}

export function listClasses(params?: { mine?: boolean; status?: string }) {
  return get<{ records: TeachClass[]; total: number; ongoing: number; planning: number; finished: number }>(
    '/teach/classes', params
  )
}

export function createClass(body: Record<string, unknown>) {
  return post<{ classId: number }>('/teach/classes', body)
}

export function updateClass(id: number, body: Record<string, unknown>) {
  return put<void>(`/teach/classes/${id}`, body)
}

export function deleteClass(id: number) {
  return del<void>(`/teach/classes/${id}`)
}

export function listSessions(params?: { classId?: number; status?: string; mine?: boolean }) {
  return get<TeachSession[]>('/teach/sessions', params)
}

export function createSession(body: Record<string, unknown>) {
  return post<{ sessionId: number }>('/teach/sessions', body)
}

export function updateSession(id: number, body: Record<string, unknown>) {
  return put<void>(`/teach/sessions/${id}`, body)
}

export function finishSession(id: number, body: Record<string, unknown>) {
  return post<void>(`/teach/sessions/${id}/finish`, body)
}

export function deleteSession(id: number) {
  return del<void>(`/teach/sessions/${id}`)
}
