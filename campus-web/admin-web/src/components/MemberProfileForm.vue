<script setup lang="ts">
import { reactive, ref, watch } from 'vue'
import { ElMessage } from 'element-plus'
import { memberCenterFilters, updateMemberProfile, type MemberCard } from '@/api/memberCenter'
import { uploadMemberAvatar, uploadMyAvatar } from '@/api/member'

/**
 * 会员档案编辑表单（弹窗）。
 * 会员简介页、个人中心「我的资料」共用；本人或管理员均可保存。
 */
const props = defineProps<{ modelValue: boolean; member: MemberCard | null }>()
const emit = defineEmits<{
  (e: 'update:modelValue', v: boolean): void
  (e: 'saved'): void
}>()

const INDUSTRIES = ['互联网/软件', '教育/培训', '消费/零售', '制造/硬件', '医疗/健康',
  '金融/投资', '文化传媒', '能源/环保', '餐饮/生活服务', '其他']

const saving = ref(false)
const avatarUploading = ref(false)
const stages = ref<{ code: string; name: string }[]>([])
const form = reactive<Record<string, any>>({})

const visible = ref(props.modelValue)
watch(() => props.modelValue, (v) => { visible.value = v; if (v) fill() })
watch(visible, (v) => emit('update:modelValue', v))

function fill() {
  const c = props.member
  if (!c) return
  Object.assign(form, {
    avatar: c.avatar ?? '', photo: c.photo ?? '', nickname: c.nickname ?? '',
    gender: c.gender ?? 'unknown', birthday: c.birthday ?? '', workYears: c.workYears ?? undefined,
    title: c.title ?? '', industry: c.industry ?? '', startupStage: c.startupStage ?? '',
    company: c.company ?? '', position: c.position ?? '', companyIntro: c.companyIntro ?? '',
    school: c.school ?? '', city: c.city ?? '', headline: c.headline ?? '', intro: c.intro ?? '',
    expertise: c.expertise ?? '', offer: c.offer ?? '', need: c.need ?? '', tags: c.tags ?? '',
    wechat: c.wechat ?? '', website: c.website ?? '', phone: c.phone ?? '', email: c.email ?? ''
  })
}

/** 头像上传：本人走 /me/avatar，管理员代改走 /{id}/avatar，上传即写库 */
async function onAvatarPick(uf: any) {
  const file = uf?.raw as File | undefined
  if (!file) return
  if (!file.type.startsWith('image/')) return ElMessage.warning('请选择图片文件')
  if (file.size > 5 * 1024 * 1024) return ElMessage.warning('图片不得超过 5MB')
  const c = props.member
  if (!c) return
  avatarUploading.value = true
  try {
    const r = c.self ? await uploadMyAvatar(file) : await uploadMemberAvatar(c.id, file)
    form.avatar = r.url
    ElMessage.success('头像已更新')
  } finally {
    avatarUploading.value = false
  }
}

async function ensureFilters() {
  if (stages.value.length) return
  const f = await memberCenterFilters()
  stages.value = f.stages
}

async function save() {
  if (!props.member) return
  saving.value = true
  try {
    await updateMemberProfile(props.member.id, { ...form })
    ElMessage.success('资料已保存')
    visible.value = false
    emit('saved')
  } finally {
    saving.value = false
  }
}

ensureFilters()
</script>

