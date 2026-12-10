<script setup lang="ts">
import { computed, onMounted, ref } from 'vue'
import { useRouter } from 'vue-router'
import { learnOverview, type LearnOverview } from '@/api/learn'
import { ATTR_LABELS, DIFFICULTY_LABELS } from '@/utils/format'
import { useUserStore } from '@/stores/user'

const router = useRouter()
const user = useUserStore()

const ATTR_COVER: Record<string, string> = {
  dao: 'linear-gradient(135deg, #7c3aed, #a78bfa)',
  fa: 'linear-gradient(135deg, var(--c-primary), #60a5fa)',
  shu: 'linear-gradient(135deg, #0891b2, #22d3ee)',
  qi: 'linear-gradient(135deg, #059669, #34d399)',
  shi: 'linear-gradient(135deg, #ea580c, #fb923c)',
  xin: 'linear-gradient(135deg, #db2777, #f472b6)'
}
const coverOf = (attr: string) => ATTR_COVER[attr] || 'linear-gradient(135deg, #4f46e5, #06b6d4)'
const loading = ref(true)
const ov = ref<LearnOverview | null>(null)

const hour = new Date().getHours()
const greeting = computed(() => (hour < 6 ? '夜深了' : hour < 12 ? '早上好' : hour < 18 ? '下午好' : '晚上好'))

const cont = computed(() => ov.value?.continueBook || null)
const progressPct = computed(() => cont.value?.progress ?? 0)

const fmtMinutes = (m?: number) => {
  const v = m || 0
  if (v < 60) return `${v} 分钟`
  const h = Math.floor(v / 60)
  return `${h} 小时 ${v % 60} 分`
}
const fmtTime = (t?: string | null) => (t ? t.replace('T', ' ').slice(5, 16) : '—')

async function load() {
  loading.value = true
  try { ov.value = await learnOverview() } finally { loading.value = false }
}
onMounted(load)
</script>

