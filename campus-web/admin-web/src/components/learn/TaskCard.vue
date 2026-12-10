<script setup lang="ts">
import { computed } from 'vue'
import { useRouter } from 'vue-router'
import type { LearnTask } from '@/api/learnCenter'

const props = defineProps<{ task: LearnTask; tab: 'TODO' | 'DOING' | 'DONE' }>()
const router = useRouter()

const ATTR_META: Record<string, { label: string; grad: string }> = {
  dao: { label: '道', grad: 'linear-gradient(135deg,#7c3aed,#a78bfa)' },
  fa: { label: '法', grad: 'linear-gradient(135deg,var(--c-primary),#60a5fa)' },
  shu: { label: '术', grad: 'linear-gradient(135deg,#0891b2,#22d3ee)' },
  qi: { label: '器', grad: 'linear-gradient(135deg,#059669,#34d399)' },
  shi: { label: '势', grad: 'linear-gradient(135deg,#ea580c,#fb923c)' },
  xin: { label: '心', grad: 'linear-gradient(135deg,#db2777,#f472b6)' }
}

const META: Record<string, { tag: string; color: string; bg: string; icon: string }> = {
  CHAPTER: { tag: '教材章节', color: '#4f46e5', bg: '#eef2ff', icon: 'Reading' },
  HOMEWORK: { tag: '课后作业', color: '#ea580c', bg: '#fff7ed', icon: 'EditPen' },
  SESSION: { tag: '课程回放', color: '#0891b2', bg: '#ecfeff', icon: 'VideoPlay' },
  GOAL: { tag: '学习目标', color: '#059669', bg: '#ecfdf5', icon: 'Aim' }
}

const meta = computed(() => META[props.task.taskType] || META.CHAPTER)
const attr = computed(() => ATTR_META[props.task.mainAttr || ''] || null)
const leftDays = computed(() => {
  const dl = props.task.deadline
  if (!dl) return null
  const d = new Date(dl.replace(/-/g, '/').replace('T', ' '))
  if (Number.isNaN(d.getTime())) return null
  const diff = Math.ceil((d.getTime() - Date.now()) / 86400000)
  return diff
})
const dlState = computed(() => {
  const d = leftDays.value
  if (d === null) return ''
  if (d < 0) return 'over'
  if (d === 0) return 'today'
  if (d <= 2) return 'soon'
  return ''
})
const dlText = computed(() => {
  const d = leftDays.value
  if (d === null) return ''
  if (d < 0) return `已逾期 ${-d} 天`
  if (d === 0) return '今天截止'
  return `还剩 ${d} 天`
})

function go() {
  if (props.task.actionUrl) router.push(props.task.actionUrl)
}
</script>

<template>
  <div class="task" :class="[tab.toLowerCase(), { urgent: dlState === 'today' || dlState === 'soon' }]">
    <div class="tk-cover" :style="{ background: attr ? attr.grad : 'linear-gradient(135deg,#4f46e5,#06b6d4)' }">
      <span v-if="attr" class="tk-attr">{{ attr.label }}</span>
      <el-icon :size="20"><component :is="meta.icon" /></el-icon>
    </div>

    <div class="tk-body">
      <div class="tk-top">
        <span class="tk-type" :style="{ color: meta.color, background: meta.bg }">{{ meta.tag }}</span>
        <span v-if="task.expired" class="tk-expired">已截止</span>
        <span v-if="dlText" class="tk-dl" :class="dlState">{{ dlText }}</span>
      </div>

      <div class="tk-title">{{ task.title }}</div>
      <div class="tk-sub">
        <template v-if="task.taskType === 'CHAPTER'">
          {{ task.bookTitle }} · 第 {{ task.chapterIndex }} / {{ task.chapterCount }} 章
          <template v-if="task.duration"> · {{ task.duration }} 分钟</template>
        </template>
        <template v-else-if="task.taskType === 'HOMEWORK'">
          {{ task.sessionTitle || task.chapterTitle || task.bookTitle || '课后练习' }}
        </template>
        <template v-else-if="task.taskType === 'SESSION'">
          {{ task.className }} · {{ (task.startTime || '').slice(5, 16).replace('T', ' ') }}
        </template>
        <template v-else>
          {{ task.bookTitle || '自定义目标' }}
          <template v-if="task.targetMinutes"> · 目标 {{ task.targetMinutes }} 分钟</template>
        </template>
      </div>

      <div v-if="tab === 'DOING'" class="tk-prog">
        <el-progress :percentage="task.progress" :stroke-width="6" :show-text="false" />
        <span class="tk-pct">{{ task.progress }}%</span>
      </div>
    </div>

    <div class="tk-right">
      <div v-if="tab === 'DONE'" class="tk-score">
        <template v-if="task.score != null">
          <b>{{ task.score }}</b><span>分</span>
        </template>
        <template v-else>
          <el-icon :size="20" color="#10b981"><CircleCheckFilled /></el-icon>
        </template>
      </div>
      <button class="tk-btn" :class="tab.toLowerCase()" :disabled="task.expired && task.taskType === 'HOMEWORK'"
              @click="go">
        {{ task.actionText || '去完成' }}
        <el-icon v-if="tab !== 'DONE'"><Right /></el-icon>
      </button>
    </div>
  </div>
