<script setup lang="ts">
import { onMounted, reactive, ref } from 'vue'
import { ElMessage, ElMessageBox } from 'element-plus'
import {
  createField, deleteField, listFields, updateField, type MemberFieldDef
} from '@/api/memberField'

const rows = ref<MemberFieldDef[]>([])
const loading = ref(false)

const TYPE_LABELS: Record<string, string> = {
  text: '单行文本', textarea: '多行文本', select: '下拉选择',
  number: '数字', date: '日期', image: '图片链接'
}
const TYPE_COLORS: Record<string, string> = {
  text: 'var(--c-primary)', textarea: '#0891b2', select: '#7c3aed',
  number: '#059669', date: '#ea580c', image: '#db2777'
}

async function load() {
  loading.value = true
  try {
    rows.value = await listFields()
  } finally {
    loading.value = false
  }
}

// ---------------- 新建 / 编辑 ----------------
const visible = ref(false)
const editing = ref<MemberFieldDef | null>(null)
const saving = ref(false)
const form = reactive({
  fieldKey: '', fieldName: '', fieldType: 'text' as MemberFieldDef['fieldType'],
  options: '', placeholder: '', required: 0, showRegister: 1, enabled: 1, sortNo: 0, remark: ''
})

function openCreate() {
  editing.value = null
  Object.assign(form, {
    fieldKey: '', fieldName: '', fieldType: 'text', options: '', placeholder: '',
    required: 0, showRegister: 1, enabled: 1, sortNo: (rows.value.length + 1) * 10, remark: ''
  })
  visible.value = true
}

function openEdit(row: MemberFieldDef) {
  editing.value = row
  Object.assign(form, {
    fieldKey: row.fieldKey, fieldName: row.fieldName, fieldType: row.fieldType,
    options: row.options || '', placeholder: row.placeholder || '',
    required: row.required ?? 0, showRegister: row.showRegister ?? 1,
    enabled: row.enabled ?? 1, sortNo: row.sortNo ?? 0, remark: row.remark || ''
  })
  visible.value = true
}

async function save() {
  if (!form.fieldName.trim()) return ElMessage.warning('请填写字段名')
  if (!editing.value && !form.fieldKey.trim()) return ElMessage.warning('请填写字段键')
  if (form.fieldType === 'select' && !form.options.trim())
    return ElMessage.warning('下拉字段必须填写选项（逗号分隔）')
  saving.value = true
  try {
    if (editing.value) {
      await updateField(editing.value.id!, {
        fieldName: form.fieldName, fieldType: form.fieldType, options: form.options || null,
        placeholder: form.placeholder || null, required: form.required,
        showRegister: form.showRegister, enabled: form.enabled, sortNo: form.sortNo,
        remark: form.remark || null
      } as any)
      ElMessage.success('字段已更新')
    } else {
      await createField({ ...form } as any)
      ElMessage.success(`字段「${form.fieldName}」已创建`)
    }
    visible.value = false
    await load()
  } finally {
    saving.value = false
  }
}

async function toggle(row: MemberFieldDef) {
  await updateField(row.id!, { enabled: row.enabled === 1 ? 0 : 1 })
  ElMessage.success(row.enabled === 1 ? '已停用（历史数据保留）' : '已启用')
  await load()
}

async function remove(row: MemberFieldDef) {
  if (row.system === 1) return ElMessage.warning('内置字段不可删除，可停用')
  await ElMessageBox.confirm(
    `删除字段「${row.fieldName}」将同时清理所有会员已填写的值，确认？`,
    '删除字段', { type: 'warning' }
  )
  await deleteField(row.id!)
  ElMessage.success('已删除')
  await load()
}

onMounted(load)
</script>

