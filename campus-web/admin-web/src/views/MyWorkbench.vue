<script setup lang="ts">
/**
 * 我的工作台：所有角色登录后的统一首页。
 * 数据全部来自后端 /api/stats/my（当前用户视角），保证任何角色都不空。
 */
import { computed, onMounted, ref } from 'vue'
import { useRouter } from 'vue-router'
import { statsMy, type MyWorkbench } from '@/api/stats'
import { useUserStore } from '@/stores/user'
import { ATTR_LABELS, DIFFICULTY_LABELS, ROLE_LABELS } from '@/utils/format'

const router = useRouter()
const user = useUserStore()
const loading = ref(false)
const data = ref<MyWorkbench | null>(null)
const error = ref('')

async function load() {
  loading.value = true
  error.value = ''
  try {
    data.value = await statsMy()
  } catch {
    error.value = '工作台数据加载失败，请确认后端服务已启动'
  } finally {
    loading.value = false
  }
}

const roleName = computed(() => ROLE_LABELS[data.value?.roleCode || user.role] || user.role)

/** 顶部四张核心卡片：按角色侧重点不同 */
const cards = computed(() => {
  const d = data.value
  if (!d) return []
  return [
    { label: '我的积分', value: d.myPoints, sub: `当前排名第 ${d.myRank} 名`, icon: 'Trophy', color: '#d97706' },
    { label: '我上传的素材', value: d.myMaterialTotal, sub: `通过 ${d.myMaterialPassed} · 待审 ${d.myMaterialPending}`, icon: 'Files', color: 'var(--c-primary)' },
    { label: '我在学教材', value: d.myStudyCount, sub: `已完成 ${d.myStudyFinished} 门 · 累计 ${d.myStudyMinutes} 分钟`, icon: 'Reading', color: '#7c3aed' },
    { label: '我的考试', value: `${d.myExamPassed}/${d.myExamCount}`, sub: d.myExamCount ? '已通过 / 已参加' : '还没有考试记录', icon: 'EditPen', color: '#16a34a' }
  ]
})

const hasPath = computed(() => (data.value?.myPath?.length || 0) > 0)

onMounted(async () => {
  await user.refreshMe()
  await load()
})
</script>

<template>
  <div v-loading="loading" class="wb">
    <PageBack style="margin-bottom: 10px" />
    <!-- 欢迎条 -->
    <div class="hero">
      <div class="hero-left">
        <div class="hi">你好，{{ user.realName }}</div>
        <div class="desc">
          当前身份：<b>{{ roleName }}</b>
          <template v-if="user.roles.filter(r => r !== user.role).length">
            · 兼 {{ user.roles.filter(r => r !== user.role).map(r => ROLE_LABELS[r] || r).join('、') }}
          </template>
          <span v-if="data?.myAgentTasks" class="todo-dot">· {{ data.myAgentTasks }} 条智能体建议待你确认</span>
        </div>
      </div>
      <div class="hero-actions">
        <el-button v-if="user.hasPerm('teach:all')" type="primary" @click="router.push('/prep')">
          进入备课中心
        </el-button>
        <el-button v-if="user.hasPerm('teach:all')" @click="router.push('/teach')">授课</el-button>
        <el-button v-if="user.hasPerm('teach:all')" @click="router.push('/record')">录课</el-button>
        <el-button type="primary" plain @click="router.push('/textbooks')">去教材库</el-button>
        <el-button v-if="user.hasPerm('material:upload')" @click="router.push('/libraries')">素材库</el-button>
        <el-button v-if="user.hasPerm('material:audit')" @click="router.push('/audit')">进入审核</el-button>
      </div>
    </div>

    <el-alert v-if="error" :title="error" type="error" show-icon :closable="false" style="margin-bottom:16px" />

    <!-- 核心指标 -->
    <div class="cards">
      <div v-for="c in cards" :key="c.label" class="card">
        <div class="card-icon" :style="{ background: c.color + '18', color: c.color }">
          <el-icon :size="22"><component :is="c.icon" /></el-icon>
        </div>
        <div class="card-body">
          <div class="card-label">{{ c.label }}</div>
          <div class="card-value" :style="{ color: c.color }">{{ c.value }}</div>
          <div class="card-sub">{{ c.sub }}</div>
        </div>
      </div>
    </div>

    <div class="grid2">
      <!-- 我的闯关路径 -->
      <el-card shadow="never" class="panel">
        <template #header><span class="panel-title">我的闯关路径</span></template>
        <div v-if="hasPath" class="path">
          <div v-for="(p, i) in data!.myPath" :key="p.textbook_id" class="step">
            <div class="step-no" :class="{ done: p.progress >= 100 }">{{ p.stage_no }}</div>
            <div class="step-body">
              <div class="step-title">{{ p.title }}</div>
              <el-progress :percentage="p.progress" :stroke-width="8"
                           :status="p.progress >= 100 ? 'success' : undefined" />
            </div>
            <div v-if="i < data!.myPath.length - 1" class="step-line" />
          </div>
        </div>
        <el-empty v-else description="你的角色暂未配置闯关路径" :image-size="70" />
      </el-card>

      <!-- 我的最近积分动态 -->
      <el-card shadow="never" class="panel">
        <template #header><span class="panel-title">我的积分动态</span></template>
        <el-timeline v-if="data?.myRecentPoints?.length" style="padding-left:4px">
          <el-timeline-item v-for="(r, i) in data.myRecentPoints" :key="i"
                            :timestamp="r.ts" placement="top"
                            :color="r.change >= 0 ? '#16a34a' : '#dc2626'">
            <span class="pt-reason">{{ r.reason }}</span>
            <span class="pt-change" :class="r.change >= 0 ? 'plus' : 'minus'">
              {{ r.change >= 0 ? '+' : '' }}{{ r.change }}
            </span>
          </el-timeline-item>
        </el-timeline>
        <el-empty v-else description="暂无积分记录，去学习或上传素材赚积分吧" :image-size="70" />
      </el-card>
    </div>

    <!-- 推荐给我学的教材 -->
    <el-card shadow="never" class="panel" style="margin-top:16px">
      <template #header>
        <div class="panel-head">
          <span class="panel-title">为你推荐的教材</span>
          <el-button text type="primary" @click="router.push('/textbooks')">查看全部 →</el-button>
        </div>
      </template>
      <div v-if="data?.myTextbooks?.length" class="tbs">
        <div v-for="t in data.myTextbooks" :key="t.id" class="tb" @click="router.push('/textbooks')">
          <div class="tb-attr" :class="'attr-' + t.main_attr">{{ ATTR_LABELS[t.main_attr] || t.main_attr }}</div>
          <div class="tb-title">{{ t.title }}</div>
          <div class="tb-meta">
            <el-tag size="small" type="info">{{ DIFFICULTY_LABELS[t.difficulty] || t.difficulty }}</el-tag>
            <span v-if="t.duration" class="tb-dur">{{ t.duration }} 分钟</span>
          </div>
        </div>
      </div>
      <el-empty v-else description="暂无适配你角色的教材" :image-size="70" />
    </el-card>
  </div>
