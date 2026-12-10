<script setup lang="ts">
import { computed, onMounted, reactive, ref } from 'vue'
import { useRoute, useRouter } from 'vue-router'
import { ElMessage, ElMessageBox, type FormInstance, type FormRules } from 'element-plus'
import {
  createLibrary, deleteLibrary, listLibraries, updateLibrary,
  type LibraryForm, type MaterialLibrary
} from '@/api/material'
import { useUserStore } from '@/stores/user'
import { formatSize } from '@/utils/format'

const route = useRoute()
const router = useRouter()
const user = useUserStore()

const loading = ref(false)
const libs = ref<MaterialLibrary[]>([])
const categories = ref<{ value: string; label: string }[]>([])
const query = reactive({ keyword: '', category: '', mine: false })

const CATEGORY_FALLBACK: Record<string, string> = {
  business: '商业模式', product: '产品技术', resource: '资源对接',
  case: '案例复盘', media: '媒体素材', other: '其他'
}
const catLabel = (c: string) =>
  categories.value.find((x) => x.value === c)?.label ?? CATEGORY_FALLBACK[c] ?? '其他'

const CAT_COLOR: Record<string, string> = {
  business: 'var(--c-primary)', product: '#7c3aed', resource: '#0891b2',
  case: '#16a34a', media: '#db2777', other: '#64748b'
}

/** 顶部统计（所有可见库汇总） */
const summary = computed(() => {
  const sum = { libs: libs.value.length, materials: 0, passed: 0, pending: 0, size: 0 }
  for (const l of libs.value) {
    sum.materials += Number(l.materialCount || 0)
    sum.passed += Number(l.passedCount || 0)
    sum.pending += Number(l.pendingCount || 0) + Number(l.auditingCount || 0)
    sum.size += Number(l.totalSize || 0)
  }
  return sum
})

async function load() {
  loading.value = true
  try {
    libs.value = await listLibraries({
      keyword: query.keyword || undefined,
      category: query.category || undefined,
      mine: query.mine || undefined
    })
  } finally {
    loading.value = false
  }
}

// ---------------- 新建 / 编辑素材库 ----------------
const dialogVisible = ref(false)
const editing = ref<MaterialLibrary | null>(null)
const formRef = ref<FormInstance>()
const saving = ref(false)
const form = reactive<LibraryForm>({
  name: '', description: '', category: 'business', ownerId: undefined, secretLevel: 'internal'
})
const rules: FormRules = {
  name: [{ required: true, message: '请输入素材库名称', trigger: 'blur' }]
}

function openCreate() {
  editing.value = null
  Object.assign(form, {
    name: '', description: '', category: 'business',
    ownerId: user.userId ?? undefined, secretLevel: 'internal'
  })
  dialogVisible.value = true
}

function openEdit(lib: MaterialLibrary) {
  editing.value = lib
  Object.assign(form, {
    name: lib.name, description: lib.description, category: lib.category,
    ownerId: lib.ownerId, secretLevel: lib.secretLevel
  })
  dialogVisible.value = true
}

async function save() {
  if (!formRef.value) return
  await formRef.value.validate(async (valid) => {
    if (!valid) return
    saving.value = true
    try {
      if (editing.value) {
        await updateLibrary(editing.value.id, { ...form })
        ElMessage.success('素材库已更新')
      } else {
        const res = await createLibrary({ ...form })
        ElMessage.success('素材库已创建，可以开始上传素材了')
        // 新建后自动进入该库的素材列表，形成「建库 → 上传 → 浏览」闭环
        router.push(`/libraries/${res.libraryId}`)
      }
      dialogVisible.value = false
      await load()
    } finally {
      saving.value = false
    }
  })
}

async function remove(lib: MaterialLibrary) {
  if (Number(lib.materialCount) > 0) {
    ElMessage.warning(`「${lib.name}」下还有 ${lib.materialCount} 个素材，请先移出素材再删除库`)
    return
  }
  await ElMessageBox.confirm(`确认删除空素材库「${lib.name}」？`, '提示', { type: 'warning' })
  await deleteLibrary(lib.id)
  ElMessage.success('已删除')
  await load()
}

const SECRET_LABELS: Record<string, string> = {
  public: '公开', internal: '内部', position: '按岗位'
}

onMounted(async () => {
  categories.value = Object.entries(CATEGORY_FALLBACK).map(([value, label]) => ({ value, label }))
  await load()
  // 从「素材上传」返回时带 ?create=1 直接弹新建框
  if (route.query.create === '1') openCreate()
})
</script>

