<script setup lang="ts">
import { onMounted, reactive, ref } from 'vue'
import { useRouter } from 'vue-router'
import { ElMessage, type FormInstance, type FormRules } from 'element-plus'
import { memberTeams, registerMember, type Team } from '@/api/member'

const router = useRouter()
const teams = ref<Team[]>([])
const formRef = ref<FormInstance>()
const submitting = ref(false)
const done = ref<{ applyId: number; message: string } | null>(null)

const form = reactive({
  username: '',
  password: '',
  confirm: '',
  realName: '',
  phone: '',
  email: '',
  teamCode: '',
  company: '',
  position: '',
  city: '',
  reason: '',
  agree: false,
})

const rules: FormRules = {
  username: [
    { required: true, message: '请填写登录账号', trigger: 'blur' },
    { pattern: /^[a-zA-Z][a-zA-Z0-9_]{3,19}$/, message: '4-20 位字母数字下划线，且以字母开头', trigger: 'blur' },
  ],
  password: [
    { required: true, message: '请设置密码', trigger: 'blur' },
    { min: 8, message: '密码至少 8 位', trigger: 'blur' },
  ],
  confirm: [
    { required: true, message: '请再次输入密码', trigger: 'blur' },
    {
      validator: (_r, v, cb) => (v === form.password ? cb() : cb(new Error('两次输入不一致'))),
      trigger: 'blur',
    },
  ],
  realName: [{ required: true, message: '请填写真实姓名', trigger: 'blur' }],
  phone: [
    { required: true, message: '请填写手机号', trigger: 'blur' },
    { pattern: /^1[3-9]\d{9}$/, message: '手机号格式不正确', trigger: 'blur' },
  ],
  teamCode: [{ required: true, message: '请选择申请加入的团', trigger: 'change' }],
  reason: [{ required: true, message: '请简单介绍自己，便于审核', trigger: 'blur' }],
}

const TEAM_COLORS: Record<string, string> = {
  coach: 'var(--c-primary)', teacher: '#7c3aed', talent: '#059669', traffic: '#ea580c', decision: '#db2777'
}

async function submit() {
  if (!formRef.value) return
  const ok = await formRef.value.validate().catch(() => false)
  if (!ok) return
  if (!form.agree) { ElMessage.warning('请先阅读并同意入会须知'); return }
  submitting.value = true
  try {
      const res = await registerMember({
        username: form.username,
        password: form.password,
        realName: form.realName,
        phone: form.phone,
        email: form.email || undefined,
        teamCode: form.teamCode,
        company: form.company || undefined,
        position: form.position || undefined,
        city: form.city || undefined,
        reason: form.reason,
      })
    done.value = { applyId: res.applyId, message: res.message }
  } finally {
    submitting.value = false
  }
}

onMounted(async () => {
  const t = await memberTeams()
  teams.value = t.teams
})
</script>

