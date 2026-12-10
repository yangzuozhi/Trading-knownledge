<script setup lang="ts">
import { computed, onMounted, ref } from 'vue'
import { useRouter } from 'vue-router'
import { learnCenter, memberCenter, type CenterResp, type LearnTask, type MemberCenterResp } from '@/api/learnCenter'
import { learnOverview, type LearnOverview } from '@/api/learn'
import { useUserStore } from '@/stores/user'
import TaskCard from '@/components/learn/TaskCard.vue'

const router = useRouter()
const user = useUserStore()

const loading = ref(true)
const center = ref<CenterResp | null>(null)
const member = ref<MemberCenterResp | null>(null)
const ov = ref<LearnOverview | null>(null)

const hour = new Date().getHours()
const greeting = computed(() => (hour < 6 ? '夜深了' : hour < 12 ? '早上好' : hour < 18 ? '下午好' : '晚上好'))

/** 今日应优先处理的 3 件事：应学 + 在学混排，紧急优先 */
const todayTasks = computed<LearnTask[]>(() => {
  if (!center.value) return []
  const todo = center.value.todo.slice(0, 3).map(t => ({ ...t, _tab: 'TODO' as const }))
  const doing = center.value.doing.slice(0, 2).map(t => ({ ...t, _tab: 'DOING' as const }))
  return [...doing, ...todo].slice(0, 4) as (LearnTask & { _tab: 'TODO' | 'DOING' })[]
})

const todoCount = computed(() => center.value?.counts.todo ?? 0)
const doingCount = computed(() => center.value?.counts.doing ?? 0)
const doneCount = computed(() => center.value?.counts.done ?? 0)

/** 今日学习进度（按每日目标分钟估算） */
const dailyGoal = ref(30)
const todayMinutes = computed(() => {
  // 简化：用近 14 天最后一天数据；无数据则为 0
  return ov.value?.studyMinutes ? Math.min(ov.value.studyMinutes % 60 || 0, dailyGoal.value) : 0
})
const dailyPct = computed(() => Math.min(100, Math.round((todayMinutes.value / dailyGoal.value) * 100)))

const cont = computed(() => ov.value?.continueBook || null)
const fmtMinutes = (m?: number) => {
  const v = m || 0
  if (v < 60) return `${v} 分钟`
  return `${Math.floor(v / 60)} 小时 ${v % 60} 分`
}
const fmtTime = (t?: string | null) => (t ? t.replace('T', ' ').slice(5, 16) : '—')

async function load() {
  loading.value = true
  try {
    const [c, m, o] = await Promise.all([learnCenter({ tab: 'TODO' }), memberCenter(), learnOverview()])
    center.value = c
    member.value = m
    ov.value = o
  } finally {
    loading.value = false
  }
}
onMounted(load)

const QUICK = [
  { label: '应学任务', path: '/learn/center?tab=TODO', icon: 'Flag', color: '#4f46e5', bg: '#eef2ff', num: () => todoCount.value },
  { label: '在学任务', path: '/learn/center?tab=DOING', icon: 'Loading', color: '#ea580c', bg: '#fff7ed', num: () => doingCount.value },
  { label: '已学任务', path: '/learn/center?tab=DONE', icon: 'CircleCheck', color: '#059669', bg: '#ecfdf5', num: () => doneCount.value },
  { label: '作业中心', path: '/learn/center?tab=HOMEWORK', icon: 'EditPen', color: '#db2777', bg: '#fdf2f8', num: () => ov.value?.todoHomework ?? 0, unit: '份' },
  { label: '数据中心', path: '/learn/data', icon: 'DataAnalysis', color: '#0891b2', bg: '#ecfeff', num: () => member.value?.points ?? 0, unit: '积分' }
]
</script>