</template>

<style scoped>
.task {
  display: flex; align-items: center; gap: 14px; padding: 14px 16px;
  background: #fff; border: 1px solid var(--c-border); border-radius: 14px;
  transition: all .16s;
}
.task:hover { border-color: #c7d2fe; box-shadow: 0 8px 22px -16px rgba(79, 70, 229, .55); transform: translateY(-1px); }
.task.urgent { border-color: #fde68a; background: linear-gradient(100deg, #fffdf7, #fff); }
.task.done { opacity: .92; }

.tk-cover {
  width: 46px; height: 46px; border-radius: 12px; flex: none; position: relative;
  display: grid; place-items: center; color: #fff;
}
.tk-attr {
  position: absolute; top: -5px; right: -5px; width: 18px; height: 18px; border-radius: 6px;
  background: #fff; color: #4f46e5; font-size: 10.5px; font-weight: 700;
  display: grid; place-items: center; box-shadow: 0 2px 6px rgba(15, 23, 42, .14);
}

.tk-body { flex: 1; min-width: 0; }
.tk-top { display: flex; align-items: center; gap: 8px; }
.tk-type { font-size: 11px; padding: 1.5px 7px; border-radius: 6px; font-weight: 600; }
.tk-expired { font-size: 11px; color: #ef4444; background: #fef2f2; padding: 1.5px 7px; border-radius: 6px; }
.tk-dl { font-size: 11px; color: #94a3b8; margin-left: auto; }
.tk-dl.today { color: #ea580c; font-weight: 600; }
.tk-dl.soon { color: #d97706; }
.tk-dl.over { color: #ef4444; }

.tk-title {
  font-size: 14px; font-weight: 600; margin-top: 5px; color: #0f172a;
  overflow: hidden; text-overflow: ellipsis; white-space: nowrap;
}
.tk-sub {
  font-size: 12px; color: var(--c-text-sub); margin-top: 3px;
  overflow: hidden; text-overflow: ellipsis; white-space: nowrap;
}
.tk-prog { display: flex; align-items: center; gap: 8px; margin-top: 8px; }
.tk-prog :deep(.el-progress) { flex: 1; }
.tk-pct { font-size: 11.5px; color: var(--c-primary); font-weight: 600; flex: none; }

.tk-right { display: flex; align-items: center; gap: 12px; flex: none; }
.tk-score { display: flex; align-items: baseline; gap: 1px; color: #059669; }
.tk-score b { font-size: 19px; }
.tk-score span { font-size: 11px; }

.tk-btn {
  height: 32px; padding: 0 14px; border-radius: 9px; cursor: pointer; font-size: 12.5px;
  display: inline-flex; align-items: center; gap: 4px; transition: all .15s; border: 1px solid transparent;
}
.tk-btn.todo { background: linear-gradient(120deg, #4f46e5, #7c3aed); color: #fff; font-weight: 600; }
.tk-btn.todo:hover { filter: brightness(1.08); }
.tk-btn.doing { background: #eef2ff; color: #4f46e5; font-weight: 600; border-color: #c7d2fe; }
.tk-btn.doing:hover { background: #e0e7ff; }
.tk-btn.done { background: #fff; color: #64748b; border-color: var(--c-border); }
.tk-btn.done:hover { border-color: #c7d2fe; color: #4f46e5; }
.tk-btn:disabled { opacity: .5; cursor: not-allowed; }
</style>
