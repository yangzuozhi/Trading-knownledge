<script setup lang="ts">
import { computed, onMounted, ref, watch } from 'vue'
import { useRouter } from 'vue-router'
import { dataCenter, type DataCenterResp } from '@/api/learnCenter'

const router = useRouter()
const loading = ref(true)
const days = ref(14)
const data = ref<DataCenterResp | null>(null)

async function load() {
  loading.value = true
  try { data.value = await dataCenter(days.value) } finally { loading.value = false }
}
onMounted(load)
watch(days, load)

/** 趋势折线：SVG 手绘，避免引入图表库 */
const CHART_W = 720
const CHART_H = 170
const PAD_X = 34
const PAD_Y = 18

const trend = computed(() => data.value?.trend || [])
const maxMinutes = computed(() => Math.max(30, ...trend.value.map(t => t.minutes)))

const points = computed(() => {
  const n = trend.value.length
  if (!n) return []
  const innerW = CHART_W - PAD_X * 2
  const innerH = CHART_H - PAD_Y * 2
  return trend.value.map((t, i) => ({
    x: PAD_X + (n === 1 ? innerW / 2 : (innerW * i) / (n - 1)),
    y: PAD_Y + innerH - (t.minutes / maxMinutes.value) * innerH,
    ...t
  }))
})

const linePath = computed(() => {
  const p = points.value
  if (!p.length) return ''
  return p.map((pt, i) => `${i === 0 ? 'M' : 'L'}${pt.x.toFixed(1)},${pt.y.toFixed(1)}`).join(' ')
})
const areaPath = computed(() => {
  const p = points.value
  if (!p.length) return ''
  const bottom = CHART_H - PAD_Y
  return `${linePath.value} L${p[p.length - 1].x.toFixed(1)},${bottom} L${p[0].x.toFixed(1)},${bottom} Z`
})

const hoverIdx = ref<number | null>(null)
const hoverPt = computed(() => (hoverIdx.value === null ? null : points.value[hoverIdx.value] || null))

function onMove(e: MouseEvent) {
  const svg = e.currentTarget as SVGSVGElement
  const rect = svg.getBoundingClientRect()
  const x = ((e.clientX - rect.left) / rect.width) * CHART_W
  let best = 0
  let bestD = Infinity
  points.value.forEach((p, i) => {
    const d = Math.abs(p.x - x)
    if (d < bestD) { bestD = d; best = i }
  })
  hoverIdx.value = best
}

/** 六维雷达（SVG polygon） */
const R = 92
const CX = 120
const CY = 108
const radar = computed(() => {
  const abs = data.value?.abilities || []
  return abs.map((a, i) => {
    const angle = (Math.PI * 2 * i) / Math.max(1, abs.length) - Math.PI / 2
    const r = (a.score / 100) * R
    return {
      ...a,
      x: CX + Math.cos(angle) * r,
      y: CY + Math.sin(angle) * r,
      ax: CX + Math.cos(angle) * R,
      ay: CY + Math.sin(angle) * R,
      lx: CX + Math.cos(angle) * (R + 20),
      ly: CY + Math.sin(angle) * (R + 20)
    }
  })
})
const radarPoly = computed(() => radar.value.map(p => `${p.x.toFixed(1)},${p.y.toFixed(1)}`).join(' '))
const axisPoly = computed(() => radar.value.map(p => `${p.ax.toFixed(1)},${p.ay.toFixed(1)}`).join(' '))

/** 打卡日历：按周分组（周一起） */
const calendarWeeks = computed(() => {
  const cal = data.value?.calendar || []
  if (!cal.length) return []
  // 补齐首日到周一
  const first = new Date(cal[0].date.replace(/-/g, '/'))
  const pad = (first.getDay() + 6) % 7
  const cells: ({ date: string; minutes: number; level: number } | null)[] = []
  for (let i = 0; i < pad; i++) cells.push(null)
  cal.forEach(c => cells.push(c))
  while (cells.length % 7 !== 0) cells.push(null)
  const weeks: (typeof cells)[] = []
  for (let i = 0; i < cells.length; i += 7) weeks.push(cells.slice(i, i + 7))
  return weeks
})
const WEEK_LABELS = ['一', '二', '三', '四', '五', '六', '日']
const LEVEL_COLOR = ['#f1f5f9', '#c7d2fe', '#818cf8', '#6366f1', '#4338ca']

