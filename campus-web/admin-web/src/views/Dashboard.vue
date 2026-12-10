<script setup lang="ts">
import { computed, onMounted, ref } from 'vue'
import type { EChartsOption } from 'echarts'
import { statsOverview, type StatsOverview } from '@/api/stats'
import ChartBox from '@/components/ChartBox.vue'

const loading = ref(false)
const data = ref<StatsOverview | null>(null)
const error = ref('')

async function load() {
  loading.value = true
  error.value = ''
  try {
    data.value = await statsOverview()
  } catch (e) {
    error.value = '看板数据加载失败，请确认后端服务与数据库已启动'
  } finally {
    loading.value = false
  }
}

const cards = computed(() => {
  const d = data.value
  if (!d) return []
  return [
    { label: '素材总量', value: d.materialTotal, sub: `待审 ${d.materialPending} · 审核中 ${d.materialAuditing}`, icon: 'Files', color: 'var(--c-primary)' },
    { label: '审核通过', value: d.materialPassed, sub: `驳回 ${d.materialRejected}`, icon: 'CircleCheck', color: '#16a34a' },
    { label: '教材上线', value: d.textbookOnline, sub: `教材总量 ${d.textbookTotal}`, icon: 'Notebook', color: '#7c3aed' },
    { label: '学习人数', value: d.learners, sub: `完成关卡 ${d.studyFinished}`, icon: 'User', color: '#ea580c' },
    { label: '考试通过率', value: `${d.examPassRate}%`, sub: '客观题判分口径', icon: 'DataLine', color: '#0891b2' },
    { label: '录播已就绪', value: d.videoReady, sub: `录播总量 ${d.videoTotal}`, icon: 'VideoCamera', color: '#db2777' }
  ]
})

/** 素材漏斗（横向条形） */
const funnelOption = computed<EChartsOption>(() => {
  const d = data.value
  const labels = ['素材总量', '审核通过', '教材上线', '录播就绪']
  const values = d
    ? [d.materialTotal, d.materialPassed, d.textbookOnline, d.videoReady]
    : [0, 0, 0, 0]
  return {
    tooltip: { trigger: 'axis', axisPointer: { type: 'shadow' } },
    grid: { left: 80, right: 30, top: 20, bottom: 20 },
    xAxis: { type: 'value', splitLine: { lineStyle: { color: '#eef2f7' } } },
    yAxis: { type: 'category', data: labels, axisTick: { show: false } },
    series: [{
      type: 'bar',
      data: values,
      barWidth: 22,
      itemStyle: {
        borderRadius: [0, 6, 6, 0],
        color: (p: { dataIndex: number }) =>
          ['var(--c-primary)', '#16a34a', '#7c3aed', '#db2777'][p.dataIndex]
      },
      label: { show: true, position: 'right', fontWeight: 600 }
    }]
  }
})

/** 审核状态分布（环形） */
const auditOption = computed<EChartsOption>(() => {
  const d = data.value
  return {
    tooltip: { trigger: 'item' },
    legend: { bottom: 0, icon: 'circle' },
    series: [{
      type: 'pie',
      radius: ['48%', '70%'],
      center: ['50%', '45%'],
      avoidLabelOverlap: true,
      itemStyle: { borderColor: '#fff', borderWidth: 2 },
      label: { formatter: '{b}\n{c}' },
      data: [
        { name: '待审核', value: d?.materialPending ?? 0, itemStyle: { color: '#94a3b8' } },
        { name: '审核中', value: d?.materialAuditing ?? 0, itemStyle: { color: '#f59e0b' } },
        { name: '已通过', value: d?.materialPassed ?? 0, itemStyle: { color: '#16a34a' } },
        { name: '已驳回', value: d?.materialRejected ?? 0, itemStyle: { color: '#ef4444' } }
      ]
    }]
  }
})

/** 积分月榜 top5 */
const pointsOption = computed<EChartsOption>(() => {
  const list = data.value?.pointsTop5 ?? []
  return {
    tooltip: { trigger: 'axis', axisPointer: { type: 'shadow' } },
    grid: { left: 60, right: 20, top: 20, bottom: 30 },
    xAxis: { type: 'category', data: list.map((p) => `用户${p.userId}`), axisTick: { show: false } },
    yAxis: { type: 'value', splitLine: { lineStyle: { color: '#eef2f7' } } },
    series: [{
      type: 'bar',
      data: list.map((p) => p.points),
      barWidth: 30,
      itemStyle: { borderRadius: [6, 6, 0, 0], color: 'var(--c-primary)' },
      label: { show: true, position: 'top' }
    }]
  }
})

onMounted(load)
</script>

<template>
  <div v-loading="loading">
    <PageBack style="margin-bottom: 12px" />
    <el-alert v-if="error" type="error" :title="error" show-icon :closable="false"
              style="margin-bottom: 16px">
      <template #default>
        <el-button size="small" @click="load">重新加载</el-button>
      </template>
    </el-alert>

    <el-row :gutter="16">
      <el-col v-for="c in cards" :key="c.label" :span="8" style="margin-bottom: 16px">
        <div class="stat-card">
          <div class="stat-icon" :style="{ background: `${c.color}1a`, color: c.color }">
            <el-icon :size="20"><component :is="c.icon" /></el-icon>
          </div>
          <div class="stat-body">
            <div class="stat-label">{{ c.label }}</div>
            <div class="stat-value">{{ c.value }}</div>
            <div class="stat-sub">{{ c.sub }}</div>
          </div>
        </div>
      </el-col>
    </el-row>

    <el-row :gutter="16">
      <el-col :span="14">
        <div class="page-card">
          <h3 class="page-title">素材 → 教材转化漏斗</h3>
          <p class="page-desc">从原始素材汇聚到教材上线的关键节点数量</p>
          <ChartBox :option="funnelOption" height="300px" />
        </div>
      </el-col>
      <el-col :span="10">
        <div class="page-card">
          <h3 class="page-title">审核状态分布</h3>
          <p class="page-desc">待审积压量是审核团队的核心运营指标</p>
          <ChartBox :option="auditOption" height="300px" />
        </div>
      </el-col>
    </el-row>

    <div class="page-card" style="margin-top: 16px">
      <h3 class="page-title">积分月度排行榜 Top5</h3>
      <p class="page-desc">学员通过关卡验证获得积分，按月滚动统计</p>
      <ChartBox :option="pointsOption" height="260px" />
    </div>
  </div>
</template>

<style scoped>
.stat-card {
  background: #fff; border: 1px solid var(--c-border); border-radius: var(--radius);
  padding: 18px; display: flex; gap: 14px; align-items: flex-start;
}
.stat-icon { width: 40px; height: 40px; border-radius: 10px; display: grid; place-items: center; }
.stat-label { font-size: 13px; color: var(--c-text-sub); }
.stat-value { font-size: 26px; font-weight: 700; line-height: 1.2; margin: 2px 0; }
.stat-sub { font-size: 12px; color: #9ca3af; }
</style>
