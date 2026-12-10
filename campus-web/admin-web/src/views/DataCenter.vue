<script setup lang="ts">
import { computed, onMounted, ref } from 'vue'
import { useUserStore } from '@/stores/user'
import { statsOverview, type StatsOverview } from '@/api/stats'
import { classifyMatrix, type ClassifyMatrix } from '@/api/material'

const user = useUserStore()
const data = ref<StatsOverview | null>(null)
const matrix = ref<ClassifyMatrix | null>(null)
const loading = ref(true)

const DIM_NAMES: Record<string, string> = {
  dao: '道', fa: '法', shu: '术', qi: '器', shi: '势', xin: '心'
}
const LEVEL_NAMES: Record<string, string> = { primary: '初级', middle: '中级', high: '高级' }

const auditFunnel = computed(() => {
  const d = data.value
  if (!d) return []
  return [
    { label: '素材总量', value: d.materialTotal, color: 'var(--c-primary)' },
    { label: '待审核', value: d.materialPending, color: '#f59e0b' },
    { label: '审核中', value: d.materialAuditing, color: '#f97316' },
    { label: '已通过', value: d.materialPassed, color: '#16a34a' },
    { label: '已驳回', value: d.materialRejected, color: '#ef4444' }
  ]
})

const maxTrend = computed(() =>
  Math.max(1, ...(data.value?.studyTrend || []).map((t) => t.cnt))
)

onMounted(async () => {
  try {
    const [s, m] = await Promise.all([statsOverview(), classifyMatrix()])
    data.value = s
    matrix.value = m
  } finally {
    loading.value = false
  }
})
</script>

<template>
  <div v-loading="loading">
    <div class="page-card">
      <div class="page-header">
        <PageBack />
        <div class="ph-main">
          <h3 class="page-title">数据报表</h3>
          <p class="page-desc">素材 · 教材 · 学习 · 积分全链路统计，数据每小时汇总</p>
        </div>
      </div>

      <!-- 核心指标 -->
      <div class="kpi-grid">
        <div class="kpi-card"><div class="num">{{ data?.materialTotal ?? '—' }}</div><div class="label">素材总量</div></div>
        <div class="kpi-card"><div class="num ok">{{ data?.materialPassed ?? '—' }}</div><div class="label">审核通过</div></div>
        <div class="kpi-card"><div class="num">{{ data?.textbookTotal ?? '—' }}</div><div class="label">教材总数</div></div>
        <div class="kpi-card"><div class="num ok">{{ data?.textbookOnline ?? '—' }}</div><div class="label">已上线教材</div></div>
        <div class="kpi-card"><div class="num">{{ data?.videoTotal ?? '—' }}</div><div class="label">课程视频</div></div>
        <div class="kpi-card"><div class="num">{{ data?.learners ?? '—' }}</div><div class="label">学员规模</div></div>
      </div>

      <el-row :gutter="16" class="section">
        <el-col :span="10">
          <div class="panel">
            <h4>素材审核漏斗</h4>
            <table class="tidy">
              <thead><tr><th>状态</th><th align="right">数量</th><th align="right">占比</th></tr></thead>
              <tbody>
                <tr v-for="f in auditFunnel" :key="f.label">
                  <td><span class="dot" :style="{ background: f.color }" />{{ f.label }}</td>
                  <td align="right"><b>{{ f.value }}</b></td>
                  <td align="right">{{ data?.materialTotal ? Math.round(f.value / data.materialTotal * 100) : 0 }}%</td>
                </tr>
              </tbody>
            </table>
          </div>
        </el-col>
        <el-col :span="14">
          <div class="panel">
            <h4>六维分类分布（素材）</h4>
            <table class="tidy">
              <thead><tr><th>维度</th><th align="right">初级</th><th align="right">中级</th><th align="right">高级</th><th align="right">合计</th><th align="right">占比</th></tr></thead>
              <tbody>
                <tr v-for="d in matrix?.dimensions || []" :key="d.code">
                  <td><b>{{ DIM_NAMES[d.code] }}</b><span class="code">{{ d.code }}</span></td>
                  <td v-for="l in d.levels" :key="l.code" align="right">{{ l.count }}</td>
                  <td align="right"><b>{{ d.total }}</b></td>
                  <td align="right">{{ d.percent }}%</td>
                </tr>
              </tbody>
            </table>
          </div>
        </el-col>
      </el-row>

      <el-row :gutter="16" class="section">
        <el-col :span="14">
          <div class="panel">
            <h4>近 14 天学习人次趋势</h4>
            <div class="trend">
              <div v-for="t in data?.studyTrend || []" :key="t.d" class="trend-col">
                <div class="trend-bar" :style="{ height: Math.max(4, t.cnt / maxTrend * 90) + 'px' }" />
                <div class="trend-num">{{ t.cnt }}</div>
                <div class="trend-date">{{ t.d.slice(5) }}</div>
              </div>
              <el-empty v-if="!data?.studyTrend?.length" description="暂无数据" :image-size="60" />
            </div>
          </div>
        </el-col>
        <el-col :span="10">
          <div class="panel">
            <h4>积分月榜 TOP5</h4>
            <table class="tidy">
              <thead><tr><th>排名</th><th>姓名</th><th align="right">积分</th></tr></thead>
              <tbody>
                <tr v-for="p in data?.pointsTop5 || []" :key="p.userId">
                  <td><el-tag :type="p.rank <= 3 ? 'warning' : 'info'" size="small" effect="plain">{{ p.rank }}</el-tag></td>
                  <td>{{ p.realName }}</td>
                  <td align="right"><b>{{ p.points }}</b></td>
                </tr>
                <tr v-if="!data?.pointsTop5?.length"><td colspan="3" class="muted" align="center">暂无数据</td></tr>
              </tbody>
            </table>
          </div>
        </el-col>
      </el-row>
    </div>
  </div>
</template>

<style scoped>
.kpi-grid { display: grid; grid-template-columns: repeat(6, 1fr); gap: 12px; margin-bottom: 18px; }
.kpi-card { background: #f8fafc; border: 1px solid var(--c-border); border-radius: 8px; padding: 14px; text-align: center; }
.kpi-card .num { font-size: 24px; font-weight: 700; }
.kpi-card .num.ok { color: #16a34a; }
.kpi-card .label { font-size: 12px; color: var(--c-text-sub); margin-top: 2px; }
.section { margin-bottom: 16px; }
.panel { background: #fff; border: 1px solid var(--c-border); border-radius: 8px; padding: 14px; }
.panel h4 { margin: 0 0 10px; font-size: 14px; }
.tidy { width: 100%; border-collapse: collapse; font-size: 13px; }
.tidy th { text-align: left; font-weight: 500; color: var(--c-text-sub); padding: 6px 8px; border-bottom: 1px solid var(--c-border); }
.tidy td { padding: 7px 8px; border-bottom: 1px solid #f1f5f9; }
.dot { display: inline-block; width: 8px; height: 8px; border-radius: 50%; margin-right: 6px; }
.code { font-size: 11px; color: #94a3b8; margin-left: 4px; }
.muted { color: #94a3b8; }
.trend { display: flex; align-items: flex-end; gap: 6px; height: 130px; padding-top: 6px; }
.trend-col { flex: 1; display: flex; flex-direction: column; align-items: center; gap: 2px; }
.trend-bar { width: 100%; max-width: 28px; background: linear-gradient(180deg, var(--c-primary), #a5b4fc); border-radius: 4px 4px 0 0; }
.trend-num { font-size: 11px; color: var(--c-text); }
.trend-date { font-size: 10px; color: #94a3b8; }
</style>