<template>
  <div v-loading="loading" class="wb">
    <!-- 顶部欢迎 -->
    <section class="hero">
      <div class="hero-left">
        <div class="hero-hi">{{ greeting }}，{{ user.realName || '同学' }} 👋</div>
        <div class="hero-sub">
          你还有 <b>{{ todoCount }}</b> 项应学任务待开始，<b>{{ doingCount }}</b> 项正在进行中。
          <template v-if="cont">继续学习「{{ cont.title }}」，进度 {{ cont.progress }}%。</template>
        </div>
        <div class="hero-actions">
          <button v-if="cont" class="hero-btn main" @click="router.push(`/learn/study/${cont.id}`)">
            <el-icon><VideoPlay /></el-icon> 继续学习
          </button>
          <button class="hero-btn" @click="router.push('/learn/center?tab=TODO')">
            <el-icon><Flag /></el-icon> 去应学任务
          </button>
        </div>
      </div>
      <div class="hero-right">
        <div class="ring-wrap">
          <el-progress type="dashboard" :percentage="dailyPct" :width="104" :stroke-width="8"
                       :color="[{ color: '#a5b4fc', percentage: 50 }, { color: '#818cf8', percentage: 80 }, { color: '#22d3ee', percentage: 100 }]">
            <template #default>
              <div class="ring-v">{{ dailyPct }}<span>%</span></div>
              <div class="ring-l">今日目标</div>
            </template>
          </el-progress>
          <div class="ring-desc">{{ todayMinutes }} / {{ dailyGoal }} 分钟</div>
        </div>
      </div>
    </section>

    <!-- 快捷入口 -->
    <section class="quick">
      <div v-for="q in QUICK" :key="q.label" class="q-card" @click="router.push(q.path)">
        <div class="q-ico" :style="{ background: q.bg, color: q.color }">
          <el-icon :size="19"><component :is="q.icon" /></el-icon>
        </div>
        <div class="q-body">
          <div class="q-num">{{ q.num() }}<span>{{ q.unit || '项' }}</span></div>
          <div class="q-lab">{{ q.label }}</div>
        </div>
        <el-icon class="q-arrow"><Right /></el-icon>
      </div>
    </section>

    <div class="grid">
      <!-- 左：今日待办 -->
      <div class="col">
        <section class="card">
          <h3 class="card-title">
            <el-icon class="t-ico"><Sunny /></el-icon> 今日要做的事
            <span class="more" @click="router.push('/learn/center?tab=TODO')">全部 ›</span>
          </h3>
          <div v-if="todayTasks.length" class="tl">
            <TaskCard v-for="t in todayTasks" :key="t.taskType + t.bizId" :task="t"
                      :tab="(t as any)._tab" />
          </div>
          <div v-else class="done-all">
            <el-icon :size="26" color="#10b981"><CircleCheckFilled /></el-icon>
            <div>
              <div class="da-t">今天的任务都清空了</div>
              <div class="da-d">可以去「全部课程」自由学习，或到会员中心看看成长任务</div>
            </div>
          </div>
        </section>

        <!-- 继续学习 -->
        <section v-if="cont" class="card">
          <h3 class="card-title"><el-icon class="t-ico"><Position /></el-icon> 继续学习</h3>
          <div class="cont" @click="router.push(`/learn/study/${cont.id}`)">
            <div class="cont-cover">
              <span class="cc-attr">{{ cont.mainAttr?.toUpperCase() }}</span>
              <span class="cc-play">▶</span>
            </div>
            <div class="cont-body">
              <div class="cont-t">{{ cont.title }}</div>
              <div class="cont-d">{{ cont.description || '从上次停下的地方继续' }}</div>
              <el-progress :percentage="cont.progress" :stroke-width="7" :show-text="false" style="margin-top: 8px" />
              <div class="cont-meta">
                {{ cont.learnedChapters }} / {{ cont.chapterCount }} 章 · 已学 {{ fmtMinutes(cont.studyMinutes) }}
                <template v-if="cont.lastLearnAt"> · 上次 {{ fmtTime(cont.lastLearnAt) }}</template>
              </div>
            </div>
          </div>
        </section>
      </div>

      <!-- 右：等级卡 + 近期课次 -->
      <div class="col side">
        <section v-if="member" class="level-card">
          <div class="lv-top">
            <div class="lv-icon">{{ member.levelIcon }}</div>
            <div class="lv-info">
              <div class="lv-name">{{ member.levelName }}</div>
              <div class="lv-no">{{ member.memberNo || '学员' }}</div>
            </div>
            <div class="lv-points">{{ member.points }}<span>积分</span></div>
          </div>
          <div class="lv-bar">
            <div class="lv-bar-in" :style="{ width: member.toNext + '%' }" />
          </div>
          <div class="lv-next">
            <template v-if="member.nextNeed">
              距「{{ member.nextLevelName }}」还差 <b>{{ member.nextNeed - member.points }}</b> 分
            </template>
            <template v-else>已达最高等级 🎉</template>
          </div>
          <div class="lv-foot" @click="router.push('/learn/member')">
            查看权益与成长任务 <el-icon><Right /></el-icon>
          </div>
        </section>

        <section class="card">
          <h3 class="card-title"><el-icon class="t-ico"><Calendar /></el-icon> 近期课次</h3>
          <div v-if="ov?.upcoming?.length" class="ses-list">
            <div v-for="s in ov.upcoming" :key="s.id" class="ses">
              <div class="ses-date">
                <b>{{ (s.startTime || '').slice(8, 10) }}</b>
                <span>{{ (s.startTime || '').slice(5, 7) }} 月</span>
              </div>
              <div class="ses-body">
                <div class="ses-t">{{ s.title }}</div>
                <div class="ses-s">{{ s.className }} · {{ (s.startTime || '').slice(11, 16) }}</div>
              </div>
            </div>
          </div>
          <el-empty v-else description="暂无排课" :image-size="60" />
        </section>
      </div>
    </div>
  </div>
