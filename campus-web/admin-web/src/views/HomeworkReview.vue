<script setup lang="ts">
import { computed, onMounted, ref } from 'vue'
import { ElMessage, ElMessageBox } from 'element-plus'
import PageBack from '@/components/PageBack.vue'
import {
  teachingHomeworks, homeworkDetail, gradeSubmit, gradeAll, reviewSubmit,
  type HomeworkRow, type SubmitRow, type GradeDetail
} from '@/api/teaching'

const loading = ref(true)
const list = ref<HomeworkRow[]>([])
const filter = ref<'ALL' | 'PUBLISHED' | 'CLOSED'>('ALL')

const cur = ref<HomeworkRow | null>(null)
const questions = ref<{ no: number; stem: string; type: string; fullScore: number }[]>([])
const submits = ref<SubmitRow[]>([])
const detailLoading = ref(false)

const reviewVisible = ref(false)
const curSub = ref<SubmitRow | null>(null)
const form = ref({ finalScore: 0, finalComment: '' })
const saving = ref(false)
const gradingId = ref<number | null>(null)
const gradingAll = ref(false)

/* ---------------- 统计 ---------------- */
const kpi = computed(() => {
  const total = list.value.length
  const submitAll = list.value.reduce((s, h) => s + (h.submitCount || 0), 0)
  const pending = list.value.reduce((s, h) => s + (h.pendingCount || 0), 0)
  const reviewed = list.value.reduce((s, h) => s + (h.reviewedCount || 0), 0)
  const withScore = list.value.filter((h) => h.avgScore != null && h.submitCount > 0)
  const avg = withScore.length
    ? Math.round(withScore.reduce((s, h) => s + Number(h.avgScore || 0), 0) / withScore.length * 10) / 10
    : 0
  return { total, submitAll, pending, reviewed, avg }
})

const shown = computed(() => {
  if (filter.value === 'ALL') return list.value
  return list.value.filter((h) => h.status === filter.value)
})

const curStats = computed(() => {
  const todo = submits.value.filter((s) => s.status === 'SUBMITTED').length
  const ai = submits.value.filter((s) => s.status === 'AI_GRADED').length
  const rv = submits.value.filter((s) => s.status === 'REVIEWED').length
  return { todo, ai, rv, total: submits.value.length }
})

/** 当前作业的批改引擎（取最近一份批改结果） */
const curEngine = computed<'llm' | 'rule' | null>(() => {
  for (const s of submits.value) {
    const d = detailOf(s)
    if (d && d.engine) return d.engine as 'llm' | 'rule'
  }
  return null
})

/* ---------------- 数据加载 ---------------- */
async function loadList(keep = false) {
  loading.value = true
  try {
    list.value = await teachingHomeworks()
    if (keep && cur.value) {
      const hit = list.value.find((h) => h.id === cur.value!.id)
      if (hit) cur.value = hit
    }
    if (!cur.value && list.value.length) {
      // 优先选中「有待批改 / 已收提交」的作业，避免默认落在草稿上看到空表
      const best = list.value.find((h) => (h.pendingCount || 0) > 0)
        || list.value.find((h) => (h.submitCount || 0) > 0)
        || list.value[0]
      await pick(best)
    }
  } finally { loading.value = false }
}

async function pick(h: HomeworkRow) {
  cur.value = h
  detailLoading.value = true
  try {
    const d = await homeworkDetail(h.id)
    questions.value = (d.questions || []) as { no: number; stem: string; type: string; fullScore: number }[]
    submits.value = d.submits || []
  } finally { detailLoading.value = false }
}

/* ---------------- 状态展示 ---------------- */
const STATUS_MAP: Record<string, { label: string; type: 'info' | 'warning' | 'success' | 'primary' }> = {
  SUBMITTED: { label: '待批改', type: 'warning' },
  AI_GRADED: { label: 'AI 已批 / 待复核', type: 'primary' },
  REVIEWED: { label: '已复核', type: 'success' }
}
function stOf(s: string) { return STATUS_MAP[s] || { label: s, type: 'info' as const } }

const HW_MAP: Record<string, { label: string; type: 'info' | 'success' | 'warning' }> = {
  DRAFT: { label: '草稿', type: 'info' },
  PUBLISHED: { label: '收作业中', type: 'success' },
  CLOSED: { label: '已截止', type: 'warning' }
}

