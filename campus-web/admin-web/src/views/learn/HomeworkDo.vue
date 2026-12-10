<script setup lang="ts">
import { computed, nextTick, onBeforeUnmount, onMounted, ref, watch } from 'vue'
import { useRoute, useRouter } from 'vue-router'
import { ElMessage, ElMessageBox } from 'element-plus'
import {
  homeworkDetail, submitHomework, saveHomeworkDraft,
  type HomeworkDetail, type SubmitResult, type GradeItem
} from '@/api/learn'

const route = useRoute()
const router = useRouter()
const id = computed(() => Number(route.params.id))

const loading = ref(true)
const saving = ref(false)
const hw = ref<HomeworkDetail | null>(null)
const answers = ref<Record<number, string>>({})
const result = ref<SubmitResult | null>(null)
const redoMode = ref(false)

/* ---------------- 计时与草稿 ---------------- */
const elapsed = ref(0)
const lastSavedAt = ref<string | null>(null)
const draftState = ref<'idle' | 'saving' | 'saved' | 'error'>('idle')
let tick: number | undefined
let saveTimer: number | undefined
let dirty = false

function fmtClock(s: number) {
  const m = Math.floor(s / 60), ss = s % 60
  return `${String(m).padStart(2, '0')}:${String(ss).padStart(2, '0')}`
}
function fmtTime(t?: string | null) {
  if (!t) return ''
  return t.replace('T', ' ').slice(11, 19)
}

const submitted = computed(() => !!hw.value?.mySubmit && !redoMode.value)
const canRedo = computed(() => !!hw.value?.canRedo && !!hw.value?.mySubmit)

const myAnswers = computed<Record<number, string>>(() => {
  const raw = hw.value?.mySubmit?.answers
  if (!raw) return {}
  try {
    const arr = JSON.parse(raw) as { no: number; text: string }[]
    return Object.fromEntries(arr.map((a) => [a.no, a.text]))
  } catch { return {} }
})

/** AI 逐题明细 */
const historyItems = computed<GradeItem[]>(() => {
  const raw = hw.value?.mySubmit?.aiDetail
  if (!raw) return []
  try {
    return (JSON.parse(raw).items || []) as GradeItem[]
  } catch { return [] }
})

const historyDetail = computed<Record<string, unknown> | null>(() => {
  const raw = hw.value?.mySubmit?.aiDetail
  if (!raw) return null
  try { return JSON.parse(raw) } catch { return null }
})

const score = computed(() =>
  result.value?.score ?? hw.value?.mySubmit?.finalScore ?? hw.value?.mySubmit?.aiScore ?? null
)

const engine = computed<'llm' | 'rule' | null>(() => {
  if (result.value?.engine) return result.value.engine
  const e = (historyDetail.value?.engine as string) || hw.value?.engine
  return e === 'llm' || e === 'rule' ? e : null
})

/* ---------------- 作答统计 ---------------- */
const total = computed(() => hw.value?.questions.length || 0)
const answeredCount = computed(() =>
  (hw.value?.questions || []).filter((q) => (answers.value[q.no] || '').trim().length > 0).length
)
const percent = computed(() => (total.value ? Math.round((answeredCount.value / total.value) * 100) : 0))
const wordCount = computed(() =>
  Object.values(answers.value).join('').replace(/\s/g, '').length
)
const lowWordList = computed(() =>
  (hw.value?.questions || []).filter((q) => {
    const t = (answers.value[q.no] || '').trim().length
    return t > 0 && t < 40
  })
)
const emptyList = computed(() =>
  (hw.value?.questions || []).filter((q) => !(answers.value[q.no] || '').trim())
)

function wordOf(no: number) {
  return (answers.value[no] || '').replace(/\s/g, '').length
}

