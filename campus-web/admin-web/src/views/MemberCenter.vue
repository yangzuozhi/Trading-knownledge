<script setup lang="ts">
import { computed, onMounted, reactive, ref } from 'vue'
import { useRouter } from 'vue-router'
import { useUserStore } from '@/stores/user'
import { ElMessage, ElMessageBox } from 'element-plus'
import {
  auditApply, batchDeleteMembers, bindMember, changeMemberStatus, changeMemberTeam, createMember,
  deleteMember, listApplies, listMembers, memberCandidates, memberOverview, memberTeams,
  updateMember, uploadMemberAvatar,
  type Member, type MemberApply, type MemberOverview, type Team
} from '@/api/member'
import { memberFieldValues, saveMemberFieldValues, type MemberFieldValue } from '@/api/memberField'
import MemberWorkspace from '@/components/MemberWorkspace.vue'

const router = useRouter()
const user = useUserStore()
const tab = ref<'member' | 'apply'>('member')
const teams = ref<Team[]>([])
const levels = ref<{ code: string; name: string }[]>([])
const overview = ref<MemberOverview | null>(null)

const rows = ref<Member[]>([])
const total = ref(0)
const loading = ref(false)
const query = reactive({ teamCode: '', status: '', level: '', keyword: '', page: 1, size: 10 })

const TEAM_COLORS: Record<string, string> = {
  coach: 'var(--c-primary)', teacher: '#7c3aed', talent: '#059669', traffic: '#ea580c', decision: '#db2777'
}
const STATUS_LABELS: Record<string, string> = { ACTIVE: '正常', DISABLED: '停用', PENDING: '待激活' }
const LEVEL_TAGS: Record<string, 'info' | 'warning' | 'success'> = {
  normal: 'info', senior: 'warning', partner: 'success'
}
const teamName = (c?: string) => teams.value.find((t) => t.code === c)?.name ?? c ?? ''
const levelName = (c?: string) => levels.value.find((l) => l.code === c)?.name ?? c ?? ''

async function loadBase() {
  const t = await memberTeams()
  teams.value = t.teams
  levels.value = t.levels
  overview.value = await memberOverview()
}

async function load() {
  loading.value = true
  try {
    const res = await listMembers({
      teamCode: query.teamCode || undefined,
      status: query.status || undefined,
      level: query.level || undefined,
      keyword: query.keyword || undefined,
      page: query.page,
      size: query.size
    })
    rows.value = res.records
    total.value = res.total
  } finally {
    loading.value = false
  }
}

async function refresh() {
  await Promise.all([loadBase(), load()])
}

function filterTeam(code: string) {
  query.teamCode = query.teamCode === code ? '' : code
  query.page = 1
  load()
}

// ---------------- 后台创建会员 ----------------
const wsVisible = ref(false)
const wsMemberId = ref<number | null>(null)
const wsTitle = ref('')

const createVisible = ref(false)
const creating = ref(false)
const createForm = reactive({
  username: '', password: 'Member@2024', realName: '', teamCode: 'talent',
  phone: '', email: '', company: '', position: '', city: '', level: 'normal', remark: ''
})
/** 新建时可先选头像，创建成功后再上传到该会员 */
const createAvatarFile = ref<File | null>(null)
const createAvatarPreview = ref('')

function openCreate() {
  Object.assign(createForm, {
    username: '', password: 'Member@2024', realName: '', teamCode: 'talent',
    phone: '', email: '', company: '', position: '', city: '', level: 'normal', remark: ''
  })
  createAvatarFile.value = null
  createAvatarPreview.value = ''
  createVisible.value = true
}

function onCreateAvatarPick(uf: any) {
  const file = uf?.raw as File | undefined
  if (!file) return
  if (!file.type.startsWith('image/')) return ElMessage.warning('请选择图片文件')
  if (file.size > 5 * 1024 * 1024) return ElMessage.warning('图片不得超过 5MB')
  createAvatarFile.value = file
  createAvatarPreview.value = URL.createObjectURL(file)
}

async function doCreate() {
  if (!createForm.username.trim()) return ElMessage.warning('请填写登录账号')
  if (!createForm.realName.trim()) return ElMessage.warning('请填写姓名')
  if (createForm.password.length < 8) return ElMessage.warning('密码至少 8 位')
  creating.value = true
  try {
    const res = await createMember({ ...createForm })
    if (createAvatarFile.value) {
      try {
        await uploadMemberAvatar(res.memberId, createAvatarFile.value)
      } catch { ElMessage.warning('会员已创建，但头像上传失败，可在编辑中重试') }
    }
    ElMessage.success(`会员创建成功：${res.memberNo}，账号 ${createForm.username}`)
    createVisible.value = false
    await refresh()
  } finally {
    creating.value = false
  }
}