const scoreMax = computed(() => Math.max(1, ...(data.value?.scoreDist || []).map(s => s.count)))

const kpi = computed(() => data.value?.kpi)
const fmtMin = (m?: number) => {
  const v = m || 0
  return v < 60 ? `${v}` : (v / 60).toFixed(1)
}
const fmtMinUnit = (m?: number) => ((m || 0) < 60 ? '分钟' : '小时')
</script>

<template>
  <div v-loading="loading" class="dc">
    <!-- KPI 行 -->
    <section class="kpis">
      <div class="kpi">
        <div class="k-ico i1"><el-icon><Clock /></el-icon></div>
        <div class="k-body">
          <div class="k-val">{{ fmtMin(kpi?.totalMinutes) }}<span>{{ fmtMinUnit(kpi?.totalMinutes) }}</span></div>
          <div class="k-lab">累计学习时长</div>
        </div>
      </div>
      <div class="kpi">
        <div class="k-ico i2"><el-icon><Sunny /></el-icon></div>
        <div class="k-body">
          <div class="k-val">{{ kpi?.streak || 0 }}<span>天</span></div>
          <div class="k-lab">连续打卡</div>
        </div>
      </div>
      <div class="kpi">
        <div class="k-ico i3"><el-icon><Reading /></el-icon></div>
        <div class="k-body">
          <div class="k-val">{{ kpi?.chapterDone || 0 }}<span>/ {{ kpi?.chapterAll || 0 }}</span></div>
          <div class="k-lab">完成章节</div>
        </div>
      </div>
      <div class="kpi">
        <div class="k-ico i4"><el-icon><Medal /></el-icon></div>
        <div class="k-body">
          <div class="k-val">{{ data?.avgScore || 0 }}<span>分</span></div>
          <div class="k-lab">作业平均分</div>
        </div>
      </div>
      <div class="kpi">
        <div class="k-ico i5"><el-icon><Trophy /></el-icon></div>
        <div class="k-body">
          <div class="k-val">{{ data?.points || 0 }}<span>积分</span></div>
          <div class="k-lab">{{ data?.rank ? `全营第 ${data.rank} 名` : '暂无排名' }}</div>
        </div>
      </div>
    </section>

    <div class="grid">
      <!-- 学习趋势 -->
      <section class="card span2">
        <h3 class="card-title">
          <el-icon class="t-ico"><TrendCharts /></el-icon> 学习趋势
          <div class="seg">
            <button v-for="d in [7, 14, 30]" :key="d" :class="{ on: days === d }" @click="days = d">
              {{ d }} 天
            </button>
          </div>
        </h3>
        <div class="chart-wrap">
          <svg :viewBox="`0 0 ${CHART_W} ${CHART_H}`" class="chart"
               @mousemove="onMove" @mouseleave="hoverIdx = null">
            <defs>
              <linearGradient id="areaGrad" x1="0" y1="0" x2="0" y2="1">
                <stop offset="0%" stop-color="#6366f1" stop-opacity=".28" />
                <stop offset="100%" stop-color="#6366f1" stop-opacity="0" />
              </linearGradient>
            </defs>
            <!-- 网格线 -->
            <line v-for="i in 4" :key="'g' + i" :x1="PAD_X" :x2="CHART_W - PAD_X"
                  :y1="PAD_Y + ((CHART_H - PAD_Y * 2) * (i - 1)) / 3"
                  :y2="PAD_Y + ((CHART_H - PAD_Y * 2) * (i - 1)) / 3"
                  stroke="#eef1f7" stroke-width="1" />
            <!-- 面积 + 折线 -->
            <path v-if="areaPath" :d="areaPath" fill="url(#areaGrad)" />
            <path v-if="linePath" :d="linePath" fill="none" stroke="#6366f1" stroke-width="2.4"
                  stroke-linejoin="round" stroke-linecap="round" />
            <!-- 数据点 -->
            <circle v-for="(p, i) in points" :key="'p' + i" :cx="p.x" :cy="p.y"
                    :r="hoverIdx === i ? 5 : (p.minutes > 0 ? 3.2 : 2)"
                    :fill="p.minutes > 0 ? '#6366f1' : '#e2e8f0'"
                    stroke="#fff" stroke-width="1.6" />
            <!-- 悬浮提示 -->
            <g v-if="hoverPt">
              <line :x1="hoverPt.x" :x2="hoverPt.x" :y1="PAD_Y" :y2="CHART_H - PAD_Y"
                    stroke="#c7d2fe" stroke-width="1" stroke-dasharray="3 3" />
              <circle :cx="hoverPt.x" :cy="hoverPt.y" r="6" fill="#4f46e5" fill-opacity=".16" />
            </g>
            <!-- x 轴标签 -->
            <text v-for="(p, i) in points" :key="'t' + i" :x="p.x" :y="CHART_H - 3"
                  text-anchor="middle" font-size="9.5" fill="#94a3b8">
              <template v-if="points.length <= 14 || i % 3 === 0">{{ p.label }}</template>
            </text>
          </svg>
          <div v-if="hoverPt" class="tooltip" :style="{ left: (hoverPt.x / CHART_W) * 100 + '%' }">
            <b>{{ hoverPt.date }}</b>
            <span>{{ hoverPt.minutes }} 分钟 · {{ hoverPt.chapters }} 章节</span>
          </div>
        </div>
        <div class="chart-foot">
          <span>区间学习 <b>{{ kpi?.spanMinutes || 0 }}</b> 分钟</span>
          <span>活跃 <b>{{ kpi?.activeDays || 0 }}</b> 天</span>
          <span>日均 <b>{{ Math.round((kpi?.spanMinutes || 0) / (days || 1)) }}</b> 分钟</span>
        </div>
      </section>

      <!-- 六维能力 -->
      <section class="card">
        <h3 class="card-title"><el-icon class="t-ico"><Aim /></el-icon> 六维能力画像</h3>
        <div v-if="radar.length" class="radar-wrap">
          <svg viewBox="0 0 240 216" class="radar">
            <polygon v-for="ring in [0.25, 0.5, 0.75, 1]" :key="ring"
                     :points="radar.map(p => `${CX + (p.ax - CX) * ring},${CY + (p.ay - CY) * ring}`).join(' ')"
                     fill="none" stroke="#eef1f7" stroke-width="1" />
            <line v-for="(p, i) in radar" :key="'ax' + i" :x1="CX" :y1="CY" :x2="p.ax" :y2="p.ay"
                  stroke="#eef1f7" stroke-width="1" />
            <polygon :points="radarPoly" fill="rgba(99,102,241,.22)" stroke="#6366f1" stroke-width="2" />
            <circle v-for="(p, i) in radar" :key="'r' + i" :cx="p.x" :cy="p.y" r="3" fill="#4f46e5" />
            <text v-for="(p, i) in radar" :key="'lb' + i" :x="p.lx" :y="p.ly + 3"
                  text-anchor="middle" font-size="10" fill="#64748b">{{ p.label }}</text>
          </svg>
          <div class="radar-list">
            <div v-for="a in radar" :key="a.attr" class="rl">
              <span class="rl-name">{{ a.label }}</span>
              <div class="rl-bar"><i :style="{ width: a.score + '%' }" /></div>
              <span class="rl-v">{{ a.score }}</span>
            </div>
          </div>
        </div>
        <el-empty v-else description="暂无能力数据" :image-size="60" />
      </section>

      <!-- 作业成绩分布 -->
      <section class="card">
        <h3 class="card-title"><el-icon class="t-ico"><Histogram /></el-icon> 作业成绩分布</h3>
        <div class="bars">
          <div v-for="s in data?.scoreDist || []" :key="s.label" class="bar-col">
            <div class="bar-num">{{ s.count }}</div>
            <div class="bar-track">
              <div class="bar-fill" :style="{ height: Math.max(3, (s.count / scoreMax) * 100) + '%' }" />
            </div>
            <div class="bar-lab">{{ s.label }}</div>
          </div>
        </div>
        <div class="score-sum">
          <div><span>最高</span><b>{{ data?.bestScore || 0 }}</b></div>
          <div><span>平均</span><b>{{ data?.avgScore || 0 }}</b></div>
          <div><span>已批改</span><b>{{ kpi?.hwDone || 0 }}</b></div>
        </div>
      </section>

      <!-- 打卡日历 -->
      <section class="card">
        <h3 class="card-title"><el-icon class="t-ico"><Calendar /></el-icon> 学习打卡日历</h3>
        <div class="cal">
          <div class="cal-week-head">
            <span v-for="w in WEEK_LABELS" :key="w">{{ w }}</span>
          </div>
          <div v-for="(w, wi) in calendarWeeks" :key="'w' + wi" class="cal-week">
            <template v-for="(c, ci) in w" :key="'c' + wi + '-' + ci">
              <el-tooltip v-if="c" :content="`${c.date} · ${c.minutes} 分钟`" placement="top">
                <div class="cal-cell" :style="{ background: LEVEL_COLOR[c.level] }" />
              </el-tooltip>
              <div v-else class="cal-cell blank" />
            </template>
          </div>
        </div>
        <div class="cal-legend">
          <span>少</span>
          <i v-for="(c, i) in LEVEL_COLOR" :key="i" :style="{ background: c }" />
          <span>多</span>
          <em>连续 {{ kpi?.streak || 0 }} 天</em>
        </div>
      </section>

      <!-- 积分流水 -->
      <section class="card span2">
        <h3 class="card-title">
          <el-icon class="t-ico"><Coin /></el-icon> 积分流水
          <span class="more" @click="router.push('/learn/member')">去会员中心 ›</span>
        </h3>
        <div v-if="data?.pointsFlow?.length" class="flow">
          <div v-for="f in data.pointsFlow" :key="f.id" class="fl">
            <div class="fl-ico" :class="{ minus: f.changeVal < 0 }">
              <el-icon><component :is="f.changeVal > 0 ? 'Plus' : 'Minus'" /></el-icon>
            </div>
            <div class="fl-body">
              <div class="fl-t">{{ f.reason }}</div>
              <div class="fl-d">{{ (f.createTime || '').replace('T', ' ').slice(0, 16) }}</div>
            </div>
            <div class="fl-v" :class="{ minus: f.changeVal < 0 }">
              {{ f.changeVal > 0 ? '+' : '' }}{{ f.changeVal }}
            </div>
          </div>
        </div>
        <el-empty v-else description="还没有积分记录，学习章节即可获得" :image-size="60" />
      </section>
    </div>
  </div>