function fmt(t?: string) { return t ? t.replace('T', ' ').slice(0, 16) : '—' }

function scoreCls(v?: number | null) {
  if (v == null) return ''
  if (v >= 85) return 'hi'
  if (v >= 60) return 'mid'
  return 'low'
}

function detailOf(s: SubmitRow | null): Record<string, unknown> | null {
  if (!s) return null
  const d = s.aiDetail
  if (d && typeof d === 'object' && Array.isArray((d as Record<string, unknown>).items)) {
    return d as Record<string, unknown>
  }
  return null
}

/** 当前复核提交的 AI 逐题明细 */
const curItems = computed(() => {
  const d = detailOf(curSub.value)
  return d ? (d.items as { no: number; score: number; fullScore: number; coverage: number; hitPoints: string[]; missPoints: string[]; comment: string }[]) : []
})

function itemOf(no: number) {
  return curItems.value.find((x) => Number(x.no) === Number(no)) || null
}

function answerOf(s: SubmitRow, no: number) {
  const arr = Array.isArray(s.answers) ? (s.answers as { no: number; text: string }[]) : []
  return arr.find((a) => Number(a.no) === no)?.text || ''
}

/* ---------------- 批改 ---------------- */
async function doGrade(s: SubmitRow) {
  gradingId.value = s.id
  try {
    await gradeSubmit(s.id)
    ElMessage.success('AI 批改完成，可查看逐题点评或直接复核')
    if (cur.value) await pick(cur.value)
  } finally { gradingId.value = null }
}

async function doGradeAll() {
  if (!cur.value) return
  await ElMessageBox.confirm(
    '将对本作业所有未批改的提交执行 AI 批改，确定继续？', '批量批改', { type: 'info' }
  )
  gradingAll.value = true
  try {
    const r = await gradeAll(cur.value.id)
    ElMessage.success(`已批改 ${r.graded} 份，平均 ${r.avgScore} 分`)
    await pick(cur.value)
    await loadList(true)
  } finally { gradingAll.value = false }
}

/* ---------------- 复核 ---------------- */
function openReview(s: SubmitRow) {
  curSub.value = s
  form.value = {
    finalScore: s.finalScore ?? s.aiScore ?? 0,
    finalComment: s.finalComment ?? s.aiComment ?? ''
  }
  reviewVisible.value = true
}

function useAi() {
  if (curSub.value?.aiScore != null) {
    form.value.finalScore = curSub.value.aiScore
    ElMessage.success('已填入 AI 评分')
  } else {
    ElMessage.warning('该提交还没有 AI 评分')
  }
}

async function doReview() {
  if (!curSub.value) return
  if (form.value.finalScore == null || Number.isNaN(form.value.finalScore)) {
    ElMessage.warning('请填写分数')
    return
  }
  saving.value = true
  try {
    const r = await reviewSubmit(curSub.value.id, {
      finalScore: form.value.finalScore,
      finalComment: form.value.finalComment
    })
    ElMessage.success(r.points > 0 ? `复核完成，学员 +${r.points} 积分` : '复核完成，分数已更新')
    reviewVisible.value = false
    if (cur.value) await pick(cur.value)
    await loadList(true)
  } finally { saving.value = false }
}

onMounted(() => loadList())
</script>