/** 答题框架提示（按题型给结构，不直接给答案） */
const FRAMES: Record<string, string[]> = {
  概念理解: ['它要解决的核心问题是什么', '关键概念用自己的话怎么定义', '在整本教材的框架里处于什么位置'],
  问题诊断: ['列出 3 类典型问题', '每类问题背后的原因', '如果不解决，会造成什么后果'],
  案例迁移: ['场景背景：公司 / 阶段 / 规模', '你的具体动作（做了什么，分几步）', '结果与数据（越具体越好）'],
  落地实践: ['3~5 条可执行动作', '每条标注优先级', '每条给出完成标准（怎么算做完）']
}
function frameOf(type: string) {
  return FRAMES[type] || ['先给结论', '再给依据（数据 / 案例）', '最后说怎么做']
}

/* ---------------- 导航 ---------------- */
const activeNo = ref<number | null>(null)
function gotoQ(no: number) {
  activeNo.value = no
  const el = document.getElementById(`q-${no}`)
  if (el) el.scrollIntoView({ behavior: 'smooth', block: 'start' })
}

/* ---------------- 数据加载 ---------------- */
async function load() {
  loading.value = true
  try {
    hw.value = await homeworkDetail(id.value)
    if (submitted.value) {
      result.value = null
    } else {
      initAnswers()
    }
    if (hw.value.questions.length) activeNo.value = hw.value.questions[0].no
  } finally { loading.value = false }
}

/** 初始化作答区：优先恢复草稿，其次回填上次提交（重新作答时） */
function initAnswers() {
  const init: Record<number, string> = {}
  hw.value?.questions.forEach((q) => { init[q.no] = '' })

  let restoredDraft = false
  const draftRaw = hw.value?.myDraft?.answers
  if (draftRaw) {
    try {
      const arr = JSON.parse(draftRaw) as { no: number; text: string }[]
      arr.forEach((a) => { if (a && a.no != null) init[a.no] = a.text || '' })
      restoredDraft = arr.some((a) => (a.text || '').trim().length > 0)
    } catch { /* ignore */ }
  }
  if (restoredDraft) {
    lastSavedAt.value = (hw.value?.myDraft?.savedAt as string) || null
    elapsed.value = hw.value?.myDraft?.elapsedSec || 0
    draftState.value = 'saved'
    ElMessage.success('已恢复上次未提交的草稿')
  } else if (redoMode.value) {
    Object.entries(myAnswers.value).forEach(([no, text]) => { init[Number(no)] = text })
  }
  answers.value = init
  dirty = false
}

/* ---------------- 自动保存 ---------------- */
function scheduleSave() {
  dirty = true
  draftState.value = 'saving'
  if (saveTimer) window.clearTimeout(saveTimer)
  saveTimer = window.setTimeout(() => { void doSaveDraft() }, 2500)
}

async function doSaveDraft(silent = true) {
  if (!hw.value || submitted.value) return
  if (!dirty) return
  try {
    const payload = Object.entries(answers.value).map(([no, text]) => ({ no: Number(no), text }))
    const r = await saveHomeworkDraft(id.value, payload, elapsed.value)
    dirty = false
    draftState.value = 'saved'
    lastSavedAt.value = r.savedAt
    if (!silent) ElMessage.success('草稿已保存')
  } catch {
    draftState.value = 'error'
    if (!silent) ElMessage.error('草稿保存失败，请检查网络')
  }
}

watch(answers, () => {
  if (submitted.value || loading.value) return
  scheduleSave()
}, { deep: true })

/* ---------------- 提交 ---------------- */
async function doSubmit() {
  if (!hw.value) return
  const empty = emptyList.value.length
  const low = lowWordList.value.length
  const tips: string[] = []
  if (empty) tips.push(`${empty} 题还没有作答`)
  if (low) tips.push(`${low} 题字数偏少（不足 40 字）`)
  const msg = tips.length
    ? `${tips.join('，')}。提交后老师复核前仍可重做，确定现在提交？`
    : '所有题目都已完成作答，提交后将由 AI 立即初评，确定提交？'
  await ElMessageBox.confirm(msg, '提交作业', {
    type: tips.length ? 'warning' : 'info',
    confirmButtonText: '确认提交'
  })

  saving.value = true
  try {
    result.value = await submitHomework(
      id.value,
      Object.entries(answers.value).map(([no, text]) => ({ no: Number(no), text }))
    )
    dirty = false
    ElMessage.success('已提交，AI 已完成初评')
    redoMode.value = false
    await load()
    await nextTick()
    document.getElementById('result-card')?.scrollIntoView({ behavior: 'smooth', block: 'start' })
  } finally { saving.value = false }
}

