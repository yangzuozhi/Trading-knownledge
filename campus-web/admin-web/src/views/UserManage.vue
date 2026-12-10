<script setup lang="ts">
import { onMounted, reactive, ref } from 'vue'
import { useRouter } from 'vue-router'
import { ElMessage, ElMessageBox, type FormInstance, type FormRules } from 'element-plus'
import {
  changeUserStatus, createUser, pageUsers, resetPassword, type SysUser
} from '@/api/auth'
import { bindMember } from '@/api/member'

const router = useRouter()
const FIVE_TEAMS = ['coach', 'teacher', 'talent', 'traffic', 'decision']

const loading = ref(false)
const rows = ref<SysUser[]>([])
const total = ref(0)
const query = reactive({ page: 1, size: 10, roleCode: '', keyword: '' })

const ROLE_OPTIONS = [
  { value: 'admin', label: '平台管理员' },
  { value: 'auditor', label: '内容审核专家' },
  { value: 'coach', label: '教练团' },
  { value: 'teacher', label: '讲师团' },
  { value: 'talent', label: '人才团' },
  { value: 'traffic', label: '流量团' },
  { value: 'decision', label: '决策团' }
]
const roleLabel = (code: string) => ROLE_OPTIONS.find((r) => r.value === code)?.label ?? code

async function load() {
  loading.value = true
  try {
    const res = await pageUsers({
      page: query.page, size: query.size,
      roleCode: query.roleCode || undefined,
      keyword: query.keyword || undefined
    })
    rows.value = res.records
    total.value = res.total
  } finally {
    loading.value = false
  }
}

const dialogVisible = ref(false)
const formRef = ref<FormInstance>()
const form = reactive({ username: '', password: '', realName: '', mainRoleCode: 'teacher' })
const rules: FormRules = {
  username: [{ required: true, message: '请输入登录名', trigger: 'blur' }],
  password: [
    { required: true, message: '请输入初始密码', trigger: 'blur' },
    { min: 8, message: '密码不少于 8 位', trigger: 'blur' }
  ],
  realName: [{ required: true, message: '请输入姓名', trigger: 'blur' }],
  mainRoleCode: [{ required: true, message: '请选择主角色', trigger: 'change' }]
}

function openCreate() {
  Object.assign(form, { username: '', password: '', realName: '', mainRoleCode: 'teacher' })
  dialogVisible.value = true
}

async function submitCreate() {
  if (!formRef.value) return
  await formRef.value.validate(async (valid) => {
    if (!valid) return
    await createUser({ ...form })
    ElMessage.success('用户创建成功')
    dialogVisible.value = false
    load()
  })
}

async function toggleStatus(row: SysUser) {
  const next = row.status === 1 ? 0 : 1
  await ElMessageBox.confirm(
    `确认${next === 1 ? '解锁' : '锁定'}用户「${row.realName || row.username}」？`,
    '操作确认', { type: 'warning' }
  )
  await changeUserStatus(row.id, next)
  ElMessage.success('操作成功')
  load()
}

/** 从账号一键建档为会员（团别取账号主角色） */
async function doBind(row: SysUser) {
  await ElMessageBox.confirm(
    `为账号「${row.username}」建立会员档案？团别将取账号主角色（${roleLabel(row.mainRoleCode)}）。`,
    '建档为会员', { type: 'info' }
  )
  const res = await bindMember(row.id)
  ElMessage.success(`建档成功：${res.memberNo}`)
  load()
}

async function doResetPassword(row: SysUser) {
  const { value } = await ElMessageBox.prompt('请输入新密码（不少于 8 位）', '重置密码', {
    inputPattern: /^.{8,}$/,
    inputErrorMessage: '密码不少于 8 位'
  })
  await resetPassword(row.id, value)
  ElMessage.success('密码已重置')
}

onMounted(load)
</script>