<template>
  <div class="page-card">
    <div class="page-header">
      <PageBack />
      <div class="ph-main">
        <h3 class="page-title">会员字段管理</h3>
        <p class="page-desc">
          自定义会员档案的扩展字段（行业、自我介绍、照片等），支持增删改查；字段将出现在会员编辑表单与注册页
        </p>
      </div>
      <el-button type="primary" :icon="'Plus'" @click="openCreate">新建字段</el-button>
    </div>

    <el-alert type="info" :closable="false" show-icon style="margin-bottom: 14px"
              title="字段键创建后不可修改（会员已填数据按字段键存储）；内置字段仅可停用，不可删除" />

    <el-table v-loading="loading" :data="rows" border stripe>
      <el-table-column prop="sortNo" label="排序" width="70" align="center" />
      <el-table-column label="字段名" width="140">
        <template #default="{ row }">
          <b>{{ row.fieldName }}</b>
          <el-tag v-if="row.system === 1" size="small" type="info" effect="plain" style="margin-left: 6px">内置</el-tag>
        </template>
      </el-table-column>
      <el-table-column label="字段键" width="150">
        <template #default="{ row }"><span class="mono">{{ row.fieldKey }}</span></template>
      </el-table-column>
      <el-table-column label="类型" width="110">
        <template #default="{ row }">
          <el-tag size="small" effect="dark"
                  :style="{ background: TYPE_COLORS[row.fieldType], borderColor: TYPE_COLORS[row.fieldType] }">
            {{ TYPE_LABELS[row.fieldType] ?? row.fieldType }}
          </el-tag>
        </template>
      </el-table-column>
      <el-table-column label="选项" min-width="220" show-overflow-tooltip>
        <template #default="{ row }">
          <span v-if="row.fieldType === 'select'" class="mono">{{ row.options }}</span>
          <span v-else class="muted">—</span>
        </template>
      </el-table-column>
      <el-table-column label="必填" width="70" align="center">
        <template #default="{ row }">
          <el-tag size="small" :type="row.required ? 'danger' : 'info'" effect="plain">
            {{ row.required ? '必填' : '选填' }}
          </el-tag>
        </template>
      </el-table-column>
      <el-table-column label="注册可见" width="90" align="center">
        <template #default="{ row }">
          <el-tag size="small" :type="row.showRegister ? 'success' : 'info'" effect="plain">
            {{ row.showRegister ? '显示' : '隐藏' }}
          </el-tag>
        </template>
      </el-table-column>
      <el-table-column label="状态" width="80" align="center">
        <template #default="{ row }">
          <el-tag size="small" :type="row.enabled ? 'success' : 'danger'" effect="plain">
            {{ row.enabled ? '启用' : '停用' }}
          </el-tag>
        </template>
      </el-table-column>
      <el-table-column prop="remark" label="备注" min-width="140" show-overflow-tooltip />
      <el-table-column label="操作" width="190" fixed="right">
        <template #default="{ row }">
          <el-button link type="primary" size="small" @click="openEdit(row)">编辑</el-button>
          <el-button link size="small" :type="row.enabled ? 'warning' : 'success'" @click="toggle(row)">
            {{ row.enabled ? '停用' : '启用' }}
          </el-button>
          <el-button link type="danger" size="small" :disabled="row.system === 1" @click="remove(row)">删除</el-button>
        </template>
      </el-table-column>
    </el-table>

    <el-dialog v-model="visible" :title="editing ? `编辑字段 — ${editing.fieldName}` : '新建会员字段'" width="560px">
      <el-form label-width="92px">
        <el-row :gutter="12">
          <el-col :span="12">
            <el-form-item label="字段名" required>
              <el-input v-model="form.fieldName" placeholder="如：行业" maxlength="20" />
            </el-form-item>
          </el-col>
          <el-col :span="12">
            <el-form-item label="字段键" required>
              <el-input v-model="form.fieldKey" :disabled="!!editing" placeholder="小写字母+数字下划线，如 industry" />
            </el-form-item>
          </el-col>
          <el-col :span="12">
            <el-form-item label="字段类型" required>
              <el-select v-model="form.fieldType" style="width: 100%">
                <el-option v-for="(label, v) in TYPE_LABELS" :key="v" :label="label" :value="v" />
              </el-select>
            </el-form-item>
          </el-col>
          <el-col :span="12">
            <el-form-item label="排序值">
              <el-input-number v-model="form.sortNo" :min="0" :step="10" style="width: 100%" />
            </el-form-item>
          </el-col>
          <el-col v-if="form.fieldType === 'select'" :span="24">
            <el-form-item label="选项" required>
              <el-input v-model="form.options" type="textarea" :rows="2"
                        placeholder="逗号分隔，如：互联网/软件,教育/培训,消费/零售" />
            </el-form-item>
          </el-col>
          <el-col :span="24">
            <el-form-item label="提示文案">
              <el-input v-model="form.placeholder" placeholder="表单占位提示" maxlength="60" />
            </el-form-item>
          </el-col>
        </el-row>
        <el-form-item label="开关">
          <el-checkbox v-model="form.required" :true-value="1" :false-value="0">必填</el-checkbox>
          <el-checkbox v-model="form.showRegister" :true-value="1" :false-value="0">注册页显示</el-checkbox>
          <el-checkbox v-model="form.enabled" :true-value="1" :false-value="0">启用</el-checkbox>
        </el-form-item>
        <el-form-item label="备注">
          <el-input v-model="form.remark" maxlength="100" />
        </el-form-item>
      </el-form>
      <template #footer>
        <el-button @click="visible = false">取消</el-button>
        <el-button type="primary" :loading="saving" @click="save">保存</el-button>
      </template>
    </el-dialog>
  </div>
</template>

<style scoped>
.mono { font-family: ui-monospace, monospace; font-size: 12px; color: var(--c-text-sub); }
.muted { color: #cbd5e1; }
</style>