<template>
  <div class="reg-page">
    <div class="reg-card">
      <div class="reg-brand">
        <span class="mark">创</span>
        <div>
          <div class="t">训练营知识库 · 会员注册</div>
          <div class="s">加入五个团之一，获取教材、课程与项目资源</div>
        </div>
      </div>

      <template v-if="!done">
        <el-form ref="formRef" :model="form" :rules="rules" label-position="top" class="reg-form">
          <div class="sec-title">① 选择加入的团</div>
          <div class="team-pick">
            <div v-for="t in teams" :key="t.code" class="team-opt"
                 :class="{ sel: form.teamCode === t.code }"
                 :style="{ '--tc': TEAM_COLORS[t.code] }" @click="form.teamCode = t.code">
              <div class="to-name">{{ t.name }}</div>
              <div class="to-desc">{{ t.desc }}</div>
            </div>
          </div>

          <div class="sec-title">② 账号信息</div>
          <el-row :gutter="12">
            <el-col :span="12">
              <el-form-item label="登录账号" prop="username">
                <el-input v-model="form.username" placeholder="字母开头，4-20 位" />
              </el-form-item>
            </el-col>
            <el-col :span="12">
              <el-form-item label="真实姓名" prop="realName">
                <el-input v-model="form.realName" />
              </el-form-item>
            </el-col>
            <el-col :span="12">
              <el-form-item label="密码" prop="password">
                <el-input v-model="form.password" type="password" show-password placeholder="至少 8 位" />
              </el-form-item>
            </el-col>
            <el-col :span="12">
              <el-form-item label="确认密码" prop="confirm">
                <el-input v-model="form.confirm" type="password" show-password />
              </el-form-item>
            </el-col>
            <el-col :span="12">
              <el-form-item label="手机号" prop="phone">
                <el-input v-model="form.phone" />
              </el-form-item>
            </el-col>
            <el-col :span="12">
              <el-form-item label="邮箱">
                <el-input v-model="form.email" />
              </el-form-item>
            </el-col>
          </el-row>

          <div class="sec-title">③ 个人资料（选填）</div>
          <el-row :gutter="12">
            <el-col :span="8"><el-form-item label="公司 / 项目"><el-input v-model="form.company" /></el-form-item></el-col>
            <el-col :span="8"><el-form-item label="职位"><el-input v-model="form.position" /></el-form-item></el-col>
            <el-col :span="8"><el-form-item label="城市"><el-input v-model="form.city" /></el-form-item></el-col>
          </el-row>
          <el-form-item label="自我介绍 / 申请理由" prop="reason">
            <el-input v-model="form.reason" type="textarea" :rows="3" maxlength="300" show-word-limit
                      placeholder="简单介绍你的背景、想加入训练营的目的，帮助管理员审核" />
          </el-form-item>

          <el-checkbox v-model="form.agree" class="agree">
            我已阅读并同意《入会须知》：注册信息将用于会员管理与课程服务，审核通过后开通登录
          </el-checkbox>

          <div class="reg-actions">
            <el-button @click="router.push('/login')">返回登录</el-button>
            <el-button type="primary" :loading="submitting" @click="submit">提交注册申请</el-button>
          </div>
        </el-form>
      </template>

      <div v-else class="done-box">
        <el-result icon="success" title="申请已提交" :sub-title="done.message" />
        <div class="done-tip">
          申请编号 #{{ done.applyId }}
          <br />审核通常在 1 个工作日内完成，通过后即可用你设置的账号密码登录。
        </div>
        <el-button type="primary" @click="router.push('/login')">前往登录</el-button>
      </div>
    </div>
  </div>
</template>

<style scoped>
.reg-page {
  min-height: 100vh; display: grid; place-items: center; padding: 32px 16px;
  background: linear-gradient(135deg, #0f172a 0%, #312e81 60%, var(--c-primary) 100%);
}
.reg-card { width: 820px; max-width: 100%; background: #fff; border-radius: 14px; padding: 28px 32px; }
.reg-brand { display: flex; gap: 12px; align-items: center; margin-bottom: 8px; }
.mark {
  width: 40px; height: 40px; border-radius: 10px; background: var(--c-primary); color: #fff;
  display: grid; place-items: center; font-weight: 700; font-size: 18px;
}
.reg-brand .t { font-size: 18px; font-weight: 600; }
.reg-brand .s { font-size: 12px; color: var(--c-text-sub); }
.sec-title { font-size: 13px; font-weight: 600; margin: 16px 0 10px; padding-left: 8px; border-left: 3px solid var(--c-primary); }
.team-pick { display: grid; grid-template-columns: repeat(5, 1fr); gap: 10px; }
.team-opt {
  border: 1px solid var(--c-border); border-radius: 8px; padding: 10px; cursor: pointer;
  transition: all .18s;
}
.team-opt:hover { border-color: var(--tc); }
.team-opt.sel { border-color: var(--tc); background: color-mix(in srgb, var(--tc) 8%, #fff); box-shadow: 0 0 0 2px var(--tc); }
.to-name { font-size: 13px; font-weight: 600; color: var(--tc); }
.to-desc { font-size: 11px; color: #94a3b8; margin-top: 4px; line-height: 1.4; }
.agree { font-size: 12px; margin: 4px 0 12px; }
.reg-actions { display: flex; justify-content: flex-end; gap: 10px; }
.done-box { text-align: center; padding: 10px 0 4px; }
.done-tip { font-size: 13px; color: var(--c-text-sub); line-height: 1.8; margin-bottom: 14px; }
</style>
