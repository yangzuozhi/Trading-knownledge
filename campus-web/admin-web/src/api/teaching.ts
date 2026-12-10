import { del, get, post } from '@/utils/request'

/** ---------------- 教练端 / 讲师端 教学工作台 ---------------- */

export interface TeachingOverview {
  myTextbooks: number
  totalSessions: number
  todoSessions: number
  ongoingSessions: number
  doneSessions: number
  homeworkCount: number
  publishHomework: number
  submitCount: number
  pendingGrade: number
  avgScore: number
  nextSession: TeachSessionRow | null
  recentHomeworks: HomeworkRow[]
}

export interface TeachSessionRow {
  id: number
  classId: number
  className?: string
  classCode?: string
  title: string
  textbookId?: number | null
  textbookTitle?: string
  chapterId?: number | null
  chapterTitle?: string
  lessonNo: number
  mode: string
  room?: string
  startTime: string
  duration: number
  status: 'SCHEDULED' | 'ONGOING' | 'FINISHED' | 'CANCELED'
  teacherId: number
  teacherName?: string
  homeworkCount?: number
}

export interface PrepChapter {
  id: number
  title: string
  duration?: number | null
  sortNo?: number
  scheduled: boolean
  sessionId?: number | null
  sessionStart?: string | null
  sessionStatus?: string | null
  homeworkCount: number
}

export interface PrepTextbook {
  id: number
  title: string
  mainAttr: string
  difficulty: string
  duration?: number | null
  description?: string | null
  status: number
  chapters: PrepChapter[]
  chapterCount: number
  scheduledCount: number
}

export interface PrepClass {
  id: number
  name: string
  classCode: string
  textbookTitle?: string
  status: string
  studentCount: number
}

export interface PrepResp {
  textbooks: PrepTextbook[]
  classes: PrepClass[]
}

export interface HomeworkQuestion {
  no: number
  type: string
  stem: string
  refPoints: string[]
  fullScore: number
}

export interface HomeworkRow {
  id: number
  sessionId?: number | null
  classId?: number | null
  textbookId?: number | null
  chapterId?: number | null
  title: string
  hwType: string
  description?: string | null
  deadline?: string | null
  status: 'DRAFT' | 'PUBLISHED' | 'CLOSED'
  createTime?: string
  questions?: string
  sessionTitle?: string
  className?: string
  textbookTitle?: string
  chapterTitle?: string
  submitCount: number
  pendingCount: number
  reviewedCount: number
  avgScore?: number | null
}

export interface GradeItem {
  no: number
  type: string
  stem: string
  fullScore: number
  score: number
  coverage: number
  hitPoints: string[]
  missPoints: string[]
  comment: string
  advice: string
}

export interface GradeDetail {
  totalScore: number
  level: 'EXCELLENT' | 'GOOD' | 'PASS' | 'WEAK'
  levelLabel: string
  comment: string
  wordCount: number
  items: GradeItem[]
  strengths: string[]
  weaknesses: string[]
  nextSteps: string[]
  /** 批改引擎：llm=大模型，rule=内置规则 */
  engine?: 'llm' | 'rule'
  engineNote?: string
}

export interface SubmitRow {
  id: number
  homeworkId: number
  userId: number
  userName?: string
  answers?: { no: number; text: string }[] | unknown
  status: 'SUBMITTED' | 'AI_GRADED' | 'REVIEWED'
  aiScore?: number | null
  aiDetail?: GradeDetail | unknown
  aiComment?: string | null
  aiLevel?: string | null
  aiTime?: string | null
  finalScore?: number | null
  finalComment?: string | null
  gradedTime?: string | null
  createTime?: string
}

export function teachingOverview() {
  return get<TeachingOverview>('/teaching/overview')
}

export function teachingPrep() {
  return get<PrepResp>('/teaching/prep')
}

