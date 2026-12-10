<script setup lang="ts">
import { computed, onMounted, reactive, ref } from 'vue'
import { ElMessage, ElMessageBox } from 'element-plus'
import {
  editTextbook, offlineTextbook, pageTextbooks, publishTextbook, textbookDetail,
  type Textbook, type TextbookDetail
} from '@/api/textbook'
import { ATTR_LABELS, DIFFICULTY_LABELS, ROLE_LABELS } from '@/utils/format'
import TextbookViewer from '@/components/TextbookViewer.vue'
import { useUserStore } from '@/stores/user'

const user = useUserStore()
/** 只有具备发布权的角色（管理员/审核专家）可编辑与上下架，学员端为只读浏览 */
const canEdit = computed(() => user.hasPerm('textbook:publish'))

// ---------------- 浏览（在线预览教材原件） ----------------
const viewerVisible = ref(false)
const viewingId = ref<number | undefined>(undefined)
function browse(row: Textbook) {
  viewingId.value = row.id
  viewerVisible.value = true
}

const loading = ref(false)
const rows = ref<Textbook[]>([])
const total = ref(0)
const query = reactive({
  page: 1, size: 10, mainAttr: '', roleCode: '', difficulty: '',
  status: undefined as number | undefined
})

const ATTR_OPTIONS = Object.entries(ATTR_LABELS).map(([value, label]) => ({ value, label }))
const ROLE_OPTIONS = Object.entries(ROLE_LABELS).map(([value, label]) => ({ value, label }))
const DIFF_OPTIONS = Object.entries(DIFFICULTY_LABELS).map(([value, label]) => ({ value, label }))

async function load() {
  loading.value = true
  try {
    const res = await pageTextbooks({
      page: query.page, size: query.size,
      mainAttr: query.mainAttr || undefined,
      roleCode: query.roleCode || undefined,
      difficulty: query.difficulty || undefined,
      status: query.status
    })
    rows.value = res.records
    total.value = res.total
  } finally {
    loading.value = false
  }
}

/* ------- 编辑抽屉：六维分类 + 适配角色 ------- */
const drawer = ref(false)
const detail = ref<TextbookDetail | null>(null)
const form = reactive({
  title: '', description: '', mainAttr: 'shi', difficulty: 'middle',
  viewPermission: 'role', accessPassword: '', duration: undefined as number | undefined,
  roles: [] as string[], auxAttrs: [] as string[]
})
const saving = ref(false)

async function openEdit(row: Textbook) {
  detail.value = await textbookDetail(row.id)
  const tb = detail.value.textbook
  Object.assign(form, {
    title: tb.title,
    description: tb.description ?? '',
    mainAttr: tb.mainAttr,
    difficulty: tb.difficulty,
    viewPermission: tb.viewPermission,
    accessPassword: tb.accessPassword ?? '',
    duration: tb.duration ?? undefined,
    roles: [...detail.value.roles],
    // attrs 首位是主属性，其余为辅助标签
    auxAttrs: detail.value.attrs.filter((a) => a !== tb.mainAttr)
  })
  drawer.value = true
}

async function save() {
  if (!detail.value) return
  if (!form.roles.length) { ElMessage.warning('请至少选择一个适配角色'); return }
  saving.value = true
  try {
    await editTextbook(detail.value.textbook.id, {
      patch: {
        title: form.title,
        description: form.description,
        mainAttr: form.mainAttr,
        difficulty: form.difficulty,
        viewPermission: form.viewPermission,
        accessPassword: form.accessPassword || null,
        duration: form.duration
      },
      roles: form.roles,
      auxAttrs: form.auxAttrs.filter((a) => a !== form.mainAttr)
    })
    ElMessage.success('已保存')
    drawer.value = false
    load()
  } finally {
    saving.value = false
  }
}

async function doPublish(row: Textbook) {
  await ElMessageBox.confirm('发布后学员端可见，确认上线？', '上线确认', { type: 'info' })
  await publishTextbook(row.id)
  ElMessage.success('已上线')
  load()
}
async function doOffline(row: Textbook) {
  await ElMessageBox.confirm('下架后学员端不可见，确认下架？', '下架确认', { type: 'warning' })
  await offlineTextbook(row.id)
  ElMessage.success('已下架')
  load()
}

onMounted(load)
</script>

