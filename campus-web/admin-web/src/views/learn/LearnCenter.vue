<script setup lang="ts">
import { computed, onMounted, ref, watch } from 'vue'
import { useRoute, useRouter } from 'vue-router'
import { ElMessage } from 'element-plus'
import {
  learnCenter, createGoal, doneGoal, deleteGoal,
  type CenterResp, type LearnTask
} from '@/api/learnCenter'
import TaskCard from '@/components/learn/TaskCard.vue'
import HomeworkCenterPanel from '@/components/learn/HomeworkCenterPanel.vue'

const route = useRoute()
const router = useRouter()

const loading = ref(true)
const data = ref<CenterResp | null>(null)
const keyword = ref('')
const type = ref('ALL')

const tab = computed<'TODO' | 'DOING' | 'DONE' | 'HOMEWORK'>(() => {
  const t = String(route.query.tab || 'TODO').toUpperCase()
  if (t === 'DOING' || t === 'DONE' || t === 'HOMEWORK') return t
  return 'TODO'
})
/** 作业 tab：页面切换为作业中心视图 */
const isHw = computed(() => tab.value === 'HOMEWORK')
/** 任务卡只接受三态，作业 tab 下不渲染任务卡 */
const taskTab = computed<'TODO' | 'DOING' | 'DONE'>(() => (tab.value === 'HOMEWORK' ? 'TODO' : tab.value))

/** 当前 tab 下要渲染的任务列表（并做前端类型过滤兜底） */
const list = computed<LearnTask[]>(() => {
  if (!data.value || isHw.value) return []
  const arr = tab.value === 'TODO' ? data.value.todo
    : tab.value === 'DOING' ? data.value.doing : data.value.done
  return arr
})

const TABS = computed(() => [
  { key: 'TODO', label: '应学任务', sub: '还没开始', icon: 'Flag', color: '#4f46e5', bg: '#eef2ff',
    count: data.value?.counts?.todo ?? 0 },
  { key: 'DOING', label: '在学任务', sub: '进行中', icon: 'Loading', color: '#ea580c', bg: '#fff7ed',
    count: data.value?.counts?.doing ?? 0 },
  { key: 'DONE', label: '已学任务', sub: '已完成', icon: 'CircleCheck', color: '#059669', bg: '#ecfdf5',
    count: data.value?.counts?.done ?? 0 },
  { key: 'HOMEWORK', label: '作业中心', sub: '练习 / 案例 / 实践', icon: 'EditPen', color: '#db2777', bg: '#fdf2f8',
    count: data.value?.typeCounts?.HOMEWORK?.todo ?? 0 }
])

const TYPES = [
  { key: 'ALL', label: '全部' },
  { key: 'CHAPTER', label: '教材章节' },
  { key: 'HOMEWORK', label: '课后作业' },
  { key: 'SESSION', label: '课程回放' },
  { key: 'GOAL', label: '学习目标' }
]

async function load() {
  loading.value = true
  try {
    data.value = await learnCenter({
      tab: tab.value,
      keyword: keyword.value || undefined,
      type: type.value === 'ALL' ? undefined : type.value
    })
  } finally {
    loading.value = false
  }
}

function switchTab(k: string) {
  router.replace({ path: '/learn/center', query: { ...route.query, tab: k } })
}

let timer: number | undefined
watch([keyword, type], () => {
  window.clearTimeout(timer)
  timer = window.setTimeout(load, 280)
})
watch(() => route.query.tab, load)

// ---------------- 新建 / 完成目标 ----------------
const goalDlg = ref(false)
const goalForm = ref({ title: '', goalType: 'STUDY', targetMinutes: 30, targetDate: '', priority: 'MEDIUM' })

async function submitGoal() {
  if (!goalForm.value.title.trim()) return ElMessage.warning('请填写目标标题')
  await createGoal({
    title: goalForm.value.title.trim(),
    goalType: goalForm.value.goalType,
    targetMinutes: Number(goalForm.value.targetMinutes) || 0,
    targetDate: goalForm.value.targetDate || null,
    priority: goalForm.value.priority
  })
  ElMessage.success('目标已创建，已加入应学任务')
  goalDlg.value = false
  goalForm.value = { title: '', goalType: 'STUDY', targetMinutes: 30, targetDate: '', priority: 'MEDIUM' }
  load()
}

async function finishGoal(t: LearnTask) {
  const r = await doneGoal(t.bizId)
  ElMessage.success(`目标已完成，积分 +${r.points}`)
  load()
}

async function removeGoal(t: LearnTask) {
  await deleteGoal(t.bizId)
  ElMessage.success('已删除')
  load()
}

/** 应学任务的「快速完成」仅对目标开放（章节/作业需进详情页） */
function canQuickDone(t: LearnTask) {
  return t.taskType === 'GOAL'
}

onMounted(load)
</script>

