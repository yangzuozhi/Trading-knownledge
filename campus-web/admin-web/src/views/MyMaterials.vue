<script setup lang="ts">
import { onMounted, reactive, ref } from 'vue'
import { mineMaterials, type RawMaterial } from '@/api/material'
import MaterialViewer from '@/components/MaterialViewer.vue'
import { AUDIT_LABELS, FILE_TYPE_LABELS, formatSize } from '@/utils/format'

const loading = ref(false)
const rows = ref<RawMaterial[]>([])
const total = ref(0)
const query = reactive({ page: 1, size: 10, auditStatus: '' })

const viewerVisible = ref(false)
const viewingId = ref<number | undefined>(undefined)
function browse(row: RawMaterial) {
  viewingId.value = row.id
  viewerVisible.value = true
}

const STATUS_OPTIONS = Object.entries(AUDIT_LABELS).map(([value, label]) => ({ value, label }))
const tagType = (s: string) =>
  ({ PENDING: 'info', AUDITING: 'warning', PASSED: 'success', REJECTED: 'danger' }[s] ?? 'info') as
    'info' | 'warning' | 'success' | 'danger'

async function load() {
  loading.value = true
  try {
    const res = await mineMaterials({
      page: query.page, size: query.size, auditStatus: query.auditStatus || undefined
    })
    rows.value = res.records
    total.value = res.total
  } finally {
    loading.value = false
  }
}

onMounted(load)
</script>

<template>
  <div class="page-card">
    <div class="page-header">
      <PageBack />
      <div class="ph-main">
        <h3 class="page-title">我的上传</h3>
        <p class="page-desc">查看自己上传素材的审核进度；被驳回的可补充后重新提交</p>
      </div>
      <el-button type="primary" :icon="'UploadFilled'" @click="$router.push('/materials')">
        继续上传
      </el-button>
    </div>

    <div class="toolbar">
      <el-select v-model="query.auditStatus" placeholder="全部状态" clearable style="width: 160px" @change="load">
        <el-option v-for="s in STATUS_OPTIONS" :key="s.value" :label="s.label" :value="s.value" />
      </el-select>
      <el-button @click="load">刷新</el-button>
    </div>

    <el-table v-loading="loading" :data="rows" border stripe>
      <el-table-column prop="id" label="ID" width="80" />
      <el-table-column prop="title" label="素材标题" min-width="220" show-overflow-tooltip>
        <template #default="{ row }">
          <span class="mlink" @click="browse(row)">{{ row.title }}</span>
        </template>
      </el-table-column>
      <el-table-column label="类型" width="90">
        <template #default="{ row }">{{ FILE_TYPE_LABELS[row.fileType] ?? row.fileType }}</template>
      </el-table-column>
      <el-table-column label="大小" width="110">
        <template #default="{ row }">{{ formatSize(row.fileSize) }}</template>
      </el-table-column>
      <el-table-column prop="remark" label="备注" min-width="180" show-overflow-tooltip />
      <el-table-column label="审核状态" width="110">
        <template #default="{ row }">
          <el-tag :type="tagType(row.auditStatus)" size="small">
            {{ AUDIT_LABELS[row.auditStatus] ?? row.auditStatus }}
          </el-tag>
        </template>
      </el-table-column>
      <el-table-column label="操作" width="100" fixed="right">
        <template #default="{ row }">
          <el-button link type="primary" size="small" :icon="'View'" @click="browse(row)">浏览</el-button>
        </template>
      </el-table-column>
    </el-table>

    <el-pagination
      v-model:current-page="query.page" v-model:page-size="query.size" :total="total"
      :page-sizes="[10, 20, 50]" layout="total, sizes, prev, pager, next"
      style="margin-top: 16px; justify-content: flex-end" @change="load"
    />

    <MaterialViewer v-model="viewerVisible" :material-id="viewingId" />
  </div>
</template>

<style scoped>
.mlink { cursor: pointer; }
.mlink:hover { color: #0f766e; text-decoration: underline; }
</style>