// ---------------- 吸纳已有账号 ----------------
const bindVisible = ref(false)
const candidates = ref<{ userId: number; username: string; realName: string; roleCode: string }[]>([])
const bindUserId = ref<number | undefined>()

async function openBind() {
  candidates.value = await memberCandidates()
  bindUserId.value = undefined
  bindVisible.value = true
}

async function doBind() {
  if (!bindUserId.value) return ElMessage.warning('请选择要吸纳的账号')
  const res = await bindMember(bindUserId.value)
  ElMessage.success(`已吸纳为会员：${res.memberNo}`)
  bindVisible.value = false
  await refresh()
}

// ---------------- 编辑 / 变更团别 / 启停 / 删除 ----------------
const editVisible = ref(false)
const editRow = ref<Member | null>(null)
const editForm = reactive({
  realName: '', phone: '', email: '', company: '', position: '', city: '', level: 'normal', remark: ''
})
const extFields = ref<MemberFieldValue[]>([])
const extValues = ref<Record<string, string>>({})

function openWorkspace(row: Member) {
  wsMemberId.value = row.id
  wsTitle.value = `用户中心 · ${row.realName || row.username || '会员'}${row.memberNo ? `（${row.memberNo}）` : ''}`
  wsVisible.value = true
}

/** 操作列「更多」下拉统一分发 */
function onRowMore(row: Member, c: string) {
  if (c === 'intro') router.push(`/member-center/${row.id}`)
  else if (c === 'toggle') toggleStatus(row)
  else if (c === 'remove') remove(row)
  else if (c.startsWith('team:')) onTeamChange(row, c.slice(5))
}

async function openEdit(row: Member) {
  editRow.value = row
  Object.assign(editForm, {
    realName: row.realName, phone: row.phone || '', email: row.email || '',
    company: row.company || '', position: row.position || '', city: row.city || '',
    level: row.level, remark: row.remark || ''
  })
  editAvatar.value = row.avatar || ''
  editVisible.value = true
  // 加载扩展字段（系统设置中定义的行业 / 自我介绍 / 照片等）
  extFields.value = await memberFieldValues(row.id)
  extValues.value = {}
  extFields.value.forEach((f) => { extValues.value[f.fieldKey] = f.value || '' })
}

/** 按类型渲染扩展字段控件 */
function extInput(f: MemberFieldValue) {
  return f.fieldType
}

function extOptions(f: MemberFieldValue) {
  return (f.options || '').split(',').map((o) => o.trim()).filter(Boolean)
}

async function doEdit() {
  if (!editRow.value) return
  await updateMember(editRow.value.id, { ...editForm } as any)
  await saveMemberFieldValues(editRow.value.id, extValues.value)
  ElMessage.success('会员资料已更新')
  editVisible.value = false
  await refresh()
}

async function onTeamChange(row: Member, code: string) {
  await ElMessageBox.confirm(
    `确认将「${row.realName}」从「${teamName(row.teamCode)}」调整为「${teamName(code)}」？账号角色权限将同步变更。`,
    '调整团别', { type: 'warning' }
  )
  await changeMemberTeam(row.id, code)
  ElMessage.success('团别已调整，权限已同步')
  await refresh()
}

async function toggleStatus(row: Member) {
  const next = row.status === 'ACTIVE' ? 'DISABLED' : 'ACTIVE'
  await ElMessageBox.confirm(
    next === 'DISABLED' ? `停用后「${row.realName}」将无法登录，确认？` : `确认恢复「${row.realName}」的登录权限？`,
    '变更状态', { type: 'warning' }
  )
  await changeMemberStatus(row.id, next)
  ElMessage.success(next === 'ACTIVE' ? '已启用' : '已停用')
  await refresh()
}

async function remove(row: Member) {
  await ElMessageBox.confirm(`删除会员「${row.realName}」将同时禁用其登录账号，确认？`, '删除会员', { type: 'warning' })
  await deleteMember(row.id)
  ElMessage.success('已删除')
  await refresh()
}

// ---------------- 头像上传 ----------------
const editAvatar = ref('')
const avatarUploading = ref(false)

async function onEditAvatarPick(uf: any) {
  const file = uf?.raw as File | undefined
  if (!file || !editRow.value) return
  if (!file.type.startsWith('image/')) return ElMessage.warning('请选择图片文件')
  if (file.size > 5 * 1024 * 1024) return ElMessage.warning('图片不得超过 5MB')
  avatarUploading.value = true
  try {
    const r = await uploadMemberAvatar(editRow.value.id, file)
    editAvatar.value = r.url
    ElMessage.success('头像已更新')
    await load()
  } finally {
    avatarUploading.value = false
  }
}