<template>
  <div v-loading="loading" class="hw">
    <header class="hw-head">
      <div class="hh-left">
        <PageBack />
        <div>
          <h2>作业批改台</h2>
          <p class="hh-sub">AI 先批、老师后审 —— 逐题点评可采纳可修改，复核完成自动给学员加积分</p>
        </div>
      </div>
      <el-button v-if="cur" type="primary" :icon="'MagicStick'" :loading="gradingAll"
                 :disabled="!curStats.todo" @click="doGradeAll">
        批量 AI 批改{{ curStats.todo ? `（${curStats.todo}）` : '' }}
      </el-button>
    </header>

    <section class="kpis">
      <div class="kpi">
        <div class="k-l">作业份数</div>
        <div class="k-v">{{ kpi.total }}</div>
        <div class="k-s">已收 {{ kpi.submitAll }} 份提交</div>
      </div>
      <div class="kpi warn">
        <div class="k-l">待批改</div>
        <div class="k-v">{{ kpi.pending }}</div>
        <div class="k-s">点批量批改可一次处理</div>
      </div>
      <div class="kpi ok">
        <div class="k-l">已复核</div>
        <div class="k-v">{{ kpi.reviewed }}</div>
        <div class="k-s">学员已能看到最终分</div>
      </div>
      <div class="kpi">
        <div class="k-l">平均分</div>
        <div class="k-v">{{ kpi.avg || '—' }}</div>
        <div class="k-s">按有提交的作业统计</div>
      </div>
    </section>

    <div class="cols">
      <!-- 左：作业列表 -->
      <aside class="panel">
        <div class="p-head">
          <span>我的作业</span>
          <el-radio-group v-model="filter" size="small">
            <el-radio-button value="ALL">全部</el-radio-button>
            <el-radio-button value="PUBLISHED">收作业</el-radio-button>
            <el-radio-button value="CLOSED">已截止</el-radio-button>
          </el-radio-group>
        </div>
        <div class="hw-list">
          <div v-for="h in shown" :key="h.id" class="hw-item" :class="{ on: cur?.id === h.id }" @click="pick(h)">
            <div class="hi-top">
              <span class="hi-t">{{ h.title }}</span>
              <el-tag :type="HW_MAP[h.status]?.type || 'info'" size="small" effect="plain">
                {{ HW_MAP[h.status]?.label || h.status }}
              </el-tag>
            </div>
            <div class="hi-meta">
              <span>{{ h.className || h.sessionTitle || '未关联班级' }}</span>
              <span v-if="h.chapterTitle">· {{ h.chapterTitle }}</span>
            </div>
            <div class="hi-stat">
              <span class="hs"><i class="d d1"></i>{{ h.submitCount || 0 }} 提交</span>
              <span class="hs"><i class="d d2"></i>{{ h.pendingCount || 0 }} 待批</span>
              <span class="hs"><i class="d d3"></i>{{ h.reviewedCount || 0 }} 已复核</span>
            </div>
          </div>
          <el-empty v-if="!shown.length" description="还没有作业，可到备课中心按章节生成" :image-size="70" />
        </div>
      </aside>

      <!-- 右：提交明细 -->
      <section class="panel main">
        <template v-if="cur">
          <div class="m-head">
            <div>
              <div class="m-t">{{ cur.title }}</div>
              <div class="m-sub">
                {{ cur.className || cur.sessionTitle || '未关联班级' }} ·
                {{ cur.chapterTitle || cur.textbookTitle || '未关联章节' }} ·
                提交 {{ curStats.total }} 份
              </div>
            </div>
            <div class="m-tags">
              <el-tag v-if="curEngine" size="small" :type="curEngine === 'llm' ? 'success' : 'info'" effect="plain">
                <el-icon style="vertical-align: -2px"><component :is="curEngine === 'llm' ? 'MagicStick' : 'Cpu'" /></el-icon>
                {{ curEngine === 'llm' ? '大模型批改' : '规则引擎批改' }}
              </el-tag>
              <el-tag size="small" type="warning" effect="plain">待批 {{ curStats.todo }}</el-tag>
              <el-tag size="small" type="primary" effect="plain">待复核 {{ curStats.ai }}</el-tag>
              <el-tag size="small" type="success" effect="plain">已复核 {{ curStats.rv }}</el-tag>
            </div>
          </div>

          <el-table v-loading="detailLoading" :data="submits" class="tb" empty-text="还没有学员提交">
            <el-table-column label="学员" min-width="130">
              <template #default="{ row }">
                <div class="stu">
                  <span class="ava">{{ (row.userName || '学')[0] }}</span>
                  <span>{{ row.userName || `用户${row.userId}` }}</span>
                </div>
              </template>
            </el-table-column>
            <el-table-column label="状态" width="140">
              <template #default="{ row }">
                <el-tag :type="stOf(row.status).type" size="small" effect="light">
                  {{ stOf(row.status).label }}
                </el-tag>
              </template>
            </el-table-column>
            <el-table-column label="AI 分" width="90" align="center">
              <template #default="{ row }">
                <span class="score" :class="scoreCls(row.aiScore)">{{ row.aiScore ?? '—' }}</span>
              </template>
            </el-table-column>
            <el-table-column label="最终分" width="95" align="center">
              <template #default="{ row }">
                <span class="score final" :class="scoreCls(row.finalScore)">{{ row.finalScore ?? '—' }}</span>
              </template>
            </el-table-column>
            <el-table-column label="提交时间" width="145">
              <template #default="{ row }"><span class="dim">{{ fmt(row.createTime) }}</span></template>
            </el-table-column>
            <el-table-column label="操作" width="215" align="right">
              <template #default="{ row }">
                <el-button v-if="row.status === 'SUBMITTED'" size="small" :icon="'MagicStick'"
                           :loading="gradingId === row.id" @click="doGrade(row)">AI 批改</el-button>
                <el-button size="small" :type="row.status === 'REVIEWED' ? 'default' : 'primary'"
                           :icon="'EditPen'" @click="openReview(row)">
                  {{ row.status === 'REVIEWED' ? '改分' : '复核' }}
                </el-button>
              </template>
            </el-table-column>
          </el-table>
        </template>
        <el-empty v-else description="从左侧选择一份作业" :image-size="90" />
      </section>
    </div>

    <!-- 复核弹窗 -->
    <el-dialog v-model="reviewVisible" title="作业复核" width="980px" top="5vh" destroy-on-close>
      <div v-if="curSub" class="rv">
        <!-- 左：答案与 AI 点评 -->
        <div class="rv-left">
          <div class="rv-sec">
            <div class="rv-h">学员答案</div>
            <div v-for="q in questions" :key="q.no" class="qa">
              <div class="qa-h">
                <span class="qa-no">{{ q.no }}</span>
                <span class="qa-stem">{{ q.stem }}</span>
                <span class="qa-full">{{ q.fullScore }} 分</span>
              </div>
              <div class="qa-ans">{{ answerOf(curSub, q.no) || '（未作答）' }}</div>
              <div v-if="itemOf(q.no)" class="qa-g">
                <div class="qg-score">得分 {{ itemOf(q.no)?.score }} / {{ itemOf(q.no)?.fullScore }} · 覆盖 {{ Math.round(Number(itemOf(q.no)?.coverage ?? 0) * 100) }}%</div>
                <div v-if="itemOf(q.no)?.hitPoints?.length" class="qg-hit">命中：{{ itemOf(q.no)?.hitPoints.join('；') }}</div>
                <div v-if="itemOf(q.no)?.missPoints?.length" class="qg-miss">可补充：{{ itemOf(q.no)?.missPoints.join('；') }}</div>
                <div v-if="itemOf(q.no)?.comment" class="qg-cm">{{ itemOf(q.no)?.comment }}</div>
              </div>
            </div>
            <el-empty v-if="!questions.length" description="该作业没有题目结构" :image-size="60" />
          </div>

          <div v-if="detailOf(curSub)" class="rv-sec ai-sum">
            <div class="rv-h">AI 整体评价 <el-tag size="small" effect="plain">{{ detailOf(curSub)?.levelLabel }}</el-tag></div>
            <p class="ai-cm">{{ detailOf(curSub)?.comment }}</p>
            <div v-if="(detailOf(curSub)?.strengths as string[])?.length" class="ai-li">
              <b>亮点</b>
              <span v-for="x in (detailOf(curSub)?.strengths as string[])" :key="x">{{ x }}</span>
            </div>
            <div v-if="(detailOf(curSub)?.weaknesses as string[])?.length" class="ai-li weak">
              <b>待提升</b>
              <span v-for="x in (detailOf(curSub)?.weaknesses as string[])" :key="x">{{ x }}</span>
            </div>
          </div>
        </div>

        <!-- 右：评分 -->
        <div class="rv-right">
          <div class="rv-stu">
            <span class="ava big">{{ (curSub.userName || '学')[0] }}</span>
            <div>
              <div class="rs-n">{{ curSub.userName || `用户${curSub.userId}` }}</div>
              <div class="rs-m">AI 分 {{ curSub.aiScore ?? '未批' }} · {{ fmt(curSub.createTime) }} 提交</div>
            </div>
          </div>

          <div class="rv-field">
            <label>最终得分</label>
            <div class="sc-row">
              <el-input-number v-model="form.finalScore" :min="0" :max="100" :step="5" size="large" />
              <span class="sc-max">/ 100</span>
            </div>
            <div class="sc-bar">
              <div class="sc-fill" :class="scoreCls(form.finalScore)"
                   :style="{ width: Math.max(0, Math.min(100, form.finalScore || 0)) + '%' }"></div>
            </div>
            <div class="sc-quick">
              <button v-for="v in [60, 70, 80, 90]" :key="v" class="qbtn" @click="form.finalScore = v">{{ v }}</button>
              <button class="qbtn ai" @click="useAi">采纳 AI 分</button>
            </div>
          </div>

          <div class="rv-field">
            <label>评语（学员可见）</label>
            <el-input v-model="form.finalComment" type="textarea" :rows="7" maxlength="500" show-word-limit
                      placeholder="给学员的具体建议：哪里做得好、哪里需要补…" />
          </div>

          <el-alert type="info" :closable="false" show-icon
                    title="复核后学员立刻能看到最终分；首次复核会按分数自动加积分（≥60 分 +10）" />
        </div>
      </div>
      <template #footer>
        <el-button @click="reviewVisible = false">取消</el-button>
        <el-button type="primary" :loading="saving" @click="doReview">确认复核</el-button>
      </template>
    </el-dialog>
  </div>