export function scheduleChapters(body: {
  classId: number
  chapterIds: number[]
  startDate: string
  time?: string
  duration?: number
  gapDays?: number
  mode?: string
}) {
  return post<{ scheduled: number; sessions: { sessionId: number; title: string; startTime: string }[] }>(
    '/teaching/schedule', body
  )
}

export function teachingSessions(scope?: 'todo' | 'done') {
  return get<TeachSessionRow[]>('/teaching/sessions', { scope })
}

export function startSession(id: number) {
  return post<void>(`/teaching/sessions/${id}/start`)
}

export function finishSession(id: number, body?: Record<string, unknown>) {
  return post<{ sessionId: number; status: string }>(`/teaching/sessions/${id}/finish`, body ?? {})
}

export function teachingHomeworks(params?: { sessionId?: number; status?: string }) {
  return get<HomeworkRow[]>('/teaching/homeworks', params)
}

export function homeworkDetail(id: number) {
  return get<{ homework: HomeworkRow; questions: HomeworkQuestion[]; submits: SubmitRow[] }>(
    `/teaching/homeworks/${id}`
  )
}

export function generateQuestions(body: { chapterId: number; count?: number }) {
  return post<{
    chapterId: number
    chapterTitle: string
    textbookId: number
    title: string
    questions: HomeworkQuestion[]
    generator: string
  }>('/teaching/homeworks/generate', body)
}

export function saveHomework(body: {
  id?: number
  sessionId?: number | null
  classId?: number | null
  textbookId?: number | null
  chapterId?: number | null
  title: string
  hwType?: string
  description?: string
  deadline?: string | null
  questions: HomeworkQuestion[]
  status?: string
}) {
  return post<{ id: number }>('/teaching/homeworks', body)
}

export function publishHomework(id: number) {
  return post<void>(`/teaching/homeworks/${id}/publish`)
}

export function closeHomework(id: number) {
  return post<void>(`/teaching/homeworks/${id}/close`)
}

export function deleteHomework(id: number) {
  return del<void>(`/teaching/homeworks/${id}`)
}

export function gradeSubmit(id: number) {
  return post<{ submitId: number; aiScore: number; aiLevel: string; detail: GradeDetail }>(
    `/teaching/submits/${id}/grade`
  )
}

export function gradeAll(homeworkId: number) {
  return post<{ graded: number; total: number; avgScore: number }>(`/teaching/homeworks/${homeworkId}/grade-all`)
}

export function reviewSubmit(id: number, body: { finalScore?: number; finalComment?: string }) {
  return post<{ submitId: number; finalScore: number; status: string; points: number }>(
    `/teaching/submits/${id}/review`, body
  )
}

/** ---------------- 备课课件（教师自传） ---------------- */

export interface CoursewareRow {
  id: number
  ownerId: number
  title: string
  fileName: string
  fileExt: string
  fileSize: number
  contentType?: string
  chapterId?: number | null
  chapterTitle?: string | null
  textbookId?: number | null
  textbookTitle?: string | null
  remark?: string
  createdAt: string
  ownerName?: string
}

export function listCoursewares(keyword?: string) {
  return get<CoursewareRow[]>('/teaching/coursewares', keyword ? { keyword } : undefined)
}

export function uploadCourseware(
  file: File,
  extra?: { title?: string; chapterId?: number; textbookId?: number; remark?: string }
) {
  const fd = new FormData()
  fd.append('file', file)
  if (extra?.title) fd.append('title', extra.title)
  if (extra?.chapterId) fd.append('chapterId', String(extra.chapterId))
  if (extra?.textbookId) fd.append('textbookId', String(extra.textbookId))
  if (extra?.remark) fd.append('remark', extra.remark)
  return post<{ id: number; title: string; fileName: string }>('/teaching/coursewares', fd)
}

export function updateCourseware(id: number, body: { title?: string; chapterId?: number | null; textbookId?: number | null; remark?: string }) {
  return post<void>(`/teaching/coursewares/${id}`, body)
}

export function deleteCourseware(id: number) {
  return del<void>(`/teaching/coursewares/${id}`)
}