// ---------------- 批量操作（名录勾选） ----------------
const selected = ref<Member[]>([])
function onSelectionChange(v: Member[]) { selected.value = v }

async function batchRemove() {
  if (!selected.value.length) return
  await ElMessageBox.confirm(
    `确认删除选中的 ${selected.value.length} 位会员？其登录账号将同时被禁用。`,
    '批量删除会员', { type: 'warning', confirmButtonText: '确认删除' }
  )
  const res = await batchDeleteMembers(selected.value.map((x) => x.id))
  ElMessage.success(`已删除 ${res.deleted} 位会员`)
  selected.value = []
  await refresh()
}

async function batchStatus(status: 'ACTIVE' | 'DISABLED') {
  if (!selected.value.length) return
  await ElMessageBox.confirm(
    `确认${status === 'ACTIVE' ? '启用' : '停用'}选中的 ${selected.value.length} 位会员？`,
    `批量${status === 'ACTIVE' ? '启用' : '停用'}`, { type: 'warning' }
  )
  await Promise.all(selected.value.map((x) => changeMemberStatus(x.id, status)))
  ElMessage.success(`已${status === 'ACTIVE' ? '启用' : '停用'} ${selected.value.length} 位会员`)
  selected.value = []
  await refresh()
}

// ---------------- 入会申请审批 ----------------
const applies = ref<MemberApply[]>([])
const applyTotal = ref(0)
const applyLoading = ref(false)
const applyQuery = reactive({ status: 'PENDING', page: 1, size: 10 })

async function loadApplies() {
  applyLoading.value = true
  try {
    const res = await listApplies({ status: applyQuery.status || undefined, page: applyQuery.page, size: applyQuery.size })
    applies.value = res.records
    applyTotal.value = res.total
  } finally {
    applyLoading.value = false
  }
}

async function doAudit(row: MemberApply, approved: boolean) {
  const { value } = await ElMessageBox.prompt(
    approved ? '确认通过该入会申请？通过后将自动创建会员档案并开通登录。' : '请填写驳回原因',
    approved ? '通过申请' : '驳回申请',
    { inputPlaceholder: approved ? '审批备注（可选）' : '驳回原因', inputValue: '' }
  )
  await auditApply(row.id, approved, value || undefined)
  ElMessage.success(approved ? '已通过，会员档案已创建' : '已驳回')
  await Promise.all([loadApplies(), refresh()])
}

function switchTab(t: 'member' | 'apply') {
  tab.value = t
  if (t === 'apply' && applies.value.length === 0) loadApplies()
}

onMounted(async () => {
  await refresh()
})
</script>