<template>
  <div class="page-card">
    <div class="page-header">
      <PageBack />
      <div class="ph-main">
        <h3 class="page-title">用户管理</h3>
        <p class="page-desc">
          账号创建、角色分配、锁定与密码重置；账号与会员档案一一关联，可直接查看/建档会员资料
        </p>
      </div>
      <el-button type="primary" :icon="'Plus'" @click="openCreate">新建用户</el-button>
    </div>

    <div class="toolbar">
      <el-input v-model="query.keyword" placeholder="搜索登录名/姓名" clearable
                style="width: 220px" :prefix-icon="'Search'" @clear="load" @keyup.enter="load" />
      <el-select v-model="query.roleCode" placeholder="全部角色" clearable style="width: 160px" @change="load">
        <el-option v-for="r in ROLE_OPTIONS" :key="r.value" :label="r.label" :value="r.value" />
      </el-select>
      <el-button @click="load">查询</el-button>
    </div>

    <el-table v-loading="loading" :data="rows" border stripe>
      <el-table-column prop="id" label="ID" width="80" />
      <el-table-column prop="username" label="登录名" min-width="130" />
      <el-table-column prop="realName" label="姓名" min-width="110" />
      <el-table-column label="主角色" min-width="120">
        <template #default="{ row }">
          <el-tag size="small">{{ roleLabel(row.mainRoleCode) }}</el-tag>
        </template>
      </el-table-column>
      <el-table-column label="会员档案" min-width="210">
        <template #default="{ row }">
          <template v-if="row.memberId">
            <el-button link type="primary" size="small"
                       @click="router.push(`/member-center/${row.memberId}`)">{{ row.memberNo }}</el-button>
            <el-tag size="small" effect="plain" style="margin-left: 6px">{{ row.teamName || row.teamCode }}</el-tag>
            <el-tag v-if="row.memberStatus === 'DISABLED'" size="small" type="danger" effect="plain"
                    style="margin-left: 4px">会员已停用</el-tag>
          </template>
          <el-button v-else-if="FIVE_TEAMS.includes(row.mainRoleCode)" link type="warning" size="small"
                     @click="doBind(row)">建档为会员</el-button>
          <span v-else class="muted">—</span>
        </template>
      </el-table-column>
      <el-table-column label="状态" width="100">
        <template #default="{ row }">
          <el-tag :type="row.status === 1 ? 'success' : 'danger'" size="small">
            {{ row.status === 1 ? '正常' : '已锁定' }}
          </el-tag>
        </template>
      </el-table-column>
      <el-table-column label="操作" width="290" fixed="right">
        <template #default="{ row }">
          <el-button v-if="row.memberId" link type="primary" @click="router.push(`/member-center/${row.memberId}`)">简介</el-button>
          <el-button v-if="row.memberId" link type="primary" @click="router.push(`/member-center/${row.memberId}/detail`)">详情</el-button>
          <el-button link type="primary" @click="doResetPassword(row)">重置密码</el-button>
          <el-button link :type="row.status === 1 ? 'danger' : 'success'" @click="toggleStatus(row)">
            {{ row.status === 1 ? '锁定' : '解锁' }}
          </el-button>
        </template>
      </el-table-column>
    </el-table>

    <el-pagination
      v-model:current-page="query.page"
      v-model:page-size="query.size"
      :total="total"
      :page-sizes="[10, 20, 50]"
      layout="total, sizes, prev, pager, next"
      style="margin-top: 16px; justify-content: flex-end"
      @change="load"
    />

    <el-dialog v-model="dialogVisible" title="新建用户" width="460px">
      <el-form ref="formRef" :model="form" :rules="rules" label-width="90px">
        <el-form-item label="登录名" prop="username">
          <el-input v-model="form.username" placeholder="用于登录的账号" />
        </el-form-item>
        <el-form-item label="姓名" prop="realName">
          <el-input v-model="form.realName" />
        </el-form-item>
        <el-form-item label="初始密码" prop="password">
          <el-input v-model="form.password" type="password" show-password />
        </el-form-item>
        <el-form-item label="主角色" prop="mainRoleCode">
          <el-select v-model="form.mainRoleCode" style="width: 100%">
            <el-option v-for="r in ROLE_OPTIONS" :key="r.value" :label="r.label" :value="r.value" />
          </el-select>
        </el-form-item>
      </el-form>
      <template #footer>
        <el-button @click="dialogVisible = false">取消</el-button>
        <el-button type="primary" @click="submitCreate">确定</el-button>
      </template>
    </el-dialog>
  </div>
</template>

<style scoped>
.muted { color: #94a3b8; }
</style>