</template>

<style scoped>
.wb { display: flex; flex-direction: column; gap: 16px; }

.hero {
  display: flex; align-items: center; justify-content: space-between; gap: 20px;
  padding: 26px 30px; border-radius: 18px; color: #fff; position: relative; overflow: hidden;
  background: linear-gradient(115deg, #4338ca, #5b21b6 52%, #0e7490);
}
.hero::after {
  content: ''; position: absolute; inset: 0;
  background: radial-gradient(420px 260px at 88% 10%, rgba(255, 255, 255, .2), transparent 70%);
}
.hero-left { position: relative; z-index: 1; }
.hero-hi { font-size: 22px; font-weight: 700; }
.hero-sub { font-size: 13px; color: rgba(255, 255, 255, .86); margin-top: 9px; line-height: 1.7; }
.hero-sub b { color: #fff; }
.hero-actions { display: flex; gap: 10px; margin-top: 16px; }
.hero-btn {
  height: 36px; padding: 0 16px; border-radius: 10px; cursor: pointer; font-size: 13px;
  display: inline-flex; align-items: center; gap: 6px; border: 1px solid rgba(255, 255, 255, .35);
  background: rgba(255, 255, 255, .14); color: #fff; transition: all .15s;
}
.hero-btn:hover { background: rgba(255, 255, 255, .26); }
.hero-btn.main { background: #fff; color: #4338ca; border-color: #fff; font-weight: 600; }
.hero-right { position: relative; z-index: 1; flex: none; }
.ring-wrap :deep(.el-progress__text) { color: #fff !important; }
.ring-v { font-size: 21px; font-weight: 700; }
.ring-v span { font-size: 12px; }
.ring-l { font-size: 10.5px; color: rgba(255, 255, 255, .75); }
.ring-desc { text-align: center; font-size: 11px; color: rgba(255, 255, 255, .8); margin-top: 4px; }

.quick { display: grid; grid-template-columns: repeat(4, 1fr); gap: 12px; }
.q-card {
  display: flex; align-items: center; gap: 12px; background: #fff; border: 1px solid var(--c-border);
  border-radius: 14px; padding: 14px 16px; cursor: pointer; transition: all .16s;
}
.q-card:hover { border-color: #c7d2fe; transform: translateY(-1px); box-shadow: 0 10px 24px -18px rgba(79, 70, 229, .6); }
.q-ico { width: 38px; height: 38px; border-radius: 11px; display: grid; place-items: center; flex: none; }
.q-body { flex: 1; min-width: 0; }
.q-num { font-size: 20px; font-weight: 700; line-height: 1.15; }
.q-num span { font-size: 11.5px; color: #94a3b8; font-weight: 500; margin-left: 2px; }
.q-lab { font-size: 11.5px; color: var(--c-text-sub); margin-top: 2px; }
.q-arrow { color: #cbd5e1; font-size: 13px; }

.grid { display: grid; grid-template-columns: 1.5fr 1fr; gap: 16px; align-items: start; }
.col { display: flex; flex-direction: column; gap: 16px; }
.card-title { display: flex; align-items: center; gap: 8px; }
.t-ico { color: var(--c-primary); }
.more { margin-left: auto; font-size: 12px; font-weight: 400; color: #94a3b8; cursor: pointer; }
.more:hover { color: var(--c-primary); }

.tl { display: flex; flex-direction: column; gap: 9px; }
.done-all {
  display: flex; align-items: center; gap: 12px; padding: 18px; border-radius: 12px;
  background: #f0fdf4; border: 1px solid #bbf7d0;
}
.da-t { font-size: 13.5px; font-weight: 600; color: #166534; }
.da-d { font-size: 12px; color: #15803d; margin-top: 3px; }

.cont { display: flex; gap: 14px; cursor: pointer; padding: 4px; border-radius: 12px; transition: background .15s; }
.cont:hover { background: #fafbff; }
.cont-cover {
  width: 100px; height: 100px; border-radius: 12px; flex: none; position: relative;
  background: linear-gradient(135deg, #4f46e5, #06b6d4); display: grid; place-items: center;
}
.cc-attr {
  position: absolute; top: 8px; left: 8px; font-size: 10.5px; color: #fff;
  background: rgba(0, 0, 0, .22); padding: 1px 7px; border-radius: 99px;
}
.cc-play {
  width: 36px; height: 36px; border-radius: 50%; background: rgba(255, 255, 255, .92);
  color: #4f46e5; display: grid; place-items: center; font-size: 12px; padding-left: 3px;
}
.cont-body { flex: 1; min-width: 0; }
.cont-t { font-size: 14.5px; font-weight: 700; }
.cont-d {
  font-size: 12.5px; color: var(--c-text-sub); margin-top: 4px; line-height: 1.6;
  display: -webkit-box; -webkit-line-clamp: 2; -webkit-box-orient: vertical; overflow: hidden;
}
.cont-meta { font-size: 11.5px; color: #94a3b8; margin-top: 7px; }

.col.side { gap: 16px; }
.level-card {
  border-radius: 16px; padding: 18px; color: #fff; position: relative; overflow: hidden;
  background: linear-gradient(130deg, #1e1b4b, #4c1d95 60%, #0e7490);
}
.lv-top { display: flex; align-items: center; gap: 11px; }
.lv-icon { font-size: 26px; }
.lv-info { flex: 1; }
.lv-name { font-size: 15px; font-weight: 700; }
.lv-no { font-size: 11px; color: rgba(255, 255, 255, .7); margin-top: 2px; }
.lv-points { font-size: 22px; font-weight: 700; text-align: right; }
.lv-points span { font-size: 10.5px; font-weight: 400; opacity: .8; margin-left: 3px; }
.lv-bar {
  height: 6px; border-radius: 99px; background: rgba(255, 255, 255, .18); margin-top: 14px; overflow: hidden;
}
.lv-bar-in {
  height: 100%; border-radius: 99px; transition: width .4s;
  background: linear-gradient(90deg, #a5b4fc, #22d3ee);
}
.lv-next { font-size: 11.5px; color: rgba(255, 255, 255, .82); margin-top: 8px; }
.lv-next b { color: #fde68a; font-size: 13px; }
.lv-foot {
  margin-top: 14px; padding-top: 12px; border-top: 1px solid rgba(255, 255, 255, .15);
  font-size: 12px; display: flex; align-items: center; justify-content: space-between;
  cursor: pointer; color: rgba(255, 255, 255, .9);
}
.lv-foot:hover { color: #fff; }

.ses-list { display: flex; flex-direction: column; gap: 10px; }
.ses { display: flex; gap: 11px; align-items: center; }
.ses-date {
  width: 44px; height: 44px; border-radius: 11px; background: #f4f5fb; flex: none;
  display: flex; flex-direction: column; align-items: center; justify-content: center;
}
.ses-date b { font-size: 15px; color: var(--c-primary); }
.ses-date span { font-size: 9.5px; color: #94a3b8; }
.ses-t { font-size: 13px; font-weight: 600; }
.ses-s { font-size: 11.5px; color: #94a3b8; margin-top: 2px; }
</style>