</template>

<style scoped>
.dc { display: flex; flex-direction: column; gap: 16px; }

.kpis { display: grid; grid-template-columns: repeat(5, 1fr); gap: 12px; }
.kpi {
  background: #fff; border: 1px solid var(--c-border); border-radius: 14px; padding: 14px 15px;
  display: flex; align-items: center; gap: 11px;
}
.k-ico { width: 36px; height: 36px; border-radius: 11px; display: grid; place-items: center; flex: none; font-size: 17px; }
.i1 { background: #eef2ff; color: #4f46e5; }
.i2 { background: #fff7ed; color: #ea580c; }
.i3 { background: #ecfeff; color: #0891b2; }
.i4 { background: #ecfdf5; color: #059669; }
.i5 { background: #fffbeb; color: #d97706; }
.k-val { font-size: 21px; font-weight: 700; line-height: 1.15; }
.k-val span { font-size: 11.5px; font-weight: 500; color: #94a3b8; margin-left: 2px; }
.k-lab { font-size: 11.5px; color: var(--c-text-sub); margin-top: 2px; }

.grid { display: grid; grid-template-columns: 1.4fr 1fr; gap: 16px; align-items: start; }
.span2 { grid-column: span 2; }
@media (max-width: 1280px) {
  .grid { grid-template-columns: 1fr; }
  .span2 { grid-column: span 1; }
  .kpis { grid-template-columns: repeat(3, 1fr); }
}

.card-title { display: flex; align-items: center; gap: 8px; }
.t-ico { color: var(--c-primary); }
.more { margin-left: auto; font-size: 12px; font-weight: 400; color: #94a3b8; cursor: pointer; }
.more:hover { color: var(--c-primary); }

.seg { margin-left: auto; display: flex; background: #f4f5fb; border-radius: 9px; padding: 2px; }
.seg button {
  border: 0; background: transparent; font-size: 12px; color: #64748b; padding: 4px 11px;
  border-radius: 7px; cursor: pointer;
}
.seg button.on { background: #fff; color: var(--c-primary); font-weight: 600; box-shadow: 0 1px 4px rgba(15, 23, 42, .08); }

.chart-wrap { position: relative; }
.chart { width: 100%; height: auto; display: block; }
.tooltip {
  position: absolute; top: -2px; transform: translateX(-50%);
  background: #0f172a; color: #fff; border-radius: 8px; padding: 6px 10px; font-size: 11px;
  display: flex; flex-direction: column; gap: 2px; pointer-events: none; white-space: nowrap;
  box-shadow: 0 8px 20px -10px rgba(15, 23, 42, .8);
}
.tooltip span { color: #cbd5e1; }
.chart-foot {
  display: flex; gap: 22px; font-size: 12px; color: #94a3b8; margin-top: 6px; padding-left: 6px;
}
.chart-foot b { color: var(--c-primary); font-size: 13px; }

.radar-wrap { display: flex; flex-direction: column; align-items: center; gap: 6px; }
.radar { width: 240px; height: 216px; }
.radar-list { width: 100%; display: flex; flex-direction: column; gap: 7px; margin-top: 4px; }
.rl { display: flex; align-items: center; gap: 8px; font-size: 11.5px; }
.rl-name { width: 74px; color: #64748b; flex: none; }
.rl-bar { flex: 1; height: 6px; border-radius: 99px; background: #f1f5f9; overflow: hidden; }
.rl-bar i { display: block; height: 100%; border-radius: 99px; background: linear-gradient(90deg, #818cf8, #22d3ee); }
.rl-v { width: 26px; text-align: right; font-weight: 600; color: var(--c-primary); }

.bars { display: flex; gap: 12px; align-items: flex-end; height: 150px; padding: 0 4px; }
.bar-col { flex: 1; display: flex; flex-direction: column; align-items: center; height: 100%; }
.bar-num { font-size: 11.5px; color: #64748b; font-weight: 600; }
.bar-track { flex: 1; width: 100%; display: flex; align-items: flex-end; justify-content: center; }
.bar-fill {
  width: 62%; border-radius: 7px 7px 0 0; transition: height .35s;
  background: linear-gradient(180deg, #818cf8, #4f46e5);
}
.bar-lab { font-size: 10.5px; color: #94a3b8; margin-top: 6px; }
.score-sum {
  display: flex; justify-content: space-around; margin-top: 12px; padding-top: 12px;
  border-top: 1px solid #f1f5f9;
}
.score-sum div { display: flex; flex-direction: column; align-items: center; gap: 2px; }
.score-sum span { font-size: 11px; color: #94a3b8; }
.score-sum b { font-size: 17px; color: var(--c-primary); }

.cal { display: flex; flex-direction: column; gap: 5px; }
.cal-week-head { display: grid; grid-template-columns: repeat(7, 1fr); gap: 5px; margin-bottom: 2px; }
.cal-week-head span { font-size: 10.5px; color: #94a3b8; text-align: center; }
.cal-week { display: grid; grid-template-columns: repeat(7, 1fr); gap: 5px; }
.cal-cell { aspect-ratio: 1; border-radius: 6px; background: #f1f5f9; }
.cal-cell.blank { background: transparent; }
.cal-legend {
  display: flex; align-items: center; gap: 4px; margin-top: 10px; font-size: 10.5px; color: #94a3b8;
}
.cal-legend i { width: 11px; height: 11px; border-radius: 3px; display: block; }
.cal-legend em { font-style: normal; margin-left: auto; color: var(--c-primary); font-weight: 600; }

.flow { display: grid; grid-template-columns: repeat(2, 1fr); gap: 4px 22px; }
.fl { display: flex; align-items: center; gap: 10px; padding: 8px 4px; border-bottom: 1px solid #f6f8fb; }
.fl-ico {
  width: 26px; height: 26px; border-radius: 8px; background: #ecfdf5; color: #059669;
  display: grid; place-items: center; flex: none; font-size: 13px;
}
.fl-ico.minus { background: #fef2f2; color: #ef4444; }
.fl-body { flex: 1; min-width: 0; }
.fl-t { font-size: 12.5px; overflow: hidden; text-overflow: ellipsis; white-space: nowrap; }
.fl-d { font-size: 10.5px; color: #94a3b8; margin-top: 1px; }
.fl-v { font-size: 14px; font-weight: 700; color: #059669; }
.fl-v.minus { color: #ef4444; }
</style>
