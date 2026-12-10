/** 六维 / 难度 / 团队 文案映射（与运营端保持一致） */
export const ATTR_LABELS: Record<string, string> = {
  dao: '道', fa: '法', shu: '术', qi: '器', shi: '势', xin: '心'
}

export const DIFFICULTY_LABELS: Record<string, string> = {
  low: '入门',
  middle: '进阶',
  high: '高阶',
  primary: '初级',
  intermediate: '中级',
  advanced: '高级'
}

export const TEAM_LABELS: Record<string, string> = {
  coach: '教练团',
  teacher: '讲师团',
  talent: '人才团',
  traffic: '流量团',
  decision: '决策团'
}

export function formatMinutes(m?: number | null) {
  const v = m || 0
  if (v < 60) return `${v} 分钟`
  return `${Math.floor(v / 60)} 小时 ${v % 60} 分`
}