<template>
  <div class="page-card">
    <div class="page-header">
      <PageBack />
      <div class="ph-main">
        <h3 class="page-title">素材库</h3>
        <p class="page-desc">
          素材库是素材的组织容器：一次训练营 / 一门课 / 一个专题建一个库，素材先入库、再在库内浏览
        </p>
      </div>
      <div class="head-actions">
        <el-button :icon="'UploadFilled'" @click="router.push('/materials')">
          上传素材
        </el-button>
        <el-button type="primary" :icon="'FolderAdd'" @click="openCreate">新建素材库</el-button>
      </div>
    </div>

    <!-- 汇总条 -->
    <div class="summary">
      <div class="sum-item">
        <div class="sum-num">{{ summary.libs }}</div>
        <div class="sum-label">素材库</div>
      </div>
      <div class="sum-item">
        <div class="sum-num">{{ summary.materials }}</div>
        <div class="sum-label">素材总数</div>
      </div>
      <div class="sum-item">
        <div class="sum-num ok">{{ summary.passed }}</div>
        <div class="sum-label">已通过审核</div>
      </div>
      <div class="sum-item">
        <div class="sum-num warn">{{ summary.pending }}</div>
        <div class="sum-label">待审 / 审核中</div>
      </div>
      <div class="sum-item">
        <div class="sum-num">{{ formatSize(summary.size) }}</div>
        <div class="sum-label">占用空间</div>
      </div>
    </div>

    <div class="toolbar">
      <el-input v-model="query.keyword" placeholder="搜索库名称 / 说明" clearable
                style="width: 240px" :prefix-icon="'Search'" @keyup.enter="load" @clear="load" />
      <el-select v-model="query.category" placeholder="全部分类" clearable style="width: 150px" @change="load">
        <el-option v-for="c in categories" :key="c.value" :label="c.label" :value="c.value" />
      </el-select>
      <el-checkbox v-model="query.mine" @change="load">只看我负责的库</el-checkbox>
      <el-button @click="load">刷新</el-button>
    </div>

    <el-empty v-if="!loading && libs.length === 0" description="还没有素材库，先建第一个库">
      <el-button type="primary" @click="openCreate">新建素材库</el-button>
    </el-empty>

    <div v-loading="loading" class="lib-grid">
      <div v-for="l in libs" :key="l.id" class="lib-card" @click="router.push(`/libraries/${l.id}`)">
        <div class="lib-top">
          <div class="lib-badge" :style="{ background: CAT_COLOR[l.category] ?? '#64748b' }">
            {{ (catLabel(l.category) || '库').slice(0, 1) }}
          </div>
          <div class="lib-title-wrap">
            <div class="lib-name">
              {{ l.name }}
              <span class="lib-code">{{ l.libCode }}</span>
            </div>
            <div class="lib-meta">
              {{ catLabel(l.category) }} · 负责人 {{ l.ownerName || '未指定' }} ·
              {{ SECRET_LABELS[l.secretLevel] ?? l.secretLevel }}
            </div>
          </div>
          <el-dropdown trigger="click" @command="(c: string) => c === 'edit' ? openEdit(l) : remove(l)">
            <el-button link :icon="'MoreFilled'" @click.stop />
            <template #dropdown>
              <el-dropdown-menu>
                <el-dropdown-item command="edit">编辑素材库</el-dropdown-item>
                <el-dropdown-item command="delete">删除素材库</el-dropdown-item>
              </el-dropdown-menu>
            </template>
          </el-dropdown>
        </div>

        <p class="lib-desc">{{ l.description || '暂无说明' }}</p>

        <div class="lib-stats">
          <div class="stat">
            <span class="stat-num">{{ l.materialCount }}</span>
            <span class="stat-label">素材</span>
          </div>
          <div class="stat">
            <span class="stat-num ok">{{ l.passedCount }}</span>
            <span class="stat-label">已通过</span>
          </div>
          <div class="stat">
            <span class="stat-num warn">{{ Number(l.pendingCount) + Number(l.auditingCount) }}</span>
            <span class="stat-label">待审核</span>
          </div>
          <div class="stat">
            <span class="stat-num bad">{{ l.rejectedCount }}</span>
            <span class="stat-label">已驳回</span>
          </div>
        </div>

        <div class="foot-actions">
          <el-button size="small" type="primary" plain :icon="'Upload'"
                     @click.stop="router.push(`/materials?libraryId=${l.id}`)">
            上传到本库
          </el-button>
          <el-button size="small" text type="primary" @click.stop="router.push(`/libraries/${l.id}`)">查看素材 →</el-button>
        </div>

        <div class="lib-foot">
          <div class="type-chips">
            <el-tag v-for="t in (l.typeDist || []).slice(0, 4)" :key="t.fileType" size="small" type="info" effect="plain">
              {{ (t.fileType || '').toUpperCase() }} {{ t.cnt }}
            </el-tag>
            <span v-if="!l.typeDist || l.typeDist.length === 0" class="empty-hint">尚未上传素材</span>
          </div>
          <span class="size">{{ formatSize(l.totalSize) }}</span>
        </div>
      </div>
    </div>

    <!-- 新建/编辑弹窗 -->
    <el-dialog v-model="dialogVisible" :title="editing ? '编辑素材库' : '新建素材库'" width="520px">
      <el-form ref="formRef" :model="form" :rules="rules" label-width="88px">
        <el-form-item label="库名称" prop="name">
          <el-input v-model="form.name" maxlength="100" show-word-limit
                    placeholder="如：2026 春季创业训练营 / 商业模式专题" />
        </el-form-item>
        <el-form-item label="库分类">
          <el-select v-model="form.category" style="width: 100%">
            <el-option v-for="c in categories" :key="c.value" :label="c.label" :value="c.value" />
          </el-select>
        </el-form-item>
        <el-form-item label="库说明">
          <el-input v-model="form.description" type="textarea" :rows="3" maxlength="300" show-word-limit
                    placeholder="说明素材范围、来源渠道、使用场景，便于团队协作" />
        </el-form-item>
        <el-form-item label="默认密级">
          <el-select v-model="form.secretLevel" style="width: 100%">
            <el-option label="公开" value="public" />
            <el-option label="内部" value="internal" />
            <el-option label="按岗位" value="position" />
          </el-select>
          <div class="tip">该库内新上传素材默认继承此密级</div>
        </el-form-item>
      </el-form>
      <template #footer>
        <el-button @click="dialogVisible = false">取消</el-button>
        <el-button type="primary" :loading="saving" @click="save">
          {{ editing ? '保存' : '创建并进入' }}
        </el-button>
      </template>
    </el-dialog>
  </div>