<template>
  <div class="page-card">
    <div class="page-header">
      <PageBack />
      <div class="ph-main">
        <h3 class="page-title">会员管理</h3>
        <p class="page-desc">
          五个团（教练 / 讲师 / 人才 / 流量 / 决策）的人员统一作为会员管理，会员与登录账号一一关联；
          名片展示见「会员主页」，档案维护见「会员简介」
        </p>
      </div>
      <div class="head-actions">
        <el-button :icon="'Avatar'" @click="router.push('/member-center')">去会员主页</el-button>
        <el-button :icon="'Link'" @click="openBind">吸纳已有账号</el-button>
        <el-button type="primary" :icon="'UserFilled'" @click="openCreate">新建会员</el-button>
      </div>
    </div>

    <!-- 五团卡片 -->
    <div v-if="overview" class="team-grid">
      <div v-for="t in overview.teams" :key="t.code" class="team-card"
           :class="{ active: query.teamCode === t.code }"
           :style="{ '--tc': TEAM_COLORS[t.code] }" @click="filterTeam(t.code)">
        <div class="tc-head">
          <span class="tc-name">{{ t.name }}</span>
          <span class="tc-code">{{ t.code }}</span>
        </div>
        <div class="tc-num">{{ t.total }}<span class="unit">人</span></div>
        <div class="tc-bar"><i :style="{ width: t.percent + '%', background: TEAM_COLORS[t.code] }" /></div>
        <div class="tc-foot">
          <span>活跃 {{ t.active }}</span>
          <span>{{ t.percent }}%</span>
        </div>
        <div class="tc-desc">{{ t.desc }}</div>
      </div>
    </div>

    <!-- 汇总 -->
    <div v-if="overview" class="sum-row">
      <div class="sum-item"><b>{{ overview.total }}</b><span>会员总数</span></div>
      <div class="sum-item"><b class="ok">{{ overview.active }}</b><span>正常状态</span></div>
      <div class="sum-item"><b>{{ overview.adminCreated }}</b><span>后台创建</span></div>
      <div class="sum-item"><b>{{ overview.selfRegistered }}</b><span>自主注册</span></div>
      <div class="sum-item"><b class="warn">{{ overview.pendingApply }}</b><span>待审申请</span></div>
      <div class="sum-item"><b>{{ overview.points }}</b><span>累计积分</span></div>
    </div>

    <el-tabs :model-value="tab" @tab-change="(n: any) => switchTab(n)">
      <el-tab-pane label="会员名录" name="member">
        <div class="toolbar">
          <el-input v-model="query.keyword" placeholder="搜索姓名 / 编号 / 手机 / 账号" clearable
                    style="width: 240px" :prefix-icon="'Search'"
                    @keyup.enter="() => { query.page = 1; load() }" @clear="load" />
          <el-select v-model="query.teamCode" placeholder="全部团" clearable style="width: 120px"
                     @change="() => { query.page = 1; load() }">
            <el-option v-for="t in teams" :key="t.code" :label="t.name" :value="t.code" />
          </el-select>
          <el-select v-model="query.status" placeholder="全部状态" clearable style="width: 110px"
                     @change="() => { query.page = 1; load() }">
            <el-option label="正常" value="ACTIVE" />
            <el-option label="停用" value="DISABLED" />
            <el-option label="待激活" value="PENDING" />
          </el-select>
          <el-select v-model="query.level" placeholder="全部等级" clearable style="width: 120px"
                     @change="() => { query.page = 1; load() }">
            <el-option v-for="l in levels" :key="l.code" :label="l.name" :value="l.code" />
          </el-select>
          <el-button :icon="'Refresh'" @click="refresh">刷新</el-button>
          <div class="bulk" :class="{ on: selected.length }">
            <template v-if="selected.length">
              <span class="sel-tip">已选 {{ selected.length }} 人</span>
              <el-button :icon="'CircleCheck'" @click="batchStatus('ACTIVE')">启用</el-button>
              <el-button :icon="'CircleClose'" @click="batchStatus('DISABLED')">停用</el-button>
              <el-button type="danger" plain :icon="'Delete'" @click="batchRemove">删除</el-button>
            </template>
            <span v-else class="bulk-hint">勾选会员后可批量启停 / 删除</span>
          </div>
        </div>

        <el-table v-loading="loading" :data="rows" row-key="id" class="member-table"
                  @selection-change="onSelectionChange">
          <el-table-column type="selection" width="42" reserve-selection />
          <el-table-column label="会员" min-width="200">
            <template #default="{ row }">
              <div class="who">
                <img v-if="row.avatar" class="row-avatar" :src="row.avatar" alt="" />
                <span v-else class="row-avatar fallback"
                      :style="{ background: TEAM_COLORS[row.teamCode] }">{{ (row.realName || '?').slice(0, 1) }}</span>
                <div class="who-txt">
                  <div class="who-name">{{ row.realName || row.username }}</div>
                  <div class="who-no">{{ row.memberNo }}</div>
                </div>
              </div>
            </template>
          </el-table-column>
          <el-table-column label="所属团" width="104">
            <template #default="{ row }">
              <el-tag size="small" effect="dark" :style="{ background: TEAM_COLORS[row.teamCode], borderColor: TEAM_COLORS[row.teamCode] }">
                {{ row.teamName || teamName(row.teamCode) }}
              </el-tag>
            </template>
          </el-table-column>
          <el-table-column label="关联账号" width="150">
            <template #default="{ row }">
              <span class="mono">{{ row.username || '—' }}</span>
              <el-tag v-if="row.accountStatus === 0" size="small" type="danger" effect="plain"
                      style="margin-left: 4px">已锁</el-tag>
              <el-button v-if="user.hasPerm('user:manage')" link type="primary" size="small"
                         style="margin-left: 2px" @click="router.push('/users')">账号</el-button>
            </template>
          </el-table-column>
          <el-table-column prop="phone" label="手机" width="124">
            <template #default="{ row }">
              <span class="mono">{{ row.phone || '—' }}</span>
            </template>
          </el-table-column>
          <el-table-column prop="company" label="公司 / 项目" min-width="140" show-overflow-tooltip />
          <el-table-column prop="position" label="职位" width="100" show-overflow-tooltip />
          <el-table-column label="等级" width="100">
            <template #default="{ row }">
              <el-tag size="small" :type="LEVEL_TAGS[row.level]" effect="plain">{{ row.levelName || levelName(row.level) }}</el-tag>
            </template>
          </el-table-column>
          <el-table-column prop="points" label="积分" width="76" align="right" />
          <el-table-column label="来源" width="90">
            <template #default="{ row }">
              <el-tag size="small" effect="plain" :type="row.source === 'SELF' ? 'success' : 'info'">
                {{ row.source === 'SELF' ? '自主注册' : '后台创建' }}
              </el-tag>
            </template>
          </el-table-column>
          <el-table-column label="状态" width="90">
            <template #default="{ row }">
              <el-tag size="small" :type="row.status === 'ACTIVE' ? 'success' : 'danger'">
                {{ STATUS_LABELS[row.status] ?? row.status }}
              </el-tag>
            </template>
          </el-table-column>
          <el-table-column label="操作" width="212" fixed="right">
            <template #default="{ row }">
              <el-button link type="primary" size="small" :icon="'View'" @click="openWorkspace(row)">浏览</el-button>
              <el-button link type="primary" size="small" @click="openEdit(row)">编辑</el-button>
              <el-button link type="primary" size="small" @click="router.push(`/member-center/${row.id}/detail`)">详情</el-button>
              <el-dropdown trigger="click" @command="(c: string) => onRowMore(row, c)">
                <el-button link type="primary" size="small" class="more-btn">
                  更多<el-icon class="more-ico"><ArrowDown /></el-icon>
                </el-button>
                <template #dropdown>
                  <el-dropdown-menu>
                    <el-dropdown-item command="intro">查看名片 / 简介</el-dropdown-item>
                    <el-dropdown-item v-for="t in teams.filter(x => x.code !== row.teamCode)"
                                      :key="t.code" :command="'team:' + t.code">
                      调整到 {{ t.name }}
                    </el-dropdown-item>
                    <el-dropdown-item divided :command="'toggle'">
                      {{ row.status === 'ACTIVE' ? '停用此会员' : '启用此会员' }}
                    </el-dropdown-item>
                    <el-dropdown-item command="remove" style="color: #dc2626">删除会员</el-dropdown-item>
                  </el-dropdown-menu>
                </template>
              </el-dropdown>
            </template>
          </el-table-column>
        </el-table>

        <el-pagination v-model:current-page="query.page" v-model:page-size="query.size" :total="total"
                       :page-sizes="[10, 20, 50]" layout="total, sizes, prev, pager, next"
                       style="margin-top: 16px; justify-content: flex-end" @change="load" />
      </el-tab-pane>

      <el-tab-pane name="apply">
        <template #label>
          <span>入会申请
            <el-badge v-if="overview?.pendingApply" :value="overview.pendingApply" type="danger" style="margin-left:4px" />
          </span>
        </template>
        <div class="toolbar">
          <el-select v-model="applyQuery.status" clearable placeholder="全部状态" style="width: 130px"
                     @change="() => { applyQuery.page = 1; loadApplies() }">
            <el-option label="待审批" value="PENDING" />
            <el-option label="已通过" value="APPROVED" />
            <el-option label="已驳回" value="REJECTED" />
          </el-select>
          <el-button @click="loadApplies">刷新</el-button>
          <span class="hint">用户可通过登录页「立即注册」入口自助提交入会申请</span>
        </div>
        <el-table v-loading="applyLoading" :data="applies" class="member-table">
          <el-table-column prop="realName" label="姓名" width="100" />
          <el-table-column prop="username" label="申请账号" width="120" />
          <el-table-column label="申请加入" width="110">
            <template #default="{ row }">
              <el-tag size="small" effect="plain">{{ row.teamName || teamName(row.teamCode) }}</el-tag>
            </template>
          </el-table-column>
          <el-table-column prop="phone" label="手机" width="124">
            <template #default="{ row }">
              <span class="mono">{{ row.phone || '—' }}</span>
            </template>
          </el-table-column>
          <el-table-column prop="company" label="公司" width="140" show-overflow-tooltip />
          <el-table-column prop="reason" label="申请理由" min-width="200" show-overflow-tooltip />
          <el-table-column label="提交时间" width="150">
            <template #default="{ row }">{{ (row.createTime || '').replace('T', ' ').slice(0, 16) }}</template>
          </el-table-column>
          <el-table-column label="状态" width="90">
            <template #default="{ row }">
              <el-tag size="small" :type="row.status === 'PENDING' ? 'warning' : row.status === 'APPROVED' ? 'success' : 'danger'">
                {{ { PENDING: '待审批', APPROVED: '已通过', REJECTED: '已驳回' }[row.status as 'PENDING' | 'APPROVED' | 'REJECTED'] }}
              </el-tag>
            </template>
          </el-table-column>
          <el-table-column label="操作" width="150" fixed="right">
            <template #default="{ row }">
              <template v-if="row.status === 'PENDING'">
                <el-button link type="success" size="small" @click="doAudit(row, true)">通过</el-button>
                <el-button link type="danger" size="small" @click="doAudit(row, false)">驳回</el-button>
              </template>
              <span v-else class="mono">{{ row.auditName || '—' }}</span>
            </template>
          </el-table-column>
        </el-table>
        <el-pagination v-model:current-page="applyQuery.page" v-model:page-size="applyQuery.size" :total="applyTotal"
                       :page-sizes="[10, 20, 50]" layout="total, sizes, prev, pager, next"
                       style="margin-top: 16px; justify-content: flex-end" @change="loadApplies" />
      </el-tab-pane>
    </el-tabs>

    <!-- 新建会员 -->
    <el-dialog v-model="createVisible" title="新建会员（同时创建登录账号）" width="620px">
      <el-form label-width="90px">
        <el-form-item label="会员头像">
          <div class="avatar-pick">
            <img v-if="createAvatarPreview" :src="createAvatarPreview" class="avatar-preview" alt="" />
            <span v-else class="avatar-preview fallback">未选</span>
            <el-upload :show-file-list="false" :auto-upload="false" accept="image/*"
                       :on-change="onCreateAvatarPick">
              <el-button size="small" :icon="'Picture'">选择图片</el-button>
            </el-upload>
            <span class="tip">支持 jpg / png / webp，≤5MB；不选则用姓名首字占位</span>
          </div>
        </el-form-item>
        <el-row :gutter="12">
          <el-col :span="12">
            <el-form-item label="登录账号" required>
              <el-input v-model="createForm.username" placeholder="如 zhangsan" />
            </el-form-item>
          </el-col>
          <el-col :span="12">
            <el-form-item label="初始密码" required>
              <el-input v-model="createForm.password" show-password />
            </el-form-item>
          </el-col>
          <el-col :span="12">
            <el-form-item label="姓名" required>
              <el-input v-model="createForm.realName" />
            </el-form-item>
          </el-col>
          <el-col :span="12">
            <el-form-item label="所属团" required>
              <el-select v-model="createForm.teamCode" style="width: 100%">
                <el-option v-for="t in teams" :key="t.code" :label="`${t.name}（${t.code}）`" :value="t.code" />
              </el-select>
            </el-form-item>
          </el-col>
          <el-col :span="12">
            <el-form-item label="手机"><el-input v-model="createForm.phone" /></el-form-item>
          </el-col>
          <el-col :span="12">
            <el-form-item label="邮箱"><el-input v-model="createForm.email" /></el-form-item>
          </el-col>
          <el-col :span="12">
            <el-form-item label="公司/项目"><el-input v-model="createForm.company" /></el-form-item>
          </el-col>
          <el-col :span="12">
            <el-form-item label="职位"><el-input v-model="createForm.position" /></el-form-item>
          </el-col>
          <el-col :span="12">
            <el-form-item label="城市"><el-input v-model="createForm.city" /></el-form-item>
          </el-col>
          <el-col :span="12">
            <el-form-item label="会员等级">
              <el-select v-model="createForm.level" style="width: 100%">
                <el-option v-for="l in levels" :key="l.code" :label="l.name" :value="l.code" />
              </el-select>
            </el-form-item>
          </el-col>
        </el-row>
        <el-form-item label="备注">
          <el-input v-model="createForm.remark" type="textarea" :rows="2" maxlength="200" show-word-limit />
        </el-form-item>
        <el-alert type="info" :closable="false" show-icon
                  title="创建后会员即可用该账号登录系统，团别决定其菜单与操作权限" />
      </el-form>
      <template #footer>
        <el-button @click="createVisible = false">取消</el-button>
        <el-button type="primary" :loading="creating" @click="doCreate">创建会员</el-button>
      </template>
    </el-dialog>

    <!-- 吸纳已有账号 -->
    <el-dialog v-model="bindVisible" title="吸纳已有账号为会员" width="480px">
      <el-alert type="info" :closable="false" show-icon style="margin-bottom: 12px"
                title="列出已有五团角色但尚未建会员档案的账号，选择后自动补齐会员编号与档案" />
      <el-select v-model="bindUserId" filterable placeholder="选择账号" style="width: 100%">
        <el-option v-for="c in candidates" :key="c.userId"
                   :label="`${c.realName}（${c.username}）· ${teamName(c.roleCode)}`" :value="c.userId" />
      </el-select>
      <el-empty v-if="!candidates.length" description="没有可吸纳的账号" :image-size="60" />
      <template #footer>
        <el-button @click="bindVisible = false">取消</el-button>
        <el-button type="primary" :disabled="!bindUserId" @click="doBind">确认吸纳</el-button>
      </template>
    </el-dialog>

    <!-- 编辑会员 -->
    <el-dialog v-model="editVisible" :title="`编辑会员 — ${editRow?.realName}`" width="560px">
      <el-form label-width="90px">
        <el-form-item label="会员头像">
          <div class="avatar-pick">
            <img v-if="editAvatar" :src="editAvatar" class="avatar-preview" alt="" />
            <span v-else class="avatar-preview fallback">{{ (editRow?.realName || '?').slice(0, 1) }}</span>
            <el-upload :show-file-list="false" :auto-upload="false" accept="image/*"
                       :on-change="onEditAvatarPick" :disabled="avatarUploading">
              <el-button size="small" :icon="'Picture'" :loading="avatarUploading">上传 / 更换</el-button>
            </el-upload>
            <span class="tip">选择后立即生效，同步更新名片墙与简介页</span>
          </div>
        </el-form-item>
        <el-row :gutter="12">
          <el-col :span="12"><el-form-item label="姓名"><el-input v-model="editForm.realName" /></el-form-item></el-col>
          <el-col :span="12"><el-form-item label="手机"><el-input v-model="editForm.phone" /></el-form-item></el-col>
          <el-col :span="12"><el-form-item label="邮箱"><el-input v-model="editForm.email" /></el-form-item></el-col>
          <el-col :span="12"><el-form-item label="城市"><el-input v-model="editForm.city" /></el-form-item></el-col>
          <el-col :span="12"><el-form-item label="公司/项目"><el-input v-model="editForm.company" /></el-form-item></el-col>
          <el-col :span="12"><el-form-item label="职位"><el-input v-model="editForm.position" /></el-form-item></el-col>
          <el-col :span="12">
            <el-form-item label="会员等级">
              <el-select v-model="editForm.level" style="width: 100%">
                <el-option v-for="l in levels" :key="l.code" :label="l.name" :value="l.code" />
              </el-select>
            </el-form-item>
          </el-col>
          <el-col :span="12">
            <el-form-item label="关联账号">
              <el-input :model-value="editRow?.username" disabled />
            </el-form-item>
          </el-col>
        </el-row>
        <el-form-item label="备注">
          <el-input v-model="editForm.remark" type="textarea" :rows="2" />
        </el-form-item>

        <el-divider content-position="left">扩展档案（系统设置 → 会员字段）</el-divider>
        <el-row :gutter="12">
          <el-col v-for="f in extFields" :key="f.fieldId" :span="f.fieldType === 'textarea' ? 24 : 12">
            <el-form-item :label="f.fieldName" :required="f.required === 1">
              <el-select v-if="extInput(f) === 'select'" v-model="extValues[f.fieldKey]"
                         :placeholder="f.placeholder || ''" clearable style="width: 100%">
                <el-option v-for="o in extOptions(f)" :key="o" :label="o" :value="o" />
              </el-select>
              <el-input v-else-if="extInput(f) === 'textarea'" v-model="extValues[f.fieldKey]"
                        type="textarea" :rows="2" :placeholder="f.placeholder || ''" maxlength="500" />
              <div v-else-if="extInput(f) === 'image'" class="img-field">
                <el-input v-model="extValues[f.fieldKey]" :placeholder="f.placeholder || '图片链接'" />
                <el-image v-if="extValues[f.fieldKey]" :src="extValues[f.fieldKey]" fit="cover"
                          class="img-preview" :preview-src-list="[extValues[f.fieldKey]]">
                  <template #error><div class="img-err">预览失败</div></template>
                </el-image>
              </div>
              <el-date-picker v-else-if="extInput(f) === 'date'" v-model="extValues[f.fieldKey]"
                              type="date" value-format="YYYY-MM-DD" style="width: 100%" />
              <el-input-number v-else-if="extInput(f) === 'number'" v-model="extValues[f.fieldKey] as any"
                               style="width: 100%" :controls="false" />
              <el-input v-else v-model="extValues[f.fieldKey]" :placeholder="f.placeholder || ''" maxlength="200" />
            </el-form-item>
          </el-col>
          <el-col v-if="!extFields.length" :span="24">
            <span class="muted">尚未定义扩展字段，可在 设置中心 → 会员字段 中添加</span>
          </el-col>
        </el-row>
      </el-form>
      <template #footer>
        <el-button @click="editVisible = false">取消</el-button>
        <el-button type="primary" @click="doEdit">保存</el-button>
      </template>
    </el-dialog>

    <!-- 浏览会员的「我的中心」：界面与字段与其本人登录后完全一致 -->
    <el-drawer v-model="wsVisible" :title="wsTitle" size="78%" destroy-on-close class="ws-drawer">
      <MemberWorkspace v-if="wsMemberId" :key="wsMemberId" mode="view" :member-id="wsMemberId" />
    </el-drawer>
  </div>
