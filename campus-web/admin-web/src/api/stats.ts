import { get } from '@/utils/request'

export interface PointsTop5 {
  rank: number
  userId: string
  realName: string
  points: number
}

export interface StatsOverview {
  materialTotal: number
  materialPending: number
  materialAuditing: number
  materialPassed: number
  materialRejected: number
  textbookTotal: number
  textbookOnline: number
  learners: number
  studyFinished: number
  examPassRate: number
  videoTotal: number
  videoReady: number
  attrDistribution: { attr: string; cnt: number }[]
  studyTrend: { d: string; cnt: number }[]
  pointsTop5: PointsTop5[]
}

export function statsOverview() {
  return get<StatsOverview>('/stats/overview')
}

export interface MyTextbook {
  id: number
  title: string
  main_attr: string
  difficulty: string
  content_type: string
  duration: number | null
}

export interface MyPathItem {
  stage_no: number
  textbook_id: number
  title: string
  progress: number
}

export interface MyRecentPoint {
  change: number
  reason: string
  ts: string
}

export interface MyWorkbench {
  roleCode: string
  myPoints: number
  myRank: number
  myMaterialTotal: number
  myMaterialPassed: number
  myMaterialPending: number
  myMaterialRejected: number
  myStudyCount: number
  myStudyFinished: number
  myStudyMinutes: number
  myExamCount: number
  myExamPassed: number
  myAgentTasks: number
  myRecentPoints: MyRecentPoint[]
  myTextbooks: MyTextbook[]
  myPath: MyPathItem[]
}

/** 我的工作台：每个角色登录后看到的个人视角数据 */
export function statsMy() {
  return get<MyWorkbench>('/stats/my')
}
