<script setup lang="ts">
import { computed, onMounted, reactive, ref } from 'vue'
import { ElMessage, ElMessageBox } from 'element-plus'
import { auditHistory, auditQueue, claimAudit, passAudit, rejectAudit, type AuditLogItem } from '@/api/audit'
import MaterialViewer from '@/components/MaterialViewer.vue'
import { listMaterials, type RawMaterial } from '@/api/material'
import { AUDIT_LABELS, FILE_TYPE_LABELS, formatSize } from '@/utils/format'

const tab = ref<'queue' | 'auditing' | 'passed' | 'rejected'>('queue')
const TABS = [
  { key: 'queue', label: '待审核' },
  { key: 'auditing', label: '审核中' },
  { key: 'passed', label: '已通过' },
  { key: 'rejected', label: '已驳回' }
] as const

const loading = ref(false)
const rows = ref<RawMaterial[]>([])
const total = ref(0)
const query = reactive({ page: 1, size: 10 })

const statusOfTab = computed(() =>
  tab.value === 'queue' ? 'PENDING'
    : tab.value === 'auditing' ? 'AUDITING'
      : tab.value === 'passed' ? 'PASSED' : 'REJECTED')

async function load() {
  loading.value = true
  try {
    const res = await listMaterials({
      auditStatus: statusOfTab.value, page: query.page, size: query.size
    })
    rows.value = res.records
    total.value = res.total
  } finally {
    loading.value = false
  }
}

function onTabChange(name: string | number) {
  switchTab(name as typeof tab.value)
}

function switchTab(key: typeof tab.value) {
  tab.value = key
  query.page = 1
  load()
}

/** 当前行用于抽屉展示审核流水 */
const drawer = ref(false)
const viewerVisible = ref(false)
const current = ref<RawMaterial | null>(null)
const history = ref<AuditLogItem[]>([])
const ACTION_LABELS: Record<string, string> = {
  claim: '领取审核', pass: '审核通过', reject: '审核驳回', resubmit: '重新提交'
}
const dotType = (a: string) =>
  ({ claim: 'primary', pass: 'success', reject: 'danger', resubmit: 'warning' }[a] ?? 'info') as
    'primary' | 'success' | 'danger' | 'warning' | 'info'

async function openDetail(row: RawMaterial) {
  current.value = row
  drawer.value = true
  history.value = await auditHistory(row.id)
}

async function doClaim(row: RawMaterial) {
  await claimAudit(row.id)
  ElMessage.success('已领取，状态置为审核中')
  load()
}

async function doPass(row: RawMaterial) {
  const { value } = await ElMessageBox.prompt(
    '通过后该素材将自动生成教材草稿并进入教材库，可填写审核意见（可选）',
    '确认审核通过',
    { inputPlaceholder: '审核意见（可选）', confirmButtonText: '确认通过' }
  ).catch(() => ({ value: null as unknown as string }))
  if (value === null) return
  await passAudit(row.id)
  ElMessage.success('已通过审核')
  load()
  if (current.value?.id === row.id) history.value = await auditHistory(row.id)
}

async function doReject(row: RawMaterial) {
  const { value } = await ElMessageBox.prompt('请填写驳回理由，将精准通知上传人', '确认驳回', {
    inputPattern: /^.{2,}$/,
    inputErrorMessage: '驳回理由不少于 2 个字',
    confirmButtonText: '确认驳回'
  })
  await rejectAudit(row.id, value)
  ElMessage.success('已驳回')
  load()
  if (current.value?.id === row.id) history.value = await auditHistory(row.id)
}

const queueCount = ref(0)
async function loadQueueCount() {
  try {
    const list = await auditQueue(50)
    queueCount.value = list.length
  } catch { queueCount.value = 0 }
}

onMounted(() => { load(); loadQueueCount() })
</script>

