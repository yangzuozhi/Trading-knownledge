import { get, post, del } from '@/utils/request'

/** ---------------- 学习端接口 ---------------- */

export interface BookRow {
  id: number
  title: string
  description?: string
  mainAttr: string
  difficulty: string
  contentType: string
  duration?: number
  chapterCount: number
  learnedChapters: number
  progress: number
  studyMinutes: number
  lastLearnAt?: string | null
}

export interface ChapterRow {
  id: number
  textbookId: number
  title: string
  sortNo: number
  contentUrl?: string | null
  duration?: number | null
  progress: number
  finished: boolean
  lastLearnAt?: string | null
}

export interface BookDetail extends Omit<BookRow, 'lastLearnAt'> {
  chapters: ChapterRow[]
}

export interface LearnOverview {
  bookCount: number
  learningCount: number
  finishedCount: number
  learnedChapters: number
  totalChapters: number
  studyMinutes: number
  points: number
  todoHomework: number
  gradedHomework: number
  avgScore: number
  rank: number
  continueBook: BookRow | null
  upcoming: SessionRow[]
  recentHomeworks: HomeworkRow[]
}

export interface SessionRow {
  id: number
  title: string
  className?: string
  teacherName?: string
  startTime?: string
  duration?: number
  status?: string
  chapterTitle?: string
  textbookTitle?: string
  lessonNo?: number
}

export interface HomeworkQuestion {
  no: number
  type: string
  stem: string
  options?: string[]
  fullScore: number
  refPoints?: string[]
}

export interface HomeworkRow {
  id: number
  title: string
  hwType: string
  description?: string
  deadline?: string | null
  status: string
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
  expired?: boolean
}

export interface HomeworkDetail {
  id: number
  title: string
  description?: string
  hwType: string
  deadline?: string | null
  sessionTitle?: string
  questions: HomeworkQuestion[]
  mySubmit?: {
    id: number
    answers: string
    status: string
    aiScore?: number
    aiComment?: string
    aiLevel?: string
    aiDetail?: string
    finalScore?: number
    finalComment?: string
    submitTime?: string
  } | null
  /** 未交前保存的草稿 */
  myDraft?: {
    answers: string
    elapsedSec?: number
    savedAt?: string
  } | null
  /** 老师复核前可重新作答 */
  canRedo?: boolean
  /** 批改引擎：llm / rule */
  engine?: 'llm' | 'rule' | null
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

export interface SubmitResult {
  submitId: number
  score: number
  level: string
  levelLabel: string
  comment: string
  items: GradeItem[]
  strengths: string[]
  weaknesses: string[]
  nextSteps: string[]
  wordCount: number
  totalPoints: number
  engine?: 'llm' | 'rule'
  engineNote?: string
}

export function learnOverview() {
  return get<LearnOverview>('/learn/overview')
}

export function myBooks(keyword?: string) {
  return get<BookRow[]>('/learn/textbooks', keyword ? { keyword } : undefined)
}

export function bookDetail(id: number) {
  return get<BookDetail>(`/learn/textbooks/${id}`)
}

export function finishChapter(chapterId: number, textbookId: number, durationSec: number) {
  return post<{ finished: boolean; points: number; totalPoints: number }>(
    `/learn/chapters/${chapterId}/finish`, { textbookId, durationSec }
  )
}

export function myHomeworks() {
  return get<HomeworkRow[]>('/learn/homeworks')
}

export function homeworkDetail(id: number) {
  return get<HomeworkDetail>(`/learn/homeworks/${id}`)
}

export function submitHomework(id: number, answers: { no: number; text: string }[]) {
  return post<SubmitResult>(`/learn/homeworks/${id}/submit`, { answers })
}

/** 作业草稿（自动保存） */
export function saveHomeworkDraft(id: number, answers: { no: number; text: string }[], elapsedSec: number) {
  return post<{ savedAt: string; version: number }>(`/learn/homeworks/${id}/draft`, { answers, elapsedSec })
}

export function clearHomeworkDraft(id: number) {
  return del<void>(`/learn/homeworks/${id}/draft`)
}

export interface GradesResp {
  homeworkCount: number
  avgScore: number
  bestScore: number
  points: number
  rank: number
  homeworks: HomeworkRow[]
  exams: unknown[]
}

export function myGrades() {
  return get<GradesResp>('/learn/grades')
}

export interface MeResp {
  realName?: string
  nickname?: string
  teamCode?: string
  company?: string
  position?: string
  headline?: string
  memberId?: number
  points: number
  rank: number
  leaderboard: { userId: number; userName?: string; points?: number }[]
  nextStage?: Record<string, unknown>
}

export function myProfile() {
  return get<MeResp>('/learn/me')
}

/** 学习心跳（进度 + 时长），复用 study 模块 */
export function heartbeat(textbookId: number, chapterId: number | null, progress: number, durationSec: number) {
  return post<void>('/study/heartbeat', { textbookId, chapterId, progress, durationSec })
}

/** 关卡试题 / 交卷（闯关验证） */
export function examQuestions(textbookId: number) {
  return get<{ id: number; q_type: string; content: string; options_json?: string; score: number }[]>(
    `/study/${textbookId}/questions`
  )
}

export function submitExam(textbookId: number, answers: Record<number, string>) {
  return post<{ score: number; passed: boolean; passLine: number }>(`/study/${textbookId}/submit`, { answers })
}
