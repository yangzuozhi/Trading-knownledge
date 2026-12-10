export function formatSize(bytes?: number | null): string {
  if (!bytes) return '-'
  const units = ['B', 'KB', 'MB', 'GB']
  let i = 0
  let n = bytes
  while (n >= 1024 && i < units.length - 1) { n /= 1024; i++ }
  return `${n.toFixed(1)} ${units[i]}`
}

export function formatDuration(sec?: number | null): string {
  if (!sec) return '-'
  const m = Math.floor(sec / 60)
  const s = sec % 60
  return `${m}分${String(s).padStart(2, '0')}秒`
}

/** 六维分类（道法术器势心） */
export const ATTR_LABELS: Record<string, string> = {
  dao: '道', fa: '法', shu: '术', qi: '器', shi: '势', xin: '心'
}
export const ROLE_LABELS: Record<string, string> = {
  coach: '教练团', teacher: '讲师团', talent: '人才团', traffic: '流量团', decision: '决策团'
}
export const DIFFICULTY_LABELS: Record<string, string> = {
  primary: '入门', middle: '进阶', high: '高阶'
}
export const AUDIT_LABELS: Record<string, string> = {
  PENDING: '待审核', AUDITING: '审核中', PASSED: '已通过', REJECTED: '已驳回'
}
export const FILE_TYPE_LABELS: Record<string, string> = {
  pdf: 'PDF', ppt: 'PPT', doc: '文档', img: '图片', audio: '音频', video: '视频'
}

/** 团队标签（学习端沿用，等价于 ROLE_LABELS） */
export const TEAM_LABELS: Record<string, string> = ROLE_LABELS

/** 学习时长文案：<60 分钟按分钟展示，否则换算成小时+分钟 */
export function formatMinutes(m?: number | null) {
  const v = m || 0
  if (v < 60) return `${v} 分钟`
  return `${Math.floor(v / 60)} 小时 ${v % 60} 分`
}