</template>

<style scoped>
.team-grid { display: grid; grid-template-columns: repeat(5, 1fr); gap: 12px; margin-bottom: 16px; }
.team-card {
  background: #fff; border: 1px solid var(--c-border); border-radius: 10px; padding: 14px;
  cursor: pointer; transition: all .18s; border-top: 3px solid var(--tc);
}
.team-card:hover { box-shadow: 0 4px 14px rgba(15, 23, 42, .08); transform: translateY(-1px); }
.team-card.active { box-shadow: 0 0 0 2px var(--tc); }
.tc-head { display: flex; justify-content: space-between; align-items: center; }
.tc-name { font-size: 14px; font-weight: 600; }
.tc-code { font-size: 11px; color: #94a3b8; }
.tc-num { font-size: 26px; font-weight: 700; margin: 4px 0 6px; color: var(--tc); }
.tc-num .unit { font-size: 12px; color: var(--c-text-sub); font-weight: 400; margin-left: 2px; }
.tc-bar { height: 5px; background: #f1f5f9; border-radius: 3px; overflow: hidden; }
.tc-bar i { display: block; height: 100%; border-radius: 3px; }
.tc-foot { display: flex; justify-content: space-between; font-size: 11px; color: var(--c-text-sub); margin-top: 5px; }
.tc-desc { font-size: 11px; color: #94a3b8; margin-top: 6px; line-height: 1.5; }
.sum-row { display: flex; gap: 24px; padding: 12px 16px; background: #f8fafc; border-radius: 8px; margin-bottom: 8px; }
.sum-item { display: flex; flex-direction: column; font-size: 12px; color: var(--c-text-sub); }
.sum-item b { font-size: 18px; color: var(--c-text); }
.sum-item b.ok { color: #16a34a; }
.sum-item b.warn { color: #f59e0b; }
.toolbar { display: flex; gap: 10px; align-items: center; margin-bottom: 14px; flex-wrap: wrap; }
.bulk {
  display: flex; align-items: center; gap: 10px; margin-left: auto;
  padding-left: 14px; border-left: 1px solid var(--c-border); min-height: 32px;
}
.bulk:not(.on) { border-left-color: transparent; }
.bulk-hint { font-size: 12px; color: #cbd5e1; }
.sel-tip { font-size: 12px; color: var(--c-primary); font-weight: 600; white-space: nowrap; }
.more-btn { display: inline-flex; align-items: center; gap: 2px; }
.more-ico { font-size: 12px; }

/* 名录表格：无外框 / 无斑马纹，浅色行线 + 悬停高亮 */
.member-table { --el-table-border-color: transparent; }
.member-table :deep(.el-table__cell) { border-bottom: 1px solid #f1f5f9; padding: 9px 0; }
.member-table :deep(th.el-table__cell) {
  background: #f8fafc; color: #64748b; font-weight: 600; border-bottom: 1px solid #e8eef5;
}
.member-table :deep(.el-table__row:hover > td.el-table__cell) { background: #f0f9ff; }
.member-table :deep(.el-table__inner-wrapper::before) { display: none; }
.member-table :deep(.el-table-fixed-column--right)::before,
.member-table :deep(.el-table-fixed-column--left)::before { display: none; }
.member-table :deep(.el-table-fixed-column--right) { box-shadow: none; }

.who { display: flex; align-items: center; gap: 10px; }
.who-txt { min-width: 0; line-height: 1.35; }
.who-name { font-size: 13px; font-weight: 600; color: #1e293b; }
.who-no { font-size: 11px; color: #94a3b8; font-family: ui-monospace, Menlo, monospace; margin-top: 1px; }
.row-avatar { width: 34px; height: 34px; border-radius: 50%; object-fit: cover; display: inline-block; }
.row-avatar.fallback { display: inline-grid; place-items: center; color: #fff; font-size: 13px; }
.name-text { font-weight: 500; }
.avatar-pick { display: flex; align-items: center; gap: 12px; }
.avatar-preview { width: 56px; height: 56px; border-radius: 50%; object-fit: cover; border: 1px solid var(--c-border); }
.avatar-preview.fallback { display: grid; place-items: center; color: #94a3b8; font-size: 11px; background: #f1f5f9; }
.avatar-pick .tip { font-size: 11px; color: #94a3b8; }
.hint { font-size: 12px; color: #94a3b8; margin-left: auto; }
.mono { font-family: ui-monospace, monospace; font-size: 12px; color: var(--c-text-sub); }
.img-field { display: flex; gap: 8px; width: 100%; align-items: center; }
.img-preview { width: 44px; height: 44px; border-radius: 6px; flex: none; border: 1px solid var(--c-border); }
.img-err { font-size: 10px; color: #94a3b8; display: grid; place-items: center; height: 100%; }
.muted { color: #94a3b8; font-size: 12px; }
</style>
