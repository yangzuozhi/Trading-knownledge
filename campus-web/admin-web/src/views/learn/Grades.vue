<script setup lang="ts">
import { computed, onMounted, ref } from 'vue'
import { useRouter } from 'vue-router'
import { myGrades, type GradesResp } from '@/api/learn'

const router = useRouter()
const loading = ref(true)
const g = ref<GradesResp | null>(null)

const levelOf = (s?: number | null) => {
  if (s == null) return { label: '未评', cls: 'na' }
  if (s >= 85) return { label: '优秀', cls: 'a' }
  if (s >= 68) return { label: '良好', cls: 'b' }
  if (s >= 60) return { label: '及格', cls: 'c' }
  return { label: '待提升', cls: 'd' }
}

const bars = computed(() => {
  const list = g.value?.homeworks || []
  return list.slice(0, 8).map((h) => ({
    title: h.title,
    score: h.myScore ?? 0
  }))
})

async function load() {
  loading.value = true
  try { g.value = await myGrades() } finally { loading.value = false }
}
onMounted(load)
</script>

<template>
  <div v-loading="loading" class="grades">
    <!-- 概览 -->
    <section class="sum">
      <div class="sum-item">
        <div class="s-val">{{ g?.avgScore ?? 0 }}<span>分</span></div>
        <div class="s-lab">平均分</div>
      </div>
      <div class="divider" />
      <div class="sum-item">
        <div class="s-val">{{ g?.bestScore ?? 0 }}<span>分</span></div>
        <div class="s-lab">最高分</div>
      </div>
      <div class="divider" />
      <div class="sum-item">
        <div class="s-val">{{ g?.homeworkCount ?? 0 }}<span>份</span></div>
        <div class="s-lab">已完成作业</div>
      </div>
      <div class="divider" />
      <div class="sum-item">
        <div class="s-val">{{ g?.points ?? 0 }}<span>分</span></div>
        <div class="s-lab">学习积分</div>
      </div>
      <div class="divider" />
      <div class="sum-item">
        <div class="s-val">{{ g?.rank ? '第 ' + g.rank : '—' }}<span v-if="g?.rank">名</span></div>
        <div class="s-lab">积分排名</div>
      </div>
    </section>

    <div class="cols">
      <!-- 作业成绩明细 -->
      <section class="card">
        <h3 class="card-title"><el-icon><Document /></el-icon> 作业成绩</h3>
        <div v-if="g?.homeworks?.length" class="table">
          <div class="tr th">
            <span class="c1">作业</span>
            <span class="c2">提交时间</span>
            <span class="c3">得分</span>
            <span class="c4">等级</span>
            <span class="c5" />
          </div>
          <div v-for="h in g.homeworks" :key="h.id" class="tr" @click="router.push(`/learn/homeworks/${h.id}`)">
            <span class="c1">
              <b>{{ h.title }}</b>
              <em>{{ h.sessionTitle || h.chapterTitle || '课后作业' }}</em>
            </span>
            <span class="c2">{{ (h.submitTime || '').replace('T', ' ').slice(5, 16) || '—' }}</span>
            <span class="c3">
              <b :class="levelOf(h.myScore).cls">{{ h.myScore ?? '—' }}</b>
            </span>
            <span class="c4">
              <el-tag size="small" effect="light"
                      :type="levelOf(h.myScore).cls === 'a' ? 'success' : levelOf(h.myScore).cls === 'b' ? 'primary' : levelOf(h.myScore).cls === 'c' ? 'warning' : 'danger'">
                {{ levelOf(h.myScore).label }}
              </el-tag>
            </span>
            <span class="c5"><el-icon><ArrowRight /></el-icon></span>
          </div>
        </div>
        <el-empty v-else description="还没有作业成绩，先去完成一份作业吧" :image-size="80">
          <el-button type="primary" size="small" @click="router.push('/learn/center?tab=HOMEWORK')">去作业中心</el-button>
        </el-empty>
      </section>

      <!-- 分数分布 -->
      <aside class="side">
        <section class="card">
          <h3 class="card-title"><el-icon><Histogram /></el-icon> 各次得分</h3>
          <div v-if="bars.length" class="chart">
            <div v-for="(b, i) in bars" :key="i" class="bar-row">
              <div class="br-title">{{ b.title }}</div>
              <div class="br-track">
                <div class="br-fill" :class="levelOf(b.score).cls" :style="{ width: b.score + '%' }" />
              </div>
              <div class="br-score">{{ b.score }}</div>
            </div>
          </div>
          <el-empty v-else description="暂无数据" :image-size="60" />
          <div class="legend">
            <span><i class="a" />85+ 优秀</span>
            <span><i class="b" />68-84 良好</span>
            <span><i class="c" />60-67 及格</span>
          </div>
        </section>

        <section class="card hint">
          <div class="h-t">成绩怎么来的？</div>
          <div class="h-d">
            提交后 AI 按「要点覆盖 45% + 论述充分度 30% + 结构清晰度 15% + 案例证据 10%」打分，
            老师复核后以老师分数为准。想提分：多写具体做法与数据依据。
          </div>
        </section>
      </aside>
    </div>
  </div>