<template>
  <div v-loading="loading" class="home">
    <!-- 顶部欢迎条 -->
    <section class="welcome">
      <div class="w-left">
        <div class="w-hi">{{ greeting }}，{{ user.realName }}<span class="w-emoji">👋</span></div>
        <div class="w-desc">
          今天继续加油 —— 你已累计学习
          <b>{{ fmtMinutes(ov?.studyMinutes) }}</b>，完成
          <b>{{ ov?.learnedChapters || 0 }} / {{ ov?.totalChapters || 0 }}</b> 个章节
        </div>
        <div class="w-actions">
          <button v-if="cont" class="btn-primary" @click="router.push(`/learn/study/${cont.id}`)">
            <el-icon><VideoPlay /></el-icon> 继续学习
          </button>
          <button class="btn-ghost on-dark" @click="router.push('/learn/courses')">
            <el-icon><Reading /></el-icon> 全部课程
          </button>
        </div>
      </div>
      <div class="w-ring">
        <el-progress type="dashboard" :percentage="progressPct" :width="112" :stroke-width="9"
                     :color="[{ color: '#a5b4fc', percentage: 40 }, { color: '#818cf8', percentage: 75 }, { color: '#22d3ee', percentage: 100 }]">
          <template #default>
            <div class="ring-val">{{ progressPct }}<span>%</span></div>
            <div class="ring-lab">当前课程</div>
          </template>
        </el-progress>
      </div>
    </section>

    <!-- KPI -->
    <section class="kpis">
      <div class="kpi">
        <div class="k-ico i1"><el-icon><Reading /></el-icon></div>
        <div>
          <div class="k-val">{{ ov?.learningCount || 0 }}<span>门</span></div>
          <div class="k-lab">在学课程</div>
        </div>
      </div>
      <div class="kpi">
        <div class="k-ico i2"><el-icon><EditPen /></el-icon></div>
        <div>
          <div class="k-val">{{ ov?.todoHomework || 0 }}<span>份</span></div>
          <div class="k-lab">待做作业</div>
        </div>
      </div>
      <div class="kpi">
        <div class="k-ico i3"><el-icon><Trophy /></el-icon></div>
        <div>
          <div class="k-val">{{ ov?.points || 0 }}<span>分</span></div>
          <div class="k-lab">学习积分<em v-if="ov?.rank"> · 第 {{ ov.rank }} 名</em></div>
        </div>
      </div>
      <div class="kpi">
        <div class="k-ico i4"><el-icon><Medal /></el-icon></div>
        <div>
          <div class="k-val">{{ ov?.avgScore || 0 }}<span>分</span></div>
          <div class="k-lab">作业平均分</div>
        </div>
      </div>
    </section>

    <div class="cols">
      <!-- 左：继续学习 + 待办 -->
      <div class="col-main">
        <section class="card">
          <h3 class="card-title">
            <el-icon class="t-ico"><Position /></el-icon> 继续学习
            <span class="muted" style="font-weight: 400; margin-left: auto; font-size: 12px">最近学习</span>
          </h3>

          <div v-if="cont" class="cont" @click="router.push(`/learn/study/${cont.id}`)">
            <div class="cont-cover" :style="{ background: coverOf(cont.mainAttr) }">
              <span class="cc-attr">{{ ATTR_LABELS[cont.mainAttr] || cont.mainAttr }}</span>
              <span class="cc-play">▶</span>
            </div>
            <div class="cont-body">
              <div class="cont-title">{{ cont.title }}</div>
              <div class="cont-desc">{{ cont.description || '继续上次的学习进度' }}</div>
              <div class="cont-meta">
                <el-tag size="small" effect="plain">{{ DIFFICULTY_LABELS[cont.difficulty] || cont.difficulty }}</el-tag>
                <span>{{ cont.learnedChapters }} / {{ cont.chapterCount }} 章</span>
                <span>· 已学 {{ fmtMinutes(cont.studyMinutes) }}</span>
                <span v-if="cont.lastLearnAt">· 上次 {{ fmtTime(cont.lastLearnAt) }}</span>
              </div>
              <el-progress :percentage="cont.progress" :stroke-width="8" :show-text="false" class="cont-bar" />
            </div>
          </div>
          <el-empty v-else description="还没有可学的课程，等老师上架教材后再来" :image-size="72" />
        </section>

        <section class="card">
          <h3 class="card-title">
            <el-icon class="t-ico"><EditPen /></el-icon> 待做作业
            <span class="muted" style="font-weight: 400; margin-left: auto; font-size: 12px"
                  @click="router.push('/learn/center?tab=HOMEWORK')" role="button">全部作业 ›</span>
          </h3>
          <div v-if="ov?.recentHomeworks?.length" class="hw-list">
            <div v-for="h in ov.recentHomeworks" :key="h.id" class="hw" @click="router.push(`/learn/homeworks/${h.id}`)">
              <div class="hw-dot" :class="{ done: h.myStatus !== 'TODO' }">
                <el-icon v-if="h.myStatus !== 'TODO'"><Check /></el-icon>
              </div>
              <div class="hw-main">
                <div class="hw-t">{{ h.title }}</div>
                <div class="hw-s">
                  {{ h.sessionTitle || h.chapterTitle || '课后作业' }}
                  <span v-if="h.deadline"> · 截止 {{ fmtTime(h.deadline) }}</span>
                </div>
              </div>
              <div class="hw-right">
                <el-tag v-if="h.myStatus === 'TODO'" size="small" type="warning" effect="light">待完成</el-tag>
                <el-tag v-else-if="h.myStatus === 'SUBMITTED'" size="small" type="info" effect="light">已提交</el-tag>
                <el-tag v-else size="small" type="success" effect="light">{{ h.myScore }} 分</el-tag>
              </div>
            </div>
          </div>
          <el-empty v-else description="暂无待做作业" :image-size="72" />
        </section>
      </div>

      <!-- 右：课表 + 学习提示 -->
      <div class="col-side">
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

        <section class="tip-card">
          <div class="tip-ico">💡</div>
          <div class="tip-t">学习小建议</div>
          <div class="tip-d">
            每学完一章点「标记完成」，进度才会保存；章节全部完成后可去「我的课程」做关卡验证，
            通过 +10 积分。
          </div>
        </section>
      </div>
    </div>
  </div>
</template>

<style scoped>
.home { display: flex; flex-direction: column; gap: 16px; }

