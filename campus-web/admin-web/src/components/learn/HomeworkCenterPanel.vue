<script setup lang="ts">
import { computed, onMounted, ref } from 'vue'
import { useRouter } from 'vue-router'
import { ElMessage } from 'element-plus'
import { homeworkCenter, type HwCenter, type HwCenterRow } from '@/api/learnCenter'

const props = withDefaults(defineProps<{ initialTab?: 'TODO' | 'SUBMITTED' | 'GRADED' | 'ALL' }>(), {
  initialTab: 'TODO'
})
const emit = defineEmits<{ (e: 'count', list: { todo: number; pending: number; graded: number }): void }>()

const router = useRouter()

const loading = ref(true)
const data = ref<HwCenter | null>(null)
const keyword = ref('')

/** tab：TODO 待完成 / SUBMITTED 已提交 / GRADED 已批改 / ALL 全部（组件内本地状态） */
const tab = ref<'TODO' | 'SUBMITTED' | 'GRADED' | 'ALL'>(props.initialTab)

const kpi = computed(() => data.value?.kpi)
const all = computed<HwCenterRow[]>(() => data.value?.list || [])

const shown = computed(() => {
  let arr = all.value
  if (tab.value === 'TODO') arr = arr.filter((h) => h.myStatus === 'TODO')
  else if (tab.value === 'SUBMITTED') arr = arr.filter((h) => h.myStatus === 'SUBMITTED')
  else if (tab.value === 'GRADED') arr = arr.filter((h) => h.myStatus === 'GRADED')
  if (keyword.value.trim()) {
    const kw = keyword.value.trim().toLowerCase()
    arr = arr.filter((h) =>
      [h.title, h.textbookTitle, h.chapterTitle, h.sessionTitle]
        .some((v) => v && String(v).toLowerCase().includes(kw))
    )
  }
  return arr
})

const TABS = [
  { key: 'TODO', label: '待完成', icon: 'Flag', color: '#4f46e5', bg: '#eef2ff', cnt: () => kpi.value?.todo ?? 0 },
  { key: 'SUBMITTED', label: '待批改', icon: 'Clock', color: '#ea580c', bg: '#fff7ed', cnt: () => kpi.value?.pending ?? 0 },
  { key: 'GRADED', label: '已批改', icon: 'CircleCheck', color: '#059669', bg: '#ecfdf5', cnt: () => kpi.value?.graded ?? 0 },
  { key: 'ALL', label: '全部作业', icon: 'Files', color: '#0ea5e9', bg: '#f0f9ff', cnt: () => kpi.value?.total ?? 0 }
]

const fmt = (t?: string | null) => (t ? t.replace('T', ' ').slice(0, 16) : '—')

const TYPE_MAP: Record<string, { short: string; full: string; cls: string }> = {
  CASE: { short: '案例', full: '案例分析', cls: 'case' },
  PRACTICE: { short: '实践', full: '实践任务', cls: 'practice' },
  EXERCISE: { short: '练习', full: '课后练习', cls: '' }
}
function typeLabel(t: string) {
  return (TYPE_MAP[t] || TYPE_MAP.EXERCISE).short
}
function typeCls(t: string) {
  return (TYPE_MAP[t] || TYPE_MAP.EXERCISE).cls
}
function typeFull(t: string) {
  return (TYPE_MAP[t] || TYPE_MAP.EXERCISE).full
}

/** 剩余时间文案 + 紧急度 */
function leftInfo(h: HwCenterRow) {
  if (h.myStatus !== 'TODO') return { text: '', tone: '' }
  if (!h.deadline) return { text: '不限时', tone: '' }
  const hrs = h.leftHours ?? 0
  if (hrs < 0) return { text: '已截止', tone: 'danger' }
  if (hrs < 24) return { text: `剩 ${Math.max(1, Math.round(hrs))} 小时`, tone: 'danger' }
  if (hrs < 72) return { text: `剩 ${Math.round(hrs / 24)} 天`, tone: 'warn' }
  return { text: `剩 ${Math.round(hrs / 24)} 天`, tone: '' }
}

function switchTab(k: string) {
  tab.value = k as typeof tab.value
}

function open(h: HwCenterRow) {
  router.push(`/learn/homeworks/${h.id}`)
}

/** 成绩环：已批改平均分 */
const ring = computed(() => {
  const avg = kpi.value?.avgScore ?? 0
  const pct = Math.max(0, Math.min(100, avg)) * 3.6
  return { avg, dash: `${pct.toFixed(1)} 360` }
})