</template>

<style scoped>
.grades { display: flex; flex-direction: column; gap: 16px; }

.sum {
  display: flex; align-items: center; padding: 20px 24px; border-radius: 18px; color: #fff;
  background: linear-gradient(115deg, #312e81, #4f46e5 55%, #0e7490);
}
.sum-item { flex: 1; text-align: center; }
.s-val { font-size: 26px; font-weight: 800; line-height: 1.1; }
.s-val span { font-size: 12px; font-weight: 500; margin-left: 2px; opacity: .8; }
.s-lab { font-size: 11.5px; color: rgba(255, 255, 255, .78); margin-top: 5px; }
.divider { width: 1px; height: 34px; background: rgba(255, 255, 255, .22); }

.cols { display: grid; grid-template-columns: 1fr 340px; gap: 16px; align-items: start; }
.side { display: flex; flex-direction: column; gap: 14px; }

.table { display: flex; flex-direction: column; }
.tr {
  display: grid; grid-template-columns: 1fr 110px 70px 84px 24px; align-items: center; gap: 10px;
  padding: 11px 6px; border-bottom: 1px solid #f4f6fa; cursor: pointer; border-radius: 8px;
}
.tr:not(.th):hover { background: #fafbff; }
.tr.th { font-size: 11.5px; color: #94a3b8; cursor: default; border-bottom: 1px solid var(--c-border); }
.c1 { min-width: 0; }
.c1 b { display: block; font-size: 13px; font-weight: 600; overflow: hidden; text-overflow: ellipsis; white-space: nowrap; }
.c1 em { display: block; font-style: normal; font-size: 11px; color: #94a3b8; margin-top: 2px; }
.c2 { font-size: 11.5px; color: #94a3b8; }
.c3 b { font-size: 17px; font-weight: 800; color: #ef4444; }
.c3 b.a { color: #10b981; }
.c3 b.b { color: #4f46e5; }
.c3 b.c { color: #f59e0b; }
.c5 { color: #cbd5e1; }

.chart { display: flex; flex-direction: column; gap: 11px; }
.bar-row { display: grid; grid-template-columns: 96px 1fr 30px; align-items: center; gap: 8px; }
.br-title { font-size: 11.5px; color: #475569; overflow: hidden; text-overflow: ellipsis; white-space: nowrap; }
.br-track { height: 8px; background: #f1f5f9; border-radius: 99px; overflow: hidden; }
.br-fill { height: 100%; border-radius: 99px; background: #ef4444; transition: width .4s; }
.br-fill.a { background: linear-gradient(90deg, #34d399, #10b981); }
.br-fill.b { background: linear-gradient(90deg, #818cf8, #4f46e5); }
.br-fill.c { background: linear-gradient(90deg, #fbbf24, #f59e0b); }
.br-score { font-size: 11.5px; color: #64748b; text-align: right; }
.legend { display: flex; gap: 12px; margin-top: 14px; font-size: 10.5px; color: #94a3b8; flex-wrap: wrap; }
.legend i { display: inline-block; width: 8px; height: 8px; border-radius: 2px; margin-right: 4px; }
.legend i.a { background: #10b981; }
.legend i.b { background: #4f46e5; }
.legend i.c { background: #f59e0b; }

.hint { background: linear-gradient(135deg, #f8faff, #f0fdfa); border-color: #e0e7ff; }
.h-t { font-size: 12.5px; font-weight: 700; color: #4338ca; }
.h-d { font-size: 11.8px; color: #475569; line-height: 1.8; margin-top: 6px; }
</style>