async function startRedo() {
  await ElMessageBox.confirm(
    '重新作答会覆盖上一次提交（老师的复核结果将被清除），确定继续？',
    '重新作答', { type: 'warning' }
  )
  redoMode.value = true
  result.value = null
  elapsed.value = 0
  await nextTick()
  initAnswers()
  ElMessage.info('已载入上次答案，修改后可直接重新提交')
}

/* ---------------- 生命周期 ---------------- */
function beforeUnload(e: BeforeUnloadEvent) {
  if (dirty && !submitted.value) {
    e.preventDefault()
    e.returnValue = ''
  }
}

onMounted(async () => {
  await load()
  tick = window.setInterval(() => {
    if (!submitted.value && !document.hidden) elapsed.value += 1
  }, 1000)
  window.addEventListener('beforeunload', beforeUnload)
})

onBeforeUnmount(() => {
  if (tick) window.clearInterval(tick)
  if (saveTimer) window.clearTimeout(saveTimer)
  window.removeEventListener('beforeunload', beforeUnload)
  if (dirty && !submitted.value) void doSaveDraft()
})

const HW_LABEL: Record<string, string> = { CASE: '案例分析', PRACTICE: '实践任务', EXERCISE: '练习题' }
</script>

<template>
  <div v-loading="loading" class="do">
    <!-- 顶部 -->
    <div class="topbar">
      <button class="btn-ghost" @click="router.push('/learn/center?tab=HOMEWORK')">
        <el-icon><ArrowLeft /></el-icon> 返回作业列表
      </button>
      <div class="tb-right">
        <span v-if="!submitted" class="tb-clock">
          <el-icon><Timer /></el-icon> 本次作答 {{ fmtClock(elapsed) }}
        </span>
        <span v-if="!submitted" class="tb-save" :class="draftState">
          <el-icon v-if="draftState === 'saving'" class="is-loading"><Loading /></el-icon>
          <el-icon v-else-if="draftState === 'saved'"><CircleCheck /></el-icon>
          <el-icon v-else-if="draftState === 'error'"><WarningFilled /></el-icon>
          <el-icon v-else><EditPen /></el-icon>
          <template v-if="draftState === 'saving'">保存中…</template>
          <template v-else-if="draftState === 'saved'">已自动保存 {{ fmtTime(lastSavedAt) }}</template>
          <template v-else-if="draftState === 'error'">保存失败</template>
          <template v-else>开始作答后自动保存</template>
        </span>
      </div>
    </div>

    <div v-if="hw" class="cols">
      <!-- 左：导航与统计 -->
      <aside class="side-left">
        <section class="card nav-card">
          <div class="nc-head">作答进度</div>
          <div class="nc-ring">
            <el-progress type="circle" :percentage="submitted ? 100 : percent" :width="104" :stroke-width="8">
              <template #default>
                <div class="ring-in">
                  <b>{{ submitted ? total : answeredCount }}</b>
                  <span>/ {{ total }} 题</span>
                </div>
              </template>
            </el-progress>
          </div>

          <div class="q-nav">
            <button v-for="(q, i) in hw.questions" :key="q.no" class="q-dot"
                    :class="{
                      done: submitted ? true : (answers[q.no] || '').trim().length > 0,
                      on: activeNo === q.no
                    }"
                    @click="gotoQ(q.no)">
              {{ i + 1 }}
            </button>
          </div>

          <div class="nc-stats">
            <div class="ns"><span class="ns-l">已答</span><span class="ns-v">{{ submitted ? total : answeredCount }} / {{ total }}</span></div>
            <div class="ns"><span class="ns-l">总字数</span><span class="ns-v">{{ submitted ? (historyDetail?.wordCount ?? '—') : wordCount }}</span></div>
            <div class="ns"><span class="ns-l">建议每题</span><span class="ns-v">≥ 80 字</span></div>
          </div>
        </section>

        <section class="card tip-card">
          <div class="nc-head">答题技巧</div>
          <ul class="tips">
            <li>先写结论，再给依据，最后写做法</li>
            <li>用数字、案例支撑，比形容词更有说服力</li>
            <li>草稿会自动保存，随时可以退出</li>
          </ul>
        </section>
      </aside>

      <!-- 中：题目 -->
      <section class="main">
        <section class="card q-head-card">
          <div class="qh-top">
            <h2 class="qh-title">{{ hw.title }}</h2>
            <el-tag size="small" effect="light"
                    :type="hw.hwType === 'CASE' ? 'warning' : hw.hwType === 'PRACTICE' ? 'success' : 'primary'">
              {{ HW_LABEL[hw.hwType] || hw.hwType }}
            </el-tag>
          </div>
          <div class="qh-meta">
            <span v-if="hw.sessionTitle">{{ hw.sessionTitle }}</span>
            <span v-if="hw.deadline">· 截止 {{ (hw.deadline || '').replace('T', ' ').slice(0, 16) }}</span>
            <span>· 共 {{ total }} 题</span>
          </div>
          <p v-if="hw.description" class="qh-desc">{{ hw.description }}</p>
          <div v-if="redoMode" class="redo-tip">
            <el-icon><RefreshRight /></el-icon> 正在重新作答，提交后覆盖上一次结果
          </div>
        </section>

        <section v-for="(q, i) in hw.questions" :id="`q-${q.no}`" :key="q.no" class="card q-card"
                 :class="{ active: activeNo === q.no }">
          <div class="q-t">
            <span class="q-no">{{ i + 1 }}</span>
            <span class="q-type">{{ q.type }}</span>
            <span class="q-full">{{ q.fullScore }} 分</span>
            <span v-if="!submitted" class="q-word" :class="{ low: wordOf(q.no) > 0 && wordOf(q.no) < 40 }">
              {{ wordOf(q.no) }} 字
            </span>
          </div>
          <div class="q-stem">{{ q.stem }}</div>

          <!-- 作答 -->
          <template v-if="!submitted">
            <el-input v-model="answers[q.no]" type="textarea" :rows="6" maxlength="3000" show-word-limit
                      :placeholder="`请作答第 ${i + 1} 题：写清「问题—依据—做法」，越具体得分越高`"
                      @focus="activeNo = q.no" />
            <el-collapse class="frame">
              <el-collapse-item name="f">
                <template #title>
                  <span class="frame-t"><el-icon><Guide /></el-icon> 不知道怎么写？看答题框架</span>
                </template>
                <ol class="frame-list">
                  <li v-for="(f, fi) in frameOf(q.type)" :key="fi">{{ f }}</li>
                </ol>
              </el-collapse-item>
            </el-collapse>
          </template>

          <!-- 已提交：答案 + 反馈 -->
          <template v-else>
            <div class="ans-box">{{ myAnswers[q.no] || '（未作答）' }}</div>
            <div v-if="historyItems[i]" class="q-fb">
              <div class="fb-row">
                <span class="fb-score">{{ historyItems[i].score }}<i>/{{ historyItems[i].fullScore }}</i></span>
                <span class="fb-cmt">{{ historyItems[i].comment }}</span>
              </div>
              <div v-if="historyItems[i].hitPoints?.length" class="fb-points hit">
                <b>命中要点</b>
                <el-tag v-for="p in historyItems[i].hitPoints" :key="p" size="small" type="success" effect="plain">{{ p }}</el-tag>
              </div>
              <div v-if="historyItems[i].missPoints?.length" class="fb-points miss">
                <b>可补充</b>
                <el-tag v-for="p in historyItems[i].missPoints" :key="p" size="small" type="warning" effect="plain">{{ p }}</el-tag>
              </div>
              <div v-if="historyItems[i].advice" class="fb-advice">💡 {{ historyItems[i].advice }}</div>
            </div>
          </template>
        </section>
      </section>

      <!-- 右：提交 / 结果 -->
      <aside class="side-right">
        <!-- 未提交 -->
        <section v-if="!submitted" class="card submit-card">
          <div class="sc-title">提交前检查</div>
          <div class="checks">
            <div class="ck" :class="emptyList.length ? 'fail' : 'pass'">
              <el-icon><component :is="emptyList.length ? 'CircleClose' : 'CircleCheck'" /></el-icon>
              <span v-if="emptyList.length">还有 {{ emptyList.length }} 题未作答</span>
              <span v-else>全部题目已作答</span>
            </div>
            <div class="ck" :class="lowWordList.length ? 'warn' : 'pass'">
              <el-icon><component :is="lowWordList.length ? 'Warning' : 'CircleCheck'" /></el-icon>
              <span v-if="lowWordList.length">{{ lowWordList.length }} 题字数偏少</span>
              <span v-else>每题字数充足</span>
            </div>
            <div class="ck pass">
              <el-icon><CircleCheck /></el-icon>
              <span>草稿自动保存，可随时退出</span>
            </div>
            <div class="ck" :class="draftState === 'error' ? 'fail' : 'pass'">
              <el-icon><component :is="draftState === 'error' ? 'CircleClose' : 'CircleCheck'" /></el-icon>
              <span>{{ draftState === 'error' ? '草稿保存异常' : '作答内容已落盘' }}</span>
            </div>
          </div>

          <div class="sum">
            <div><span>字数</span><b>{{ wordCount }}</b></div>
            <div><span>用时</span><b>{{ fmtClock(elapsed) }}</b></div>
          </div>

          <button class="btn-primary full" :disabled="saving" @click="doSubmit">
            <el-icon v-if="saving" class="is-loading"><Loading /></el-icon>
            {{ saving ? '提交中…' : '提交作业' }}
          </button>
          <button class="btn-ghost full" @click="router.push('/learn/center?tab=HOMEWORK')">稍后再做</button>
        </section>

        <!-- 已提交：结果 -->
        <section v-if="submitted" id="result-card" class="card result-card">
          <div class="rc-head">
            <span>批改结果</span>
            <el-tag v-if="engine" size="small" :type="engine === 'llm' ? 'success' : 'info'" effect="plain">
              <el-icon style="vertical-align: -2px"><component :is="engine === 'llm' ? 'MagicStick' : 'Cpu'" /></el-icon>
              {{ engine === 'llm' ? '大模型批改' : '规则引擎批改' }}
            </el-tag>
          </div>

          <div class="score-wrap">
            <div class="score-ring" :class="{
              hi: (score ?? 0) >= 85, mid: (score ?? 0) >= 60 && (score ?? 0) < 85, low: (score ?? 0) < 60
            }">
              <span class="sr-num">{{ score ?? '—' }}</span>
              <span class="sr-unit">分</span>
            </div>
            <div class="score-meta">
              <div class="sm-level">{{ historyDetail?.levelLabel || result?.levelLabel || '待评估' }}</div>
              <div v-if="hw.mySubmit?.finalScore != null" class="sm-tag good">老师已复核</div>
              <div v-else class="sm-tag">等待老师复核</div>
            </div>
          </div>

          <div v-if="hw.mySubmit?.finalComment" class="teacher-cmt">
            <div class="tc-h"><el-icon><ChatDotRound /></el-icon> 老师评语</div>
            <p>{{ hw.mySubmit.finalComment }}</p>
          </div>

          <div class="ai-summary">
            <div class="as-h">AI 总评</div>
            <p class="as-c">{{ historyDetail?.comment || result?.comment }}</p>
            <div v-if="(historyDetail?.strengths as string[])?.length" class="as-li">
              <b>亮点</b>
              <span v-for="x in (historyDetail?.strengths as string[])" :key="x">{{ x }}</span>
            </div>
            <div v-if="(historyDetail?.weaknesses as string[])?.length" class="as-li weak">
              <b>待提升</b>
              <span v-for="x in (historyDetail?.weaknesses as string[])" :key="x">{{ x }}</span>
            </div>
            <div v-if="(historyDetail?.nextSteps as string[])?.length" class="as-steps">
              <div class="as-h2">下一步</div>
              <ol>
                <li v-for="x in (historyDetail?.nextSteps as string[])" :key="x">{{ x }}</li>
              </ol>
            </div>
          </div>

          <div class="timeline">
            <div class="tl-item done">
              <i></i><span>提交作业</span><b>{{ (hw.mySubmit?.submitTime || '').replace('T', ' ').slice(5, 16) }}</b>
            </div>
            <div class="tl-item done">
              <i></i><span>AI 初评</span><b>{{ engine === 'llm' ? '大模型' : '规则引擎' }} · {{ score }} 分</b>
            </div>
            <div class="tl-item" :class="{ done: hw.mySubmit?.finalScore != null }">
              <i></i><span>老师复核</span>
              <b>{{ hw.mySubmit?.finalScore != null ? `最终 ${hw.mySubmit.finalScore} 分` : '等待中' }}</b>
            </div>
          </div>

          <div class="rc-ops">
            <button v-if="canRedo" class="btn-ghost full" @click="startRedo">
              <el-icon><RefreshRight /></el-icon> 重新作答
            </button>
            <button class="btn-primary full" @click="router.push('/learn/grades')">查看我的成绩</button>
          </div>
        </section>
      </aside>
    </div>
  </div>
