<script setup lang="ts">
import { computed, onMounted, reactive, ref } from 'vue'
import { ElMessage } from 'element-plus'
import { confirmAgentTask, createAgentTask, listAgentTasks, rejectAgentTask, type ProcessTask } from '@/api/agent'

const loading = ref(false)
const rows = ref<ProcessTask[]>([])
const filterType = ref('')

const TYPE_LABELS: Record<string, string> = {
  dedup: '查重', tag: '打标', split: '拆条', convert: '格式转换'
}
const TYPES = Object.entries(TYPE_LABELS).map(([value, label]) => ({ value, label }))

async function load() {
  loading.value = true
  try {
    rows.value = await listAgentTasks(filterType.value || undefined)
  } finally {
    loading.value = false
  }
}

function pretty(json: string | null) {
  if (!json) return '-'
  try { return JSON.stringify(JSON.parse(json), null, 2) } catch { return json }
}

const expandId = ref<number | null>(null)
function toggle(row: ProcessTask) { expandId.value = expandId.value === row.id ? null : row.id }

async function doConfirm(row: ProcessTask) {
  await confirmAgentTask(row.id)
  ElMessage.success('建议已采纳')
  load()
}
async function doReject(row: ProcessTask) {
  await rejectAgentTask(row.id)
  ElMessage.success('建议已驳回')
  load()
}

/* 手动触发建议任务 */
const trigger = reactive({ materialId: undefined as number | undefined, taskType: 'tag' })
const triggering = ref(false)
async function doTrigger() {
  if (!trigger.materialId) { ElMessage.warning('请输入素材 ID'); return }
  triggering.value = true
  try {
    await createAgentTask(trigger.materialId, trigger.taskType)
    ElMessage.success('已提交智能体，建议产出后将出现在待确认列表')
    filterType.value = ''
    load()
  } finally {
    triggering.value = false
  }
}

const isEmpty = computed(() => !loading.value && rows.value.length === 0)
onMounted(load)
</script>

<template>
  <div class="page-card">
    <div class="page-header">
      <PageBack />
      <div class="ph-main">
        <h3 class="page-title">智能体建议</h3>
        <p class="page-desc">
          智能体只产出「建议」，必须经教研人工确认后才生效（PRD 人机协同原则）
        </p>
      </div>
      <el-button :icon="'Refresh'" @click="load">刷新</el-button>
    </div>

    <el-alert type="info" :closable="false" show-icon style="margin-bottom: 16px"
              title="确认后建议结果将作为教材标签/拆条依据；驳回会保留留痕，便于后续优化提示词" />

    <div class="toolbar">
      <el-input-number v-model="trigger.materialId" :min="1" placeholder="素材 ID"
                       controls-position="right" style="width: 150px" />
      <el-select v-model="trigger.taskType" style="width: 150px">
        <el-option v-for="t in TYPES" :key="t.value" :label="t.label" :value="t.value" />
      </el-select>
      <el-button type="primary" :loading="triggering" :icon="'MagicStick'" @click="doTrigger">
        触发建议任务
      </el-button>
      <el-select v-model="filterType" placeholder="全部类型" clearable style="width: 150px"
                 @change="load">
        <el-option v-for="t in TYPES" :key="t.value" :label="t.label" :value="t.value" />
      </el-select>
    </div>

    <el-table v-loading="loading" :data="rows" border stripe>
      <el-table-column type="expand">
        <template #default="{ row }">
          <div class="result-box">
            <pre>{{ pretty(row.resultJson) }}</pre>
          </div>
        </template>
      </el-table-column>
      <el-table-column prop="id" label="任务 ID" width="100" />
      <el-table-column prop="materialId" label="素材 ID" width="100" />
      <el-table-column label="任务类型" width="120">
        <template #default="{ row }">
          <el-tag size="small">{{ TYPE_LABELS[row.taskType] ?? row.taskType }}</el-tag>
        </template>
      </el-table-column>
      <el-table-column label="状态" width="130">
        <template #default="{ row }">
          <el-tag :type="row.status === 'WAIT_CONFIRM' ? 'warning' : 'success'" size="small">
            {{ row.status === 'WAIT_CONFIRM' ? '待确认' : row.status }}
          </el-tag>
        </template>
      </el-table-column>
      <el-table-column label="建议摘要" min-width="240" show-overflow-tooltip>
        <template #default="{ row }">{{ pretty(row.resultJson).replace(/\s+/g, ' ').slice(0, 120) }}</template>
      </el-table-column>
      <el-table-column label="操作" width="200" fixed="right">
        <template #default="{ row }">
          <el-button link type="primary" @click="toggle(row)">查看</el-button>
          <el-button link type="success" @click="doConfirm(row)">采纳</el-button>
          <el-button link type="danger" @click="doReject(row)">驳回</el-button>
        </template>
      </el-table-column>
    </el-table>

    <el-empty v-if="isEmpty" description="暂无待确认的智能体建议" />
  </div>
</template>

<style scoped>
.result-box { background: #0f172a; border-radius: 6px; padding: 12px 16px; margin: 0 16px 8px; }
.result-box pre { margin: 0; color: #a5f3fc; font-size: 12px; line-height: 1.7; overflow-x: auto; }
</style>