</template>

<style scoped>
.head-actions { display: flex; gap: 10px; }
.summary {
  display: grid; grid-template-columns: repeat(5, 1fr); gap: 12px;
  background: linear-gradient(135deg, #eff6ff 0%, #f8fafc 100%);
  border: 1px solid #e0e7ff; border-radius: var(--radius);
  padding: 14px 18px; margin: 16px 0;
}
.sum-item { text-align: center; }
.sum-num { font-size: 22px; font-weight: 700; color: #1e293b; line-height: 1.2; }
.sum-num.ok { color: #16a34a; }
.sum-num.warn { color: #d97706; }
.sum-label { font-size: 12px; color: var(--c-text-sub); margin-top: 2px; }

.lib-grid { display: grid; grid-template-columns: repeat(auto-fill, minmax(340px, 1fr)); gap: 16px; }
.lib-card {
  border: 1px solid var(--c-border); border-radius: var(--radius); padding: 16px;
  cursor: pointer; transition: all .18s ease; background: #fff;
  display: flex; flex-direction: column;
}
.lib-card:hover {
  border-color: var(--c-primary); box-shadow: 0 8px 22px rgba(79, 70, 229, .12);
  transform: translateY(-2px);
}
.lib-top { display: flex; align-items: flex-start; gap: 10px; }
.lib-badge {
  width: 38px; height: 38px; border-radius: 10px; color: #fff; flex: none;
  display: grid; place-items: center; font-size: 16px; font-weight: 600;
}
.lib-title-wrap { flex: 1; min-width: 0; }
.lib-name {
  font-size: 15px; font-weight: 600; color: #111827; line-height: 1.35;
  overflow: hidden; text-overflow: ellipsis; white-space: nowrap;
}
.lib-code {
  font-size: 11px; font-weight: 400; color: #94a3b8; margin-left: 6px;
  font-family: ui-monospace, Menlo, monospace;
}
.lib-meta { font-size: 12px; color: var(--c-text-sub); margin-top: 3px; }
.lib-desc {
  font-size: 12px; color: #6b7280; line-height: 1.6; margin: 10px 0;
  display: -webkit-box; -webkit-line-clamp: 2; -webkit-box-orient: vertical;
  overflow: hidden; min-height: 38px;
}
.lib-stats {
  display: grid; grid-template-columns: repeat(4, 1fr); gap: 6px;
  background: #f8fafc; border-radius: 8px; padding: 10px 6px;
}
.stat { text-align: center; }
.stat-num { display: block; font-size: 17px; font-weight: 700; color: #1e293b; }
.stat-num.ok { color: #16a34a; }
.stat-num.warn { color: #d97706; }
.stat-num.bad { color: #dc2626; }
.stat-label { font-size: 11px; color: var(--c-text-sub); }
.lib-foot {
  display: flex; align-items: center; justify-content: space-between;
  margin-top: 12px; gap: 8px;
}
.type-chips { display: flex; gap: 6px; flex-wrap: wrap; flex: 1; }
.empty-hint { font-size: 12px; color: #c0c4cc; }
.size { font-size: 12px; color: var(--c-text-sub); flex: none; }
.foot-actions { display: flex; gap: 8px; margin-top: 10px; padding-top: 10px; border-top: 1px dashed var(--c-border); }
.tip { font-size: 12px; color: #9ca3af; line-height: 1.6; }
@media (max-width: 900px) {
  .summary { grid-template-columns: repeat(2, 1fr); }
}
</style>