.welcome {
  display: flex; align-items: center; justify-content: space-between; gap: 20px;
  padding: 26px 30px; border-radius: 18px; color: #fff; position: relative; overflow: hidden;
  background: linear-gradient(115deg, #4338ca, #5b21b6 52%, #0e7490);
}
.welcome::after {
  content: ''; position: absolute; inset: 0;
  background: radial-gradient(420px 260px at 88% 10%, rgba(255, 255, 255, .22), transparent 70%);
}
.w-hi { font-size: 22px; font-weight: 700; letter-spacing: .3px; }
.w-emoji { margin-left: 6px; }
.w-desc { font-size: 13px; color: rgba(255, 255, 255, .85); margin-top: 8px; }
.w-desc b { color: #fff; }
.w-actions { display: flex; gap: 10px; margin-top: 16px; }
.w-actions .btn-primary { background: #fff; color: #4338ca; box-shadow: none; }
.btn-ghost.on-dark { background: rgba(255, 255, 255, .14); border-color: rgba(255, 255, 255, .35); color: #fff; }
.btn-ghost.on-dark:hover { background: rgba(255, 255, 255, .26); border-color: #fff; color: #fff; }
.w-ring { position: relative; z-index: 1; flex: none; }
.w-ring :deep(.el-progress__text) { color: #fff !important; }
.ring-val { font-size: 22px; font-weight: 700; }
.ring-val span { font-size: 12px; margin-left: 1px; }
.ring-lab { font-size: 10.5px; color: rgba(255, 255, 255, .75); margin-top: 2px; }

.kpis { display: grid; grid-template-columns: repeat(4, 1fr); gap: 12px; }
.kpi {
  background: #fff; border: 1px solid var(--c-border); border-radius: 14px; padding: 15px 16px;
  display: flex; align-items: center; gap: 12px;
}
.k-ico { width: 38px; height: 38px; border-radius: 11px; display: grid; place-items: center; font-size: 18px; flex: none; }
.i1 { background: #eef2ff; color: #4f46e5; }
.i2 { background: #fff7ed; color: #ea580c; }
.i3 { background: #fffbeb; color: #d97706; }
.i4 { background: #ecfdf5; color: #059669; }
.k-val { font-size: 22px; font-weight: 700; line-height: 1.1; }
.k-val span { font-size: 12px; font-weight: 500; color: #94a3b8; margin-left: 2px; }
.k-lab { font-size: 11.5px; color: var(--c-text-sub); margin-top: 3px; }
.k-lab em { font-style: normal; color: var(--c-warn); }

.cols { display: grid; grid-template-columns: 1.55fr 1fr; gap: 16px; align-items: start; }
.col-main, .col-side { display: flex; flex-direction: column; gap: 16px; }

.t-ico { color: var(--c-primary); }
.cont { display: flex; gap: 14px; cursor: pointer; padding: 4px; border-radius: 12px; transition: background .15s; }
.cont:hover { background: #fafbff; }
.cont-cover {
  width: 108px; height: 108px; border-radius: 12px; flex: none; position: relative;
  display: grid; place-items: center;
}
.cc-attr {
  position: absolute; top: 8px; left: 8px; font-size: 11px; color: #fff;
  background: rgba(0, 0, 0, .22); padding: 1px 7px; border-radius: 99px;
}
.cc-play {
  width: 38px; height: 38px; border-radius: 50%; background: rgba(255, 255, 255, .92);
  color: #4f46e5; display: grid; place-items: center; font-size: 13px; padding-left: 3px;
}
.cont-body { flex: 1; min-width: 0; }
.cont-title { font-size: 15px; font-weight: 700; }
.cont-desc {
  font-size: 12.5px; color: var(--c-text-sub); margin-top: 5px; line-height: 1.6;
  display: -webkit-box; -webkit-line-clamp: 2; -webkit-box-orient: vertical; overflow: hidden;
}
.cont-meta { display: flex; align-items: center; gap: 8px; font-size: 11.5px; color: #94a3b8; margin-top: 8px; flex-wrap: wrap; }
.cont-bar { margin-top: 10px; }

.hw-list { display: flex; flex-direction: column; }
.hw {
  display: flex; align-items: center; gap: 12px; padding: 11px 6px; border-radius: 10px;
  cursor: pointer; border-bottom: 1px solid #f4f6fa;
}
.hw:last-child { border-bottom: 0; }
.hw:hover { background: #fafbff; }
.hw-dot {
  width: 22px; height: 22px; border-radius: 50%; border: 1.5px solid #dbe2ee; flex: none;
  display: grid; place-items: center; color: #fff; font-size: 12px;
}
.hw-dot.done { background: var(--c-ok); border-color: var(--c-ok); }
.hw-main { flex: 1; min-width: 0; }
.hw-t { font-size: 13.5px; font-weight: 600; }
.hw-s { font-size: 11.5px; color: #94a3b8; margin-top: 2px; }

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

.tip-card {
  border-radius: 14px; padding: 16px; background: linear-gradient(135deg, #fffbeb, #fef3c7);
  border: 1px solid #fde68a;
}
.tip-ico { font-size: 20px; }
.tip-t { font-size: 13px; font-weight: 700; margin-top: 6px; color: #92400e; }
.tip-d { font-size: 12px; line-height: 1.75; color: #a16207; margin-top: 5px; }
</style>