<template>
  <div class="page-card">
    <div class="page-header">
      <PageBack />
      <div class="ph-main">
        <h3 class="page-title">教材管理</h3>
        <p class="page-desc">
          审核通过的素材会自动生成教材草稿；设置六维分类（道法术器势心）与适配角色后即可发布上线
        </p>
      </div>
      <el-button :icon="'Refresh'" @click="load">刷新</el-button>
    </div>

    <div class="toolbar">
      <el-select v-model="query.mainAttr" placeholder="全部属性" clearable style="width: 130px" @change="load">
        <el-option v-for="a in ATTR_OPTIONS" :key="a.value" :label="a.label" :value="a.value" />
      </el-select>
      <el-select v-model="query.roleCode" placeholder="全部角色" clearable style="width: 140px" @change="load">
        <el-option v-for="r in ROLE_OPTIONS" :key="r.value" :label="r.label" :value="r.value" />
      </el-select>
      <el-select v-model="query.difficulty" placeholder="全部难度" clearable style="width: 130px" @change="load">
        <el-option v-for="d in DIFF_OPTIONS" :key="d.value" :label="d.label" :value="d.value" />
      </el-select>
      <el-select v-model="query.status" placeholder="全部状态" clearable style="width: 120px" @change="load">
        <el-option label="已上线" :value="1" />
        <el-option label="草稿/下架" :value="0" />
      </el-select>
    </div>

    <el-table v-loading="loading" :data="rows" border stripe>
      <el-table-column prop="id" label="ID" width="80" />
      <el-table-column prop="title" label="教材名称" min-width="240" show-overflow-tooltip>
        <template #default="{ row }">
          <span class="tlink" :title="`点击浏览：${row.title}`" @click="browse(row)">{{ row.title }}</span>
        </template>
      </el-table-column>
      <el-table-column label="六维属性" width="110">
        <template #default="{ row }">
          <el-tag type="warning" size="small">{{ ATTR_LABELS[row.mainAttr] ?? row.mainAttr }}</el-tag>
        </template>
      </el-table-column>
      <el-table-column label="难度" width="90">
        <template #default="{ row }">{{ DIFFICULTY_LABELS[row.difficulty] ?? row.difficulty }}</template>
      </el-table-column>
      <el-table-column label="来源素材" width="100">
        <template #default="{ row }">#{{ row.sourceMaterialId ?? '-' }}</template>
      </el-table-column>
      <el-table-column label="状态" width="110">
        <template #default="{ row }">
          <el-tag :type="row.status === 1 ? 'success' : 'info'" size="small">
            {{ row.status === 1 ? '已上线' : '草稿/下架' }}
          </el-tag>
        </template>
      </el-table-column>
      <el-table-column label="操作" :width="canEdit ? 250 : 130" fixed="right">
        <template #default="{ row }">
          <el-button link type="primary" :icon="'View'" @click="browse(row)">浏览</el-button>
          <template v-if="canEdit">
            <el-button link type="primary" @click="openEdit(row)">分类编辑</el-button>
            <el-button v-if="row.status === 0" link type="success" @click="doPublish(row)">上线</el-button>
            <el-button v-else link type="danger" @click="doOffline(row)">下架</el-button>
          </template>
          <span v-else class="readonly-tip">只读</span>
        </template>
      </el-table-column>
    </el-table>

    <el-pagination
      v-model:current-page="query.page" v-model:page-size="query.size" :total="total"
      :page-sizes="[10, 20, 50]" layout="total, sizes, prev, pager, next"
      style="margin-top: 16px; justify-content: flex-end" @change="load"
    />

    <el-drawer v-model="drawer" title="教材分类编辑" size="520px">
      <el-form v-if="detail" label-width="100px">
        <el-form-item label="教材名称">
          <el-input v-model="form.title" />
        </el-form-item>
        <el-form-item label="简介">
          <el-input v-model="form.description" type="textarea" :rows="3" maxlength="500" show-word-limit />
        </el-form-item>

        <el-divider content-position="left">六维分类（道法术器势心）</el-divider>
        <el-form-item label="主属性" required>
          <el-radio-group v-model="form.mainAttr">
            <el-radio-button v-for="a in ATTR_OPTIONS" :key="a.value" :value="a.value">
              {{ a.label }}
            </el-radio-button>
          </el-radio-group>
        </el-form-item>
        <el-form-item label="辅助标签">
          <el-checkbox-group v-model="form.auxAttrs">
            <el-checkbox v-for="a in ATTR_OPTIONS" :key="a.value" :value="a.value"
                         :disabled="a.value === form.mainAttr">
              {{ a.label }}
            </el-checkbox>
          </el-checkbox-group>
        </el-form-item>

        <el-divider content-position="left">适配与难度</el-divider>
        <el-form-item label="适配角色" required>
          <el-checkbox-group v-model="form.roles">
            <el-checkbox v-for="r in ROLE_OPTIONS" :key="r.value" :value="r.value">
              {{ r.label }}
            </el-checkbox>
          </el-checkbox-group>
        </el-form-item>
        <el-form-item label="难度">
          <el-radio-group v-model="form.difficulty">
            <el-radio-button v-for="d in DIFF_OPTIONS" :key="d.value" :value="d.value">
              {{ d.label }}
            </el-radio-button>
          </el-radio-group>
        </el-form-item>
        <el-form-item label="时长(分钟)">
          <el-input-number v-model="form.duration" :min="0" :max="9999" controls-position="right" />
        </el-form-item>

        <el-divider content-position="left">查看权限</el-divider>
        <el-form-item label="权限">
          <el-radio-group v-model="form.viewPermission">
            <el-radio value="all">全员可见</el-radio>
            <el-radio value="role">按角色</el-radio>
            <el-radio value="password">密码访问</el-radio>
          </el-radio-group>
        </el-form-item>
        <el-form-item v-if="form.viewPermission === 'password'" label="访问密码">
          <el-input v-model="form.accessPassword" placeholder="设置访问密码" />
        </el-form-item>

        <el-alert type="info" :closable="false" show-icon
                  title="发布前必须至少选择 1 个适配角色，否则后端会拒绝上线" />
      </el-form>
      <template #footer>
        <el-button @click="drawer = false">取消</el-button>
        <el-button type="primary" :loading="saving" @click="save">保存</el-button>
      </template>
    </el-drawer>

    <!-- 教材浏览：原件在线预览 + 教材信息 + 章节大纲 -->
    <TextbookViewer v-model="viewerVisible" :textbook-id="viewingId" />
  </div>
</template>

<style scoped>
.readonly-tip { color: #94a3b8; font-size: 12px; }
.tlink { cursor: pointer; }
.tlink:hover { color: #0f766e; text-decoration: underline; }
</style>