async function load() {
  loading.value = true
  try {
    data.value = await homeworkCenter()
    emit('count', {
      todo: data.value.kpi.todo,
      pending: data.value.kpi.pending,
      graded: data.value.kpi.graded
    })
  } catch (e: any) {
    ElMessage.error(e?.message || '作业中心加载失败')
  } finally {
    loading.value = false
  }
}
defineExpose({ reload: load })
onMounted(load)
</script>

<template>
  <div v-loading="loading" class="hwc">
    <!-- ---------- 顶部 KPI ---------- -->
    <section class="kpis">
      <div class="kpi main">
        <div class="ring-wrap">
          <svg viewBox="0 0 140 140" class="ring">
            <circle cx="70" cy="70" r="57" class="ring-bg" />
            <circle cx="70" cy="70" r="57" class="ring-fg" :stroke-dasharray="ring.dash" />
          </svg>
          <div class="ring-txt">
            <b>{{ ring.avg }}</b>
            <span>平均分</span>
          </div>
        </div>
        <div class="kpi-main-txt">
          <div class="km-t">作业掌握度</div>
          <div class="km-d">
            完成 <b>{{ kpi?.total ? Math.round(((kpi.total - kpi.todo) * 100) / kpi.total) : 0 }}%</b>
            · 按时提交 <b>{{ kpi?.onTimeRate ?? 0 }}%</b>
          </div>
          <div class="km-badges">
            <span class="bd good">最高 {{ kpi?.bestScore ?? 0 }} 分</span>
            <span v-if="kpi?.expiredTodo" class="bd bad">逾期 {{ kpi.expiredTodo }} 份</span>
            <span v-else class="bd ok">暂无逾期</span>
          </div>
        </div>
      </div>

      <div class="kpi stat" @click="switchTab('TODO')">
        <div class="st-ico" style="color:#4f46e5;background:#eef2ff"><el-icon><Flag /></el-icon></div>
        <div class="st-n">{{ kpi?.todo ?? 0 }}</div>
        <div class="st-l">待完成作业</div>
      </div>
      <div class="kpi stat" @click="switchTab('SUBMITTED')">
        <div class="st-ico" style="color:#ea580c;background:#fff7ed"><el-icon><Clock /></el-icon></div>
        <div class="st-n">{{ kpi?.pending ?? 0 }}</div>
        <div class="st-l">待老师批改</div>
      </div>
      <div class="kpi stat" @click="switchTab('GRADED')">
        <div class="st-ico" style="color:#059669;background:#ecfdf5"><el-icon><CircleCheck /></el-icon></div>
        <div class="st-n">{{ kpi?.graded ?? 0 }}</div>
        <div class="st-l">已批改</div>
      </div>
    </section>

    <div class="grid">
      <!-- ---------- 左：作业列表 ---------- -->
      <section class="panel list-panel">
        <div class="panel-head">
          <div class="ph-tabs">
            <button v-for="t in TABS" :key="t.key" class="ph-tab" :class="{ on: tab === t.key }" @click="switchTab(t.key)">
              {{ t.label }}<i>{{ t.cnt() }}</i>
            </button>
          </div>
          <el-input v-model="keyword" size="small" placeholder="搜索作业 / 教材 / 章节" clearable class="panel-search">
            <template #prefix><el-icon><Search /></el-icon></template>
          </el-input>
        </div>

        <div class="rows">
          <div v-for="h in shown" :key="h.id" class="row" @click="open(h)">
            <div class="row-type" :class="typeCls(h.hwType)">{{ typeLabel(h.hwType) }}</div>
            <div class="row-main">
              <div class="row-title">
                {{ h.title }}
                <el-tag v-if="h.expired && h.myStatus === 'TODO'" size="small" type="danger" effect="light">已截止</el-tag>
                <el-tag v-if="h.myStatus === 'GRADED' && h.engine === 'teacher'" size="small" effect="plain">老师复核</el-tag>
              </div>
              <div class="row-sub">
                <span>{{ h.textbookTitle || h.sessionTitle || h.chapterTitle || '课后作业' }}</span>
                <span v-if="h.chapterTitle && h.textbookTitle"> · {{ h.chapterTitle }}</span>
              </div>
              <div v-if="h.myComment" class="row-cmt">
                <el-icon><ChatLineSquare /></el-icon>{{ h.myComment }}
              </div>
            </div>
            <div class="row-right">
              <template v-if="h.myStatus === 'TODO'">
                <div class="due" :class="leftInfo(h).tone">{{ leftInfo(h).text }}</div>
                <div class="due-date">{{ h.deadline ? fmt(h.deadline).slice(0, 10) + ' 截止' : '不限时' }}</div>
                <el-button type="primary" size="small" round>去作答</el-button>
              </template>
              <template v-else-if="h.myStatus === 'SUBMITTED'">
                <div class="state-wait"><el-icon><Loading /></el-icon>已提交</div>
                <div class="due-date">{{ fmt(h.submitTime) }}</div>
                <el-button size="small" round>查看提交</el-button>
              </template>
              <template v-else>
                <div class="score" :class="{ good: (h.myScore || 0) >= 80, mid: (h.myScore || 0) >= 60 }">
                  {{ h.myScore ?? '—' }}<span>分</span>
                </div>
                <div class="due-date">{{ h.engine === 'teacher' ? '老师已复核' : 'AI 已评' }}</div>
                <el-button size="small" round>看批改</el-button>
              </template>
            </div>
          </div>
          <el-empty v-if="!shown.length" :description="tab === 'TODO' ? '没有待做作业，轻松一下' : '这里还没有记录'" :image-size="86" />
        </div>
      </section>

      <!-- ---------- 右：侧栏 ---------- -->
      <aside class="side">
        <!-- 7 天到期 -->
        <section class="panel small">
          <div class="p-title"><el-icon><AlarmClock /></el-icon>7 天内到期</div>
          <div v-if="!data?.upcoming.length" class="p-empty">近期没有到期作业</div>
          <div v-for="h in data?.upcoming" :key="h.id" class="up" @click="open(h)">
            <div class="up-t">{{ h.title }}</div>
            <div class="up-d">
              <span :class="leftInfo(h).tone">{{ leftInfo(h).text }}</span>
              <span class="muted">{{ fmt(h.deadline).slice(5, 16) }}</span>
            </div>
          </div>
        </section>

        <!-- 按类型 -->
        <section class="panel small">
          <div class="p-title"><el-icon><Histogram /></el-icon>按类型</div>
          <div v-for="t in data?.byType" :key="t.type" class="type-row">
            <div class="tr-head">
              <span class="tr-l">{{ t.label || typeFull(t.type) }}</span>
              <span class="tr-n">{{ t.done }}/{{ t.total }}</span>
            </div>
            <div class="tr-bar"><i :style="{ width: t.progress + '%' }" /></div>
            <div class="tr-avg">均分 {{ t.avgScore || '—' }}</div>
          </div>
          <div v-if="!data?.byType.length" class="p-empty">暂无作业</div>
        </section>

        <!-- 按教材 -->
        <section class="panel small">
          <div class="p-title"><el-icon><Reading /></el-icon>按教材</div>
          <div v-for="b in data?.byBook" :key="b.bookTitle" class="book-row">
            <div class="bk-t">{{ b.bookTitle }}</div>
            <div class="bk-m"><span>{{ b.done }}/{{ b.total }} 完成</span><span class="muted">均分 {{ b.avgScore || '—' }}</span></div>
          </div>
          <div v-if="!data?.byBook.length" class="p-empty">暂无关联教材的作业</div>
        </section>

        <!-- 成绩走势 -->
        <section class="panel small">
          <div class="p-title"><el-icon><TrendCharts /></el-icon>成绩走势</div>
          <div v-if="data?.trend.length" class="spark">
            <div v-for="(p, i) in data.trend" :key="i" class="bar-wrap" :title="`${p.title} · ${p.score} 分`">
              <div class="bar" :class="{ good: p.score >= 80, mid: p.score >= 60 }"
                   :style="{ height: Math.max(8, p.score) + '%' }" />
            </div>
          </div>
          <div v-else class="p-empty">完成作业后可查看走势</div>
          <div v-if="data?.trend.length" class="spark-foot">
            共 {{ data.trend.length }} 次批改，最近一次 {{ data.trend[data.trend.length - 1].score }} 分
          </div>
        </section>
      </aside>
    </div>
  </div>