<template>
  <div class="lc">
    <!-- 三个状态 tab -->
    <section class="tabs">
      <button v-for="t in TABS" :key="t.key" class="tab" :class="{ on: tab === t.key }" @click="switchTab(t.key)">
        <span class="tab-ico" :style="{ background: t.bg, color: t.color }">
          <el-icon :size="17"><component :is="t.icon" /></el-icon>
        </span>
        <span class="tab-txt">
          <b>{{ t.label }}</b>
          <em>{{ t.sub }}</em>
        </span>
        <span class="tab-num" :style="{ color: t.color, background: t.bg }">{{ t.count }}</span>
      </button>
    </section>

    <!-- 作业中心（学习中心第四个 tab，与应/在/已学任务并列） -->
    <HomeworkCenterPanel v-if="isHw" />

    <!-- 工具条 -->
    <section v-if="!isHw" class="bar">
      <div class="bar-left">
        <el-input v-model="keyword" placeholder="搜索任务 / 教材 / 章节" clearable style="width: 230px">
          <template #prefix><el-icon><Search /></el-icon></template>
        </el-input>
        <div class="type-chips">
          <button v-for="t in TYPES" :key="t.key" class="chip" :class="{ on: type === t.key }"
                  @click="type = t.key">
            {{ t.label }}
            <template v-if="t.key !== 'ALL' && data?.typeCounts">
              <em v-if="tab === 'TODO'"> {{ data.typeCounts[t.key]?.todo ?? 0 }}</em>
              <em v-else-if="tab === 'DOING'"> {{ data.typeCounts[t.key]?.doing ?? 0 }}</em>
              <em v-else> {{ data.typeCounts[t.key]?.done ?? 0 }}</em>
            </template>
          </button>
        </div>
      </div>
      <div class="bar-right">
        <button class="btn-ghost" @click="router.push('/learn/courses')">
          <el-icon><Reading /></el-icon> 全部课程
        </button>
        <button class="btn-primary" @click="goalDlg = true">
          <el-icon><Plus /></el-icon> 新建学习目标
        </button>
      </div>
    </section>

    <!-- 进度提示条 -->
    <div v-if="data && !isHw" class="hintline">
      <template v-if="tab === 'TODO'">
        <el-icon color="#4f46e5"><InfoFilled /></el-icon>
        共 <b>{{ data.counts.todo }}</b> 项待开始，其中
        <b>{{ data.typeCounts.CHAPTER?.todo ?? 0 }}</b> 个章节、<b>{{ data.typeCounts.HOMEWORK?.todo ?? 0 }}</b> 份作业。
        建议先从带「今天截止」标记的任务开始。
      </template>
      <template v-else-if="tab === 'DOING'">
        <el-icon color="#ea580c"><Loading /></el-icon>
        <b>{{ data.counts.doing }}</b> 项正在进行，学完记得回到详情页点「标记完成」，进度才会累计。
      </template>
      <template v-else>
        <el-icon color="#059669"><CircleCheckFilled /></el-icon>
        已完成 <b>{{ data.counts.done }}</b> 项，本周完成 <b>{{ data.weekDone }}</b> 个章节（目标 {{ data.weekGoal }}）。
      </template>
    </div>

    <!-- 任务列表 -->
    <div v-if="!isHw" v-loading="loading" class="list-wrap">
      <div v-if="list.length" class="list">
        <div v-for="t in list" :key="t.taskType + '-' + t.bizId" class="row">
          <TaskCard :task="t" :tab="taskTab" class="row-card" />
          <div v-if="canQuickDone(t)" class="row-extra">
            <el-tooltip content="标记完成 +3 积分" placement="top">
              <button class="mini-btn ok" @click="finishGoal(t)">
                <el-icon><Select /></el-icon>
              </button>
            </el-tooltip>
            <el-tooltip content="删除该目标" placement="top">
              <button class="mini-btn del" @click="removeGoal(t)">
                <el-icon><Delete /></el-icon>
              </button>
            </el-tooltip>
          </div>
        </div>
      </div>

      <div v-else-if="!loading" class="empty">
        <div class="empty-ico">
          <el-icon :size="30"><component :is="tab === 'DONE' ? 'Trophy' : 'Coffee'" /></el-icon>
        </div>
        <div class="empty-t">
          {{ keyword ? '没有匹配的任务' : tab === 'TODO' ? '太棒了，没有待开始的任务' : tab === 'DOING' ? '暂无进行中的任务' : '还没有完成的任务' }}
        </div>
        <div class="empty-d">
          {{ keyword ? '换个关键词试试' : tab === 'TODO' ? '去「全部课程」挑一本喜欢的教材开始吧' : '学完章节后回来这里就能看到记录' }}
        </div>
        <button v-if="!keyword && tab === 'TODO'" class="btn-primary" @click="router.push('/learn/courses')">
          去挑课程
        </button>
      </div>
    </div>

    <!-- 新建目标弹窗 -->
    <el-dialog v-model="goalDlg" title="新建学习目标" width="480">
      <el-form label-width="90px">
        <el-form-item label="目标" required>
          <el-input v-model="goalForm.title" placeholder="例如：本周学完 OKR 第 1-2 章" maxlength="60" show-word-limit />
        </el-form-item>
        <el-form-item label="类型">
          <el-radio-group v-model="goalForm.goalType">
            <el-radio-button label="STUDY">学习</el-radio-button>
            <el-radio-button label="EXAM">考试</el-radio-button>
            <el-radio-button label="PRACTICE">实践</el-radio-button>
          </el-radio-group>
        </el-form-item>
        <el-form-item label="每日/目标分钟">
          <el-input-number v-model="goalForm.targetMinutes" :min="0" :step="10" style="width: 150px" />
        </el-form-item>
        <el-form-item label="截止日期">
          <el-date-picker v-model="goalForm.targetDate" type="date" value-format="YYYY-MM-DD"
                          placeholder="选择日期" style="width: 100%" />
        </el-form-item>
        <el-form-item label="优先级">
          <el-radio-group v-model="goalForm.priority">
            <el-radio-button label="HIGH">高</el-radio-button>
            <el-radio-button label="MEDIUM">中</el-radio-button>
            <el-radio-button label="LOW">低</el-radio-button>
          </el-radio-group>
        </el-form-item>
      </el-form>
      <template #footer>
        <el-button @click="goalDlg = false">取消</el-button>
        <el-button type="primary" @click="submitGoal">创建目标</el-button>
      </template>
    </el-dialog>
  </div>