<template>
  <el-dialog v-model="visible" title="编辑会员资料" width="760px" top="6vh" append-to-body>
    <el-form label-width="90px" label-position="right">
      <div class="grp">形象与基本</div>
      <el-row :gutter="12">
        <el-col :span="12">
          <el-form-item label="头像">
            <div class="avatar-pick">
              <img v-if="form.avatar" :src="form.avatar" class="avatar-preview" alt="" />
              <span v-else class="avatar-preview fallback">未上传</span>
              <el-upload :show-file-list="false" :auto-upload="false" accept="image/*"
                         :on-change="onAvatarPick" :disabled="avatarUploading">
                <el-button size="small" :icon="'Picture'" :loading="avatarUploading">上传头像</el-button>
              </el-upload>
            </div>
          </el-form-item>
        </el-col>
        <el-col :span="12"><el-form-item label="形象照"><el-input v-model="form.photo" placeholder="项目/团队照片 URL" /></el-form-item></el-col>
        <el-col :span="12"><el-form-item label="昵称"><el-input v-model="form.nickname" maxlength="32" /></el-form-item></el-col>
        <el-col :span="12">
          <el-form-item label="性别">
            <el-select v-model="form.gender" style="width: 100%">
              <el-option label="未填" value="unknown" /><el-option label="男" value="male" /><el-option label="女" value="female" />
            </el-select>
          </el-form-item>
        </el-col>
        <el-col :span="12"><el-form-item label="生日">
          <el-date-picker v-model="form.birthday" type="date" value-format="YYYY-MM-DD" style="width: 100%" />
        </el-form-item></el-col>
        <el-col :span="12"><el-form-item label="从业年限">
          <el-input-number v-model="form.workYears" :min="0" :max="60" style="width: 100%" />
        </el-form-item></el-col>
      </el-row>

      <div class="grp">职业与项目</div>
      <el-form-item label="对外头衔"><el-input v-model="form.title" maxlength="64" placeholder="如：商业模式教练 · 连续创业者" /></el-form-item>
      <el-row :gutter="12">
        <el-col :span="12"><el-form-item label="所属行业">
          <el-select v-model="form.industry" filterable allow-create style="width: 100%">
            <el-option v-for="i in INDUSTRIES" :key="i" :label="i" :value="i" />
          </el-select>
        </el-form-item></el-col>
        <el-col :span="12"><el-form-item label="创业阶段">
          <el-select v-model="form.startupStage" clearable style="width: 100%">
            <el-option v-for="s in stages" :key="s.code" :label="s.name" :value="s.code" />
          </el-select>
        </el-form-item></el-col>
        <el-col :span="12"><el-form-item label="公司/项目"><el-input v-model="form.company" maxlength="128" /></el-form-item></el-col>
        <el-col :span="12"><el-form-item label="职位"><el-input v-model="form.position" maxlength="64" /></el-form-item></el-col>
        <el-col :span="12"><el-form-item label="城市"><el-input v-model="form.city" maxlength="64" /></el-form-item></el-col>
        <el-col :span="12"><el-form-item label="毕业院校"><el-input v-model="form.school" maxlength="128" /></el-form-item></el-col>
      </el-row>
      <el-form-item label="项目简介"><el-input v-model="form.companyIntro" type="textarea" :rows="2" maxlength="500" show-word-limit /></el-form-item>

      <div class="grp">简介与资源</div>
      <el-form-item label="一句话介绍"><el-input v-model="form.headline" maxlength="64" show-word-limit placeholder="名片标语，40 字以内最佳" /></el-form-item>
      <el-form-item label="个人介绍"><el-input v-model="form.intro" type="textarea" :rows="4" maxlength="1000" show-word-limit /></el-form-item>
      <el-form-item label="擅长领域"><el-input v-model="form.expertise" placeholder="逗号分隔，如：商业模式设计,团队搭建" /></el-form-item>
      <el-form-item label="可提供资源"><el-input v-model="form.offer" placeholder="逗号分隔" /></el-form-item>
      <el-form-item label="需要的资源"><el-input v-model="form.need" placeholder="逗号分隔" /></el-form-item>
      <el-form-item label="个人标签"><el-input v-model="form.tags" placeholder="逗号分隔，如：AI,校园创业" /></el-form-item>

      <div class="grp">联系方式</div>
      <el-row :gutter="12">
        <el-col :span="12"><el-form-item label="微信"><el-input v-model="form.wechat" maxlength="64" /></el-form-item></el-col>
        <el-col :span="12"><el-form-item label="手机"><el-input v-model="form.phone" maxlength="32" /></el-form-item></el-col>
        <el-col :span="12"><el-form-item label="邮箱"><el-input v-model="form.email" maxlength="128" /></el-form-item></el-col>
        <el-col :span="12"><el-form-item label="主页链接"><el-input v-model="form.website" maxlength="255" /></el-form-item></el-col>
      </el-row>
    </el-form>
    <template #footer>
      <el-button @click="visible = false">取消</el-button>
      <el-button type="primary" :loading="saving" @click="save">保存资料</el-button>
    </template>
  </el-dialog>
</template>

<style scoped>
.avatar-pick { display: flex; align-items: center; gap: 10px; }
.avatar-preview { width: 52px; height: 52px; border-radius: 50%; object-fit: cover; border: 1px solid var(--c-border); }
.avatar-preview.fallback {
  display: grid; place-items: center; background: #f1f5f9; color: #94a3b8; font-size: 11px;
}
.grp {
  font-size: 13px; font-weight: 600; color: var(--c-primary); margin: 6px 0 12px;
  padding-left: 8px; border-left: 3px solid var(--c-primary);
}
</style>