<template>
  <div class="page-card">
    <div class="page-header">
      <PageBack />
      <div class="ph-main">
        <h3 class="page-title">审核工作台</h3>
        <p class="page-desc">
          审核状态机：待审核 → 领取 → 通过/驳回，每次流转全量留痕；当前待审 {{ queueCount }} 条
        </p>
      </div>
      <el-button :icon="'Refresh'" @click="() => { load(); loadQueueCount() }">刷新</el-button>
    </div>

    <el-tabs :model-value="tab" @tab-change="onTabChange">
      <el-tab-pane v-for="t in TABS" :key="t.key" :label="t.label" :name="t.key" />
    </el-tabs>

    <el-table v-loading="loading" :data="rows" border stripe @row-click="openDetail"
              style="cursor: pointer">
      <el-table-column prop="id" label="ID" width="80" />
      <el-table-column prop="title" label="素材标题" min-width="220" show-overflow-tooltip />
      <el-table-column prop="creatorName" label="上传人" width="110">
        <template #default="{ row }">{{ row.creatorName ?? row.creator }}</template>
      </el-table-column>
      <el-table-column label="类型" width="90">
        <template #default="{ row }">{{ FILE_TYPE_LABELS[row.fileType] ?? row.fileType }}</template>
      </el-table-column>
      <el-table-column label="大小" width="110">
        <template #default="{ row }">{{ formatSize(row.fileSize) }}</template>
      </el-table-column>
      <el-table-column label="状态" width="100">
        <template #default="{ row }">
          <el-tag size="small">{{ AUDIT_LABELS[row.auditStatus] ?? row.auditStatus }}</el-tag>
        </template>
      </el-table-column>
      <el-table-column label="操作" width="240" fixed="right">
        <template #default="{ row }">
          <el-button v-if="row.auditStatus === 'PENDING'" link type="primary"
                     @click.stop="doClaim(row)">领取</el-button>
          <template v-if="row.auditStatus === 'AUDITING'">
            <el-button link type="success" @click.stop="doPass(row)">通过</el-button>
            <el-button link type="danger" @click.stop="doReject(row)">驳回</el-button>
          </template>
          <el-button link @click.stop="openDetail(row)">详情</el-button>
        </template>
      </el-table-column>
    </el-table>

    <el-pagination
      v-model:current-page="query.page" v-model:page-size="query.size" :total="total"
      :page-sizes="[10, 20, 50]" layout="total, sizes, prev, pager, next"
      style="margin-top: 16px; justify-content: flex-end" @change="load"
    />

    <el-drawer v-model="drawer" :title="current?.title || '素材详情'" size="480px">
      <template v-if="current">
        <el-descriptions :column="1" border size="small">
          <el-descriptions-item label="素材 ID">{{ current.id }}</el-descriptions-item>
          <el-descriptions-item label="类型">
            {{ FILE_TYPE_LABELS[current.fileType] ?? current.fileType }}
          </el-descriptions-item>
          <el-descriptions-item label="大小">{{ formatSize(current.fileSize) }}</el-descriptions-item>
          <el-descriptions-item label="当前状态">
            <el-tag size="small">{{ AUDIT_LABELS[current.auditStatus] ?? current.auditStatus }}</el-tag>
          </el-descriptions-item>
          <el-descriptions-item label="备注">{{ current.remark || '-' }}</el-descriptions-item>
          <el-descriptions-item label="存储路径">{{ current.fileUrl }}</el-descriptions-item>
        </el-descriptions>

        <div style="margin: 20px 0 12px; font-weight: 600; font-size: 14px">审核流水</div>
        <el-timeline v-if="history.length">
          <el-timeline-item
            v-for="h in history" :key="h.id"
            :timestamp="h.create_time" :type="dotType(h.action)"
          >
            <div>{{ ACTION_LABELS[h.action] ?? h.action }} · 审核人 {{ h.auditor }}</div>
            <div v-if="h.reason" class="reason">理由：{{ h.reason }}</div>
          </el-timeline-item>
        </el-timeline>
        <el-empty v-else description="暂无审核记录" :image-size="60" />

        <div style="margin-top: 16px">
          <el-button type="primary" plain :icon="'View'" @click="viewerVisible = true">浏览原件</el-button>
        </div>
        <div v-if="current.auditStatus === 'PENDING'" style="margin-top: 16px">
          <el-button type="primary" @click="doClaim(current)">领取审核</el-button>
        </div>
        <div v-else-if="current.auditStatus === 'AUDITING'" style="margin-top: 16px">
          <el-button type="success" @click="doPass(current)">通过</el-button>
          <el-button type="danger" @click="doReject(current)">驳回</el-button>
        </div>
      </template>
    </el-drawer>

    <MaterialViewer v-model="viewerVisible" :material-id="current?.id" />
  </div>
</template>

<style scoped>
.reason { font-size: 12px; color: var(--c-text-sub); margin-top: 2px; }
</style>