</template>

<style scoped>
.wb { display: flex; flex-direction: column; }
.hero {
  display: flex; justify-content: space-between; align-items: center; flex-wrap: wrap; gap: 12px;
  background: linear-gradient(120deg, #3730a3, var(--c-primary) 55%, var(--c-accent));
  color: #fff; border-radius: 12px; padding: 20px 24px; margin-bottom: 16px;
}
.hi { font-size: 20px; font-weight: 700; }
.desc { font-size: 13px; opacity: .9; margin-top: 6px; }
.todo-dot { color: #fde68a; font-weight: 600; }
.hero-actions :deep(.el-button) { background: rgba(255,255,255,.14); border-color: rgba(255,255,255,.35); color: #fff; }
.hero-actions :deep(.el-button:hover) { background: rgba(255,255,255,.28); }

.cards { display: grid; grid-template-columns: repeat(auto-fit, minmax(220px, 1fr)); gap: 14px; }
.card {
  background: #fff; border-radius: 12px; padding: 18px; display: flex; gap: 14px;
  box-shadow: 0 1px 3px rgba(15,23,42,.06);
}
.card-icon { width: 44px; height: 44px; border-radius: 10px; display: flex; align-items: center; justify-content: center; flex-shrink: 0; }
.card-label { font-size: 13px; color: #64748b; }
.card-value { font-size: 26px; font-weight: 700; line-height: 1.3; }
.card-sub { font-size: 12px; color: #94a3b8; margin-top: 2px; }

.grid2 { display: grid; grid-template-columns: 1fr 1fr; gap: 16px; margin-top: 16px; }
@media (max-width: 1100px) { .grid2 { grid-template-columns: 1fr; } }
.panel { border-radius: 12px; }
.panel-title { font-weight: 700; color: #1e293b; }
.panel-head { display: flex; justify-content: space-between; align-items: center; }

.path { position: relative; }
.step { display: flex; gap: 12px; align-items: flex-start; padding: 10px 0; position: relative; }
.step-no {
  width: 28px; height: 28px; border-radius: 50%; background: #e2e8f0; color: #64748b;
  display: flex; align-items: center; justify-content: center; font-weight: 700; font-size: 13px; flex-shrink: 0;
}
.step-no.done { background: #16a34a; color: #fff; }
.step-body { flex: 1; }
.step-title { font-size: 14px; font-weight: 600; margin-bottom: 6px; }
.step-line { position: absolute; left: 13px; top: 38px; bottom: -10px; width: 2px; background: #e2e8f0; }

.pt-reason { font-size: 13px; color: #334155; }
.pt-change { margin-left: 8px; font-weight: 700; font-size: 13px; }
.pt-change.plus { color: #16a34a; }
.pt-change.minus { color: #dc2626; }

.tbs { display: grid; grid-template-columns: repeat(auto-fill, minmax(220px, 1fr)); gap: 12px; }
.tb {
  border: 1px solid #eef2f7; border-radius: 10px; padding: 14px; cursor: pointer; transition: all .18s;
  background: #fafbfe;
}
.tb:hover { border-color: #bfdbfe; box-shadow: 0 4px 12px rgba(79, 70, 229,.1); transform: translateY(-2px); }
.tb-attr {
  display: inline-block; width: 26px; height: 26px; line-height: 26px; text-align: center;
  border-radius: 6px; font-weight: 700; color: #fff; font-size: 13px; margin-bottom: 8px;
}
.attr-dao { background: #7c3aed; } .attr-fa { background: var(--c-primary); } .attr-shu { background: #0891b2; }
.attr-qi { background: #ea580c; } .attr-shi { background: #db2777; } .attr-xin { background: #16a34a; }
.tb-title { font-size: 14px; font-weight: 600; color: #1e293b; line-height: 1.4; min-height: 40px; }
.tb-meta { display: flex; align-items: center; gap: 8px; margin-top: 8px; }
.tb-dur { font-size: 12px; color: #94a3b8; }
</style>