</template>

<style scoped>
.hw { display: flex; flex-direction: column; gap: 14px; }
.hw-head { display: flex; align-items: flex-start; justify-content: space-between; gap: 16px; }
.hh-left { display: flex; align-items: flex-start; gap: 12px; }
.hw-head h2 { margin: 0; font-size: 19px; font-weight: 750; }
.hh-sub { margin: 6px 0 0; font-size: 12.5px; color: var(--c-text-sub); }

.kpis { display: grid; grid-template-columns: repeat(4, 1fr); gap: 12px; }
.kpi {
  background: #fff; border: 1px solid var(--c-border); border-radius: 12px; padding: 14px 16px;
  position: relative; overflow: hidden;
}
.kpi::after {
  content: ''; position: absolute; right: -20px; top: -20px; width: 70px; height: 70px;
  border-radius: 50%; background: #eef2ff;
}
.kpi.warn::after { background: #fffbeb; }
.kpi.ok::after { background: #ecfdf5; }
.k-l { font-size: 12.5px; color: var(--c-text-sub); }
.k-v { font-size: 26px; font-weight: 800; margin-top: 4px; font-variant-numeric: tabular-nums; position: relative; }
.k-s { font-size: 11.5px; color: #94a3b8; margin-top: 3px; position: relative; }

.cols { display: grid; grid-template-columns: 322px 1fr; gap: 14px; align-items: start; }
.panel { background: #fff; border: 1px solid var(--c-border); border-radius: 12px; padding: 14px; }
.p-head { display: flex; align-items: center; justify-content: space-between; gap: 8px; margin-bottom: 10px; }
.p-head > span { font-size: 13.5px; font-weight: 700; }
.hw-list { display: flex; flex-direction: column; gap: 8px; max-height: calc(100vh - 330px); overflow-y: auto; }
.hw-item {
  border: 1px solid var(--c-border); border-radius: 10px; padding: 11px 12px; cursor: pointer;
  transition: border-color 0.15s, background 0.15s;
}
.hw-item:hover { background: #fafbff; border-color: #c7d2fe; }
.hw-item.on { background: #eef2ff; border-color: #a5b4fc; }
.hi-top { display: flex; align-items: flex-start; justify-content: space-between; gap: 8px; }
.hi-t { font-size: 13px; font-weight: 650; line-height: 1.4; }
.hi-meta { font-size: 11.5px; color: var(--c-text-sub); margin-top: 5px; }
.hi-stat { display: flex; gap: 12px; margin-top: 8px; }
.hs { display: inline-flex; align-items: center; gap: 4px; font-size: 11px; color: #94a3b8; }
.d { width: 6px; height: 6px; border-radius: 50%; display: inline-block; }
.d1 { background: #94a3b8; } .d2 { background: #f59e0b; } .d3 { background: #10b981; }

.m-head { display: flex; align-items: flex-start; justify-content: space-between; gap: 12px; margin-bottom: 12px; }
.m-t { font-size: 15px; font-weight: 700; }
.m-sub { font-size: 12px; color: var(--c-text-sub); margin-top: 5px; }
.m-tags { display: flex; gap: 6px; flex: none; }
.tb :deep(.el-table__inner-wrapper) { font-size: 13px; }
.stu { display: flex; align-items: center; gap: 8px; }
.ava {
  width: 26px; height: 26px; border-radius: 50%; display: grid; place-items: center; flex: none;
  background: #eef2ff; color: var(--c-primary); font-size: 12px; font-weight: 700;
}
.ava.big { width: 40px; height: 40px; font-size: 16px; }
.score { font-weight: 700; font-variant-numeric: tabular-nums; }
.score.hi { color: #059669; } .score.mid { color: #d97706; } .score.low { color: #dc2626; }
.score.final { font-size: 14px; }
.dim { color: #94a3b8; font-size: 12px; }

/* 复核弹窗 */
.rv { display: grid; grid-template-columns: 1fr 342px; gap: 18px; }
.rv-left { display: flex; flex-direction: column; gap: 14px; max-height: 66vh; overflow-y: auto; padding-right: 4px; }
.rv-sec { border: 1px solid var(--c-border); border-radius: 11px; padding: 12px 14px; }
.rv-h {
  font-size: 12.5px; font-weight: 700; color: var(--c-text-sub); margin-bottom: 10px;
  display: flex; align-items: center; gap: 8px;
}
.qa { padding: 10px 0; border-top: 1px dashed #eef1f6; }
.qa:first-of-type { border-top: 0; padding-top: 0; }
.qa-h { display: flex; align-items: flex-start; gap: 8px; }
.qa-no {
  width: 20px; height: 20px; border-radius: 6px; background: #eef2ff; color: var(--c-primary);
  font-size: 11px; font-weight: 700; display: grid; place-items: center; flex: none;
}
.qa-stem { flex: 1; font-size: 13px; font-weight: 600; line-height: 1.5; }
.qa-full { font-size: 11px; color: #94a3b8; flex: none; }
.qa-ans {
  margin-top: 7px; font-size: 12.5px; line-height: 1.7; color: #334155; white-space: pre-wrap;
  background: #f8fafc; border-radius: 8px; padding: 8px 10px;
}
.qa-g { margin-top: 8px; padding-left: 28px; display: flex; flex-direction: column; gap: 3px; }
.qg-score { font-size: 11.5px; font-weight: 600; color: var(--c-primary); }
.qg-hit { font-size: 11.5px; color: #059669; line-height: 1.6; }
.qg-miss { font-size: 11.5px; color: #d97706; line-height: 1.6; }
.qg-cm { font-size: 11.5px; color: #94a3b8; line-height: 1.6; }

.ai-sum .ai-cm { margin: 0 0 10px; font-size: 12.5px; line-height: 1.75; color: #475569; }
.ai-li { display: flex; flex-wrap: wrap; gap: 6px; align-items: baseline; margin-top: 6px; }
.ai-li b { font-size: 11.5px; color: #059669; flex: none; }
.ai-li span {
  font-size: 11.5px; background: #ecfdf5; color: #047857; border-radius: 5px; padding: 2px 7px;
}
.ai-li.weak b { color: #d97706; }
.ai-li.weak span { background: #fffbeb; color: #b45309; }

.rv-right { display: flex; flex-direction: column; gap: 16px; }
.rv-stu { display: flex; align-items: center; gap: 11px; }
.rs-n { font-size: 14px; font-weight: 700; }
.rs-m { font-size: 11.5px; color: var(--c-text-sub); margin-top: 3px; }
.rv-field { display: flex; flex-direction: column; gap: 8px; }
.rv-field > label { font-size: 12.5px; font-weight: 650; color: var(--c-text-sub); }
.sc-row { display: flex; align-items: baseline; gap: 8px; }
.sc-row :deep(.el-input-number) { width: 140px; }
.sc-max { font-size: 12px; color: #94a3b8; }
.sc-bar { height: 6px; border-radius: 99px; background: #f1f5f9; overflow: hidden; }
.sc-fill { height: 100%; border-radius: 99px; transition: width 0.2s; background: #6366f1; }
.sc-fill.hi { background: #10b981; } .sc-fill.mid { background: #f59e0b; } .sc-fill.low { background: #ef4444; }
.sc-quick { display: flex; gap: 6px; flex-wrap: wrap; }
.qbtn {
  border: 1px solid var(--c-border); background: #fff; border-radius: 7px; padding: 4px 10px;
  font-size: 12px; cursor: pointer; color: var(--c-text-sub);
}
.qbtn:hover { border-color: var(--c-primary); color: var(--c-primary); }
.qbtn.ai { border-color: #ddd6fe; background: #f5f3ff; color: #7c3aed; }
</style>