</template>

<style scoped>
.do { display: flex; flex-direction: column; gap: 12px; }
.topbar { display: flex; align-items: center; justify-content: space-between; gap: 12px; }
.tb-right { display: flex; align-items: center; gap: 12px; }
.tb-clock {
  display: inline-flex; align-items: center; gap: 6px; font-size: 12.5px; color: var(--c-primary);
  background: #eef2ff; border: 1px solid #e0e7ff; border-radius: 99px; padding: 5px 12px;
  font-variant-numeric: tabular-nums;
}
.tb-save { display: inline-flex; align-items: center; gap: 6px; font-size: 12px; color: #94a3b8; }
.tb-save.saved { color: #059669; }
.tb-save.saving { color: var(--c-primary); }
.tb-save.error { color: #dc2626; }

.cols { display: grid; grid-template-columns: 236px 1fr 306px; gap: 12px; align-items: start; }
.card { background: #fff; border: 1px solid var(--c-border); border-radius: 12px; padding: 14px; }

/* 左 */
.side-left { display: flex; flex-direction: column; gap: 12px; position: sticky; top: 12px; }
.nc-head { font-size: 12.5px; font-weight: 700; color: var(--c-text-sub); margin-bottom: 10px; }
.nc-ring { display: grid; place-items: center; padding: 2px 0 6px; }
.ring-in { display: flex; flex-direction: column; align-items: center; line-height: 1.15; }
.ring-in b { font-size: 22px; font-weight: 800; color: var(--c-primary); }
.ring-in span { font-size: 10.5px; color: #94a3b8; }
.q-nav { display: grid; grid-template-columns: repeat(4, 1fr); gap: 6px; margin: 10px 0; }
.q-dot {
  height: 32px; border-radius: 8px; border: 1px solid var(--c-border); background: #fff;
  font-size: 12px; font-weight: 600; color: #94a3b8; cursor: pointer; transition: all 0.15s;
}
.q-dot:hover { border-color: #c7d2fe; color: var(--c-primary); }
.q-dot.done { background: #ecfdf5; border-color: #a7f3d0; color: #059669; }
.q-dot.on { box-shadow: 0 0 0 2px rgba(99, 102, 241, 0.18); border-color: var(--c-primary); color: var(--c-primary); }
.q-dot.done.on { color: #059669; border-color: #059669; }
.nc-stats { display: flex; flex-direction: column; gap: 6px; border-top: 1px dashed #eef1f6; padding-top: 10px; }
.ns { display: flex; align-items: center; justify-content: space-between; font-size: 12px; }
.ns-l { color: #94a3b8; }
.ns-v { font-weight: 650; color: #334155; }
.tips { margin: 0; padding-left: 16px; }
.tips li { font-size: 11.8px; line-height: 1.85; color: #64748b; }

/* 中 */
.main { display: flex; flex-direction: column; gap: 12px; min-width: 0; }
.qh-title { margin: 0; font-size: 17px; font-weight: 750; }
.qh-top { display: flex; align-items: flex-start; justify-content: space-between; gap: 10px; }
.qh-meta { font-size: 12px; color: var(--c-text-sub); margin-top: 6px; display: flex; gap: 4px; flex-wrap: wrap; }
.qh-desc { margin: 8px 0 0; font-size: 12.8px; line-height: 1.75; color: #475569; }
.redo-tip {
  margin-top: 10px; display: flex; align-items: center; gap: 6px; font-size: 12px;
  color: #b45309; background: #fffbeb; border: 1px solid #fde68a; border-radius: 8px; padding: 7px 10px;
}
.q-card { scroll-margin-top: 12px; transition: box-shadow 0.18s, border-color 0.18s; }
.q-card.active { border-color: #c7d2fe; box-shadow: 0 0 0 3px rgba(99, 102, 241, 0.06); }
.q-t { display: flex; align-items: center; gap: 8px; margin-bottom: 9px; }
.q-no {
  width: 22px; height: 22px; border-radius: 7px; background: #eef2ff; color: var(--c-primary);
  font-size: 11.5px; font-weight: 700; display: grid; place-items: center;
}
.q-type { font-size: 12px; font-weight: 650; color: #334155; }
.q-full { font-size: 11px; color: #94a3b8; }
.q-word { margin-left: auto; font-size: 11px; color: #94a3b8; font-variant-numeric: tabular-nums; }
.q-word.low { color: #d97706; }
.q-stem { font-size: 13.5px; line-height: 1.8; color: #1e293b; margin-bottom: 10px; }
.frame { margin-top: 6px; }
.frame :deep(.el-collapse-item__header) { height: 34px; border-bottom: none; font-size: 12px; }
.frame :deep(.el-collapse-item__wrap) { border-bottom: none; }
.frame-t { display: inline-flex; align-items: center; gap: 5px; color: var(--c-primary); font-size: 12px; }
.frame-list { margin: 0; padding-left: 18px; }
.frame-list li { font-size: 12px; line-height: 1.8; color: #64748b; }

/* 已提交 */
.ans-box {
  font-size: 13px; line-height: 1.85; color: #334155; white-space: pre-wrap;
  background: #f8fafc; border-radius: 9px; padding: 11px 12px;
}
.q-fb { margin-top: 10px; border-top: 1px dashed #eef1f6; padding-top: 10px; }
.fb-row { display: flex; align-items: baseline; gap: 10px; }
.fb-score { font-size: 18px; font-weight: 800; color: var(--c-primary); font-variant-numeric: tabular-nums; }
.fb-score i { font-size: 11.5px; font-style: normal; color: #94a3b8; font-weight: 400; }
.fb-cmt { font-size: 12.5px; color: #475569; line-height: 1.7; }
.fb-points { display: flex; align-items: center; gap: 5px; flex-wrap: wrap; margin-top: 6px; }
.fb-points b { font-size: 11.5px; color: #94a3b8; font-weight: 600; }
.fb-points :deep(.el-tag) { height: 19px; font-size: 11px; }
.fb-advice { margin-top: 7px; font-size: 12px; color: #b45309; line-height: 1.7; }

/* 右 */
.side-right { display: flex; flex-direction: column; gap: 12px; position: sticky; top: 12px; }
.sc-title { font-size: 13px; font-weight: 700; margin-bottom: 10px; }
.checks { display: flex; flex-direction: column; gap: 7px; }
.ck { display: flex; align-items: center; gap: 7px; font-size: 12px; color: #64748b; }
.ck .el-icon { font-size: 13px; }
.ck.pass .el-icon { color: #10b981; }
.ck.warn .el-icon { color: #f59e0b; }
.ck.fail .el-icon { color: #ef4444; }
.ck.fail { color: #b91c1c; }
.sum {
  display: grid; grid-template-columns: 1fr 1fr; gap: 8px; margin: 12px 0;
  border-top: 1px dashed #eef1f6; padding-top: 11px;
}
.sum div { display: flex; flex-direction: column; gap: 2px; }
.sum span { font-size: 11px; color: #94a3b8; }
.sum b { font-size: 15px; font-weight: 750; color: #334155; font-variant-numeric: tabular-nums; }
.full { width: 100%; }
.btn-primary.full { margin-bottom: 8px; }

/* 结果卡 */
.rc-head { display: flex; align-items: center; justify-content: space-between; gap: 8px; font-size: 13px; font-weight: 700; }
.score-wrap { display: flex; align-items: center; gap: 14px; padding: 14px 0 10px; }
.score-ring {
  width: 86px; height: 86px; border-radius: 50%; flex: none; display: grid; place-items: center;
  border: 3px solid #e5e7eb; background: #f9fafb;
}
.score-ring.hi { border-color: #a7f3d0; background: #ecfdf5; color: #047857; }
.score-ring.mid { border-color: #fde68a; background: #fffbeb; color: #b45309; }
.score-ring.low { border-color: #fecaca; background: #fef2f2; color: #b91c1c; }
.sr-num { font-size: 27px; font-weight: 800; line-height: 1; }
.sr-unit { font-size: 10.5px; opacity: 0.7; }
.score-meta { display: flex; flex-direction: column; gap: 6px; }
.sm-level { font-size: 15px; font-weight: 750; }
.sm-tag {
  font-size: 11px; color: #94a3b8; background: #f1f5f9; border-radius: 5px; padding: 2px 8px;
  display: inline-block; width: fit-content;
}
.sm-tag.good { color: #047857; background: #ecfdf5; }
.teacher-cmt { background: #eff6ff; border: 1px solid #dbeafe; border-radius: 9px; padding: 10px 12px; margin-bottom: 10px; }
.tc-h { display: flex; align-items: center; gap: 5px; font-size: 12px; font-weight: 700; color: var(--c-primary-dark); }
.teacher-cmt p { margin: 6px 0 0; font-size: 12.3px; line-height: 1.8; color: #1e3a8a; white-space: pre-wrap; }
.ai-summary { border-top: 1px dashed #eef1f6; padding-top: 10px; }
.as-h { font-size: 12px; font-weight: 700; color: var(--c-text-sub); }
.as-c { margin: 6px 0 0; font-size: 12.2px; line-height: 1.75; color: #475569; white-space: pre-wrap; }
.as-li { display: flex; flex-wrap: wrap; gap: 5px; align-items: baseline; margin-top: 7px; }
.as-li b { font-size: 11px; color: #059669; }
.as-li span { font-size: 11px; background: #ecfdf5; color: #047857; border-radius: 5px; padding: 2px 7px; line-height: 1.6; }
.as-li.weak b { color: #d97706; }
.as-li.weak span { background: #fffbeb; color: #b45309; }
.as-steps { margin-top: 10px; }
.as-h2 { font-size: 11.5px; font-weight: 700; color: var(--c-text-sub); }
.as-steps ol { margin: 5px 0 0; padding-left: 16px; }
.as-steps li { font-size: 11.8px; line-height: 1.75; color: #64748b; }
.timeline { margin: 12px 0; border-top: 1px dashed #eef1f6; padding-top: 10px; display: flex; flex-direction: column; gap: 8px; }
.tl-item { display: flex; align-items: center; gap: 8px; font-size: 11.5px; color: #94a3b8; }
.tl-item i { width: 7px; height: 7px; border-radius: 50%; background: #e2e8f0; flex: none; }
.tl-item.done i { background: #10b981; }
.tl-item.done { color: #475569; }
.tl-item b { margin-left: auto; font-weight: 600; color: inherit; }
.rc-ops { display: flex; flex-direction: column; gap: 8px; }
</style>