</template>

<style scoped>
.lc { display: flex; flex-direction: column; gap: 14px; }

.tabs { display: grid; grid-template-columns: repeat(4, 1fr); gap: 12px; }
@media (max-width: 1280px) {
  .tabs { grid-template-columns: repeat(2, 1fr); }
}
@media (max-width: 640px) {
  .tabs { grid-template-columns: 1fr; }
}
.tab {
  display: flex; align-items: center; gap: 12px; padding: 15px 16px; background: #fff;
  border: 1.5px solid var(--c-border); border-radius: 14px; cursor: pointer; transition: all .16s;
  text-align: left;
}
.tab:hover { border-color: #c7d2fe; }
.tab.on { border-color: var(--c-primary); box-shadow: 0 10px 26px -18px rgba(79, 70, 229, .8); }
.tab-ico { width: 36px; height: 36px; border-radius: 11px; display: grid; place-items: center; flex: none; }
.tab-txt { flex: 1; display: flex; flex-direction: column; gap: 2px; }
.tab-txt b { font-size: 14px; color: #0f172a; }
.tab-txt em { font-style: normal; font-size: 11.5px; color: #94a3b8; }
.tab-num { font-size: 20px; font-weight: 700; padding: 2px 10px; border-radius: 9px; min-width: 44px; text-align: center; }

.bar { display: flex; align-items: center; justify-content: space-between; gap: 12px; flex-wrap: wrap; }
.bar-left { display: flex; align-items: center; gap: 10px; flex-wrap: wrap; }
.bar-right { display: flex; align-items: center; gap: 8px; }
.type-chips { display: flex; gap: 6px; }
.chip {
  height: 30px; padding: 0 11px; border-radius: 99px; border: 1px solid var(--c-border);
  background: #fff; font-size: 12.5px; color: #64748b; cursor: pointer; transition: all .14s;
}
.chip em { font-style: normal; color: #94a3b8; font-size: 11px; }
.chip:hover { border-color: #c7d2fe; color: var(--c-primary); }
.chip.on { background: #eef2ff; border-color: #c7d2fe; color: var(--c-primary); font-weight: 600; }
.chip.on em { color: var(--c-primary); }

.hintline {
  display: flex; align-items: center; gap: 6px; font-size: 12.5px; color: #64748b;
  background: #fff; border: 1px solid var(--c-border); border-radius: 10px; padding: 9px 14px;
}
.hintline b { color: var(--c-primary); }

.list-wrap { min-height: 220px; }
.list { display: flex; flex-direction: column; gap: 10px; }
.row { display: flex; align-items: stretch; gap: 8px; }
.row-card { flex: 1; min-width: 0; }
.row-extra { display: flex; flex-direction: column; gap: 6px; justify-content: center; }
.mini-btn {
  width: 34px; height: 34px; border-radius: 10px; border: 1px solid var(--c-border); background: #fff;
  cursor: pointer; display: grid; place-items: center; color: #94a3b8; transition: all .14s;
}
.mini-btn.ok:hover { color: #059669; border-color: #a7f3d0; background: #ecfdf5; }
.mini-btn.del:hover { color: #ef4444; border-color: #fecaca; background: #fef2f2; }

.empty { padding: 56px 0; display: flex; flex-direction: column; align-items: center; gap: 8px; }
.empty-ico {
  width: 62px; height: 62px; border-radius: 20px; background: linear-gradient(135deg, #eef2ff, #ecfeff);
  color: #6366f1; display: grid; place-items: center; margin-bottom: 4px;
}
.empty-t { font-size: 14.5px; font-weight: 600; }
.empty-d { font-size: 12.5px; color: #94a3b8; margin-bottom: 6px; }
</style>