</template>

<style scoped>
.hwc { display: flex; flex-direction: column; gap: 16px; }

/* KPI */
.kpis { display: grid; grid-template-columns: 1.5fr repeat(3, 1fr); gap: 14px; }
.kpi { background: #fff; border: 1px solid var(--c-border); border-radius: 16px; }
.kpi.main {
  display: flex; align-items: center; gap: 18px; padding: 14px 20px;
  background: linear-gradient(120deg, #f5f3ff, #eff6ff 60%, #ecfeff);
  border-color: #e0e7ff;
}
.ring-wrap { position: relative; width: 96px; height: 96px; flex: none; }
.ring { width: 96px; height: 96px; transform: rotate(-90deg); }
.ring-bg { fill: none; stroke: #e5e7f5; stroke-width: 10; }
.ring-fg { fill: none; stroke: url(#g) var(--c-primary); stroke: var(--c-primary); stroke-width: 10; stroke-linecap: round; transition: stroke-dasharray .6s; }
.ring-txt { position: absolute; inset: 0; display: flex; flex-direction: column; align-items: center; justify-content: center; }
.ring-txt b { font-size: 24px; font-weight: 800; color: var(--c-primary); line-height: 1; }
.ring-txt span { font-size: 10.5px; color: #94a3b8; margin-top: 3px; }
.kpi-main-txt .km-t { font-size: 14px; font-weight: 700; }
.kpi-main-txt .km-d { font-size: 12px; color: var(--c-text-sub); margin-top: 6px; }
.kpi-main-txt .km-d b { color: var(--c-primary); }
.km-badges { display: flex; gap: 6px; margin-top: 9px; }
.bd { font-size: 11px; padding: 2px 9px; border-radius: 99px; }
.bd.good { color: #059669; background: #ecfdf5; }
.bd.bad { color: #dc2626; background: #fef2f2; }
.bd.ok { color: #64748b; background: #f1f5f9; }

.kpi.stat {
  padding: 14px 16px; cursor: pointer; transition: all .16s;
  display: grid; grid-template-columns: auto 1fr; grid-template-rows: auto auto; gap: 2px 12px; align-items: center;
}
.kpi.stat:hover { border-color: #c7d2fe; transform: translateY(-1px); box-shadow: 0 12px 26px -22px rgba(15, 23, 42, .6); }
.st-ico { width: 38px; height: 38px; border-radius: 11px; display: grid; place-items: center; font-size: 18px; grid-row: span 2; }
.st-n { font-size: 22px; font-weight: 800; line-height: 1.1; }
.st-l { font-size: 11.5px; color: var(--c-text-sub); }

.grid { display: grid; grid-template-columns: minmax(0, 1fr) 306px; gap: 16px; align-items: start; }
.panel { background: #fff; border: 1px solid var(--c-border); border-radius: 16px; }
.panel.small { padding: 14px 16px; margin-bottom: 14px; }
.panel.small:last-child { margin-bottom: 0; }
.p-title { display: flex; align-items: center; gap: 6px; font-size: 13px; font-weight: 700; margin-bottom: 12px; }
.p-title .el-icon { color: var(--c-primary); }
.p-empty { font-size: 12px; color: #b6c0cf; padding: 6px 0 2px; }

/* 列表 */
.list-panel { padding: 12px 16px 8px; min-height: 420px; }
.panel-head { display: flex; align-items: center; justify-content: space-between; gap: 10px; padding-bottom: 10px; border-bottom: 1px solid var(--c-border); }
.ph-tabs { display: flex; gap: 4px; }
.ph-tab {
  border: none; background: transparent; font-size: 13px; color: var(--c-text-sub); cursor: pointer;
  padding: 6px 12px; border-radius: 9px; transition: all .15s; display: inline-flex; align-items: center; gap: 5px;
}
.ph-tab i { font-style: normal; font-size: 11px; background: #f1f5f9; color: #64748b; border-radius: 99px; padding: 0 6px; }
.ph-tab:hover { background: #f6f7fb; color: var(--c-primary); }
.ph-tab.on { background: #eef2ff; color: var(--c-primary); font-weight: 700; }
.ph-tab.on i { background: var(--c-primary); color: #fff; }

.rows { display: flex; flex-direction: column; }
.row {
  display: flex; gap: 14px; align-items: center; padding: 14px 6px; border-bottom: 1px dashed #eef1f7;
  cursor: pointer; transition: background .14s; border-radius: 10px;
}
.row:last-child { border-bottom: none; }
.row:hover { background: #fafbff; }
.row-type {
  width: 42px; height: 42px; flex: none; border-radius: 12px; display: grid; place-items: center;
  font-size: 12px; font-weight: 700; color: #4f46e5; background: #eef2ff;
}
.row-type.case { color: #d97706; background: #fffbeb; }
.row-type.practice { color: #059669; background: #ecfdf5; }
.row-main { flex: 1; min-width: 0; }
.row-title { font-size: 14px; font-weight: 700; display: flex; align-items: center; gap: 7px; }
.row-sub { font-size: 12px; color: var(--c-text-sub); margin-top: 4px; }
.row-cmt {
  font-size: 11.5px; color: #64748b; margin-top: 6px; display: flex; align-items: center; gap: 4px;
  white-space: nowrap; overflow: hidden; text-overflow: ellipsis;
}
.row-cmt .el-icon { color: #a5b4fc; flex: none; }
.row-right { flex: none; width: 100px; text-align: right; display: flex; flex-direction: column; align-items: flex-end; gap: 3px; }
.due { font-size: 12px; font-weight: 700; color: var(--c-text-sub); }
.due.warn { color: var(--c-warn); }
.due.danger { color: var(--c-danger); }
.due-date { font-size: 10.5px; color: #a3aec2; margin-bottom: 4px; }
.state-wait { font-size: 12px; color: #ea580c; display: flex; align-items: center; gap: 3px; font-weight: 600; }
.score { font-size: 22px; font-weight: 800; color: #ef4444; line-height: 1; }
.score span { font-size: 10.5px; font-weight: 500; margin-left: 1px; }
.score.mid { color: #f59e0b; }
.score.good { color: #10b981; }

/* 侧栏 */
.up { padding: 8px 0; border-bottom: 1px dashed #eef1f7; cursor: pointer; }
.up:last-child { border-bottom: none; }
.up:hover .up-t { color: var(--c-primary); }
.up-t { font-size: 12.5px; font-weight: 600; white-space: nowrap; overflow: hidden; text-overflow: ellipsis; }
.up-d { display: flex; justify-content: space-between; font-size: 11px; margin-top: 3px; }
.up-d .warn { color: var(--c-warn); }
.up-d .danger { color: var(--c-danger); }

.type-row { margin-bottom: 12px; }
.tr-head { display: flex; justify-content: space-between; font-size: 12px; }
.tr-l { color: var(--c-text); font-weight: 600; }
.tr-n { color: var(--c-text-sub); }
.tr-bar { height: 6px; border-radius: 99px; background: #f1f5f9; margin: 6px 0 4px; overflow: hidden; }
.tr-bar i { display: block; height: 100%; border-radius: 99px; background: linear-gradient(90deg, var(--c-primary), var(--c-accent)); }
.tr-avg { font-size: 10.5px; color: #94a3b8; }

.book-row { padding: 7px 0; border-bottom: 1px dashed #eef1f7; }
.book-row:last-child { border-bottom: none; }
.bk-t { font-size: 12.5px; font-weight: 600; white-space: nowrap; overflow: hidden; text-overflow: ellipsis; }
.bk-m { display: flex; justify-content: space-between; font-size: 11px; color: var(--c-text-sub); margin-top: 2px; }

.spark { display: flex; align-items: flex-end; gap: 5px; height: 78px; padding: 4px 2px 0; }
.bar-wrap { flex: 1; height: 100%; display: flex; align-items: flex-end; }
.bar { width: 100%; border-radius: 5px 5px 3px 3px; background: #fca5a5; transition: height .5s; }
.bar.mid { background: #fcd34d; }
.bar.good { background: linear-gradient(180deg, #34d399, #10b981); }
.spark-foot { font-size: 11px; color: #94a3b8; margin-top: 8px; }

.panel-search { width: 210px; flex: none; }

@media (max-width: 1180px) {
  .grid { grid-template-columns: 1fr; }
  .kpis { grid-template-columns: 1fr 1fr; }
  .kpi.main { grid-column: span 2; }
}
/* 移动端：单列堆叠，操作区横向排列 */
@media (max-width: 640px) {
  .kpis { grid-template-columns: 1fr; }
  .kpi.main { grid-column: span 1; padding: 12px 14px; gap: 12px; }
  .ring-wrap, .ring { width: 78px; height: 78px; }
  .panel-head { flex-direction: column; align-items: stretch; gap: 8px; }
  .panel-search { width: 100%; }
  .ph-tabs { overflow-x: auto; }
  .ph-tab { white-space: nowrap; flex: none; }
  .row { flex-wrap: wrap; }
  .row-right { width: 100%; flex-direction: row; align-items: center; justify-content: space-between; }
  .row-title { font-size: 13.5px; flex-wrap: wrap; }
  .spark { height: 64px; }
}
</style>
