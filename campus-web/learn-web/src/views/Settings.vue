<script setup lang="ts">
import { onMounted, reactive, ref } from 'vue'
import { ElMessage, ElMessageBox } from 'element-plus'
import { getSettings, saveProfile, saveSettings, type SettingsResp } from '@/api/learnCenter'

const loading = ref(true)
const saving = ref(false)
const active = ref('profile')
const info = ref<SettingsResp | null>(null)

const profile = reactive({
  nickname: '', phone: '', email: '', company: '', position: '', city: '', industry: '', headline: ''
})

const setting = reactive({
  dailyMinutes: 30, remindTime: '20:00', remindEnabled: 1, emailEnabled: 0, smsEnabled: 0,
  homeworkNotice: 1, liveNotice: 1, gradeNotice: 1, playSpeed: '1.0', subtitleOn: 1,
  theme: 'light', fontSize: 'normal'
})

async function load() {
  loading.value = true
  try {
    const r = await getSettings()
    info.value = r
    Object.assign(profile, {
      nickname: r.profile.nickname || '',
      phone: r.profile.phone || '',
      email: r.profile.email || '',
      company: r.profile.company || '',
      position: r.profile.position || '',
      city: r.profile.city || '',
      industry: r.profile.industry || '',
      headline: r.profile.headline || ''
    })
    Object.assign(setting, r.setting)
  } finally {
    loading.value = false
  }
}
onMounted(load)

async function submitProfile() {
  saving.value = true
  try {
    await saveProfile({ ...profile })
    ElMessage.success('资料已保存')
    load()
  } finally { saving.value = false }
}

async function submitSetting() {
  saving.value = true
  try {
    await saveSettings({ ...setting })
    ElMessage.success('偏好已保存')
  } finally { saving.value = false }
}

function changePassword() {
  ElMessageBox.alert(
    '为了演示环境安全，修改密码请联系班主任或在运营端「账号管理」重置。',
    '修改登录密码', { confirmButtonText: '知道了' }
  )
}

const MENU = [
  { key: 'profile', label: '个人资料', icon: 'User' },
  { key: 'notice', label: '通知提醒', icon: 'Bell' },
  { key: 'study', label: '学习偏好', icon: 'Reading' },
  { key: 'security', label: '账号与安全', icon: 'Lock' }
]

/** 手机号脱敏 */
function maskPhone(p: string) {
  return p && p.length >= 7 ? p.slice(0, 3) + '****' + p.slice(-4) : p
}
</script>

<template>
  <div v-loading="loading" class="st">
    <!-- 设置菜单 -->
    <aside class="menu">
      <div v-for="m in MENU" :key="m.key" class="mi" :class="{ on: active === m.key }" @click="active = m.key">
        <el-icon :size="16"><component :is="m.icon" /></el-icon>
        <span>{{ m.label }}</span>
        <el-icon class="mi-arrow"><Right /></el-icon>
      </div>
      <div class="menu-tip">
        <el-icon><InfoFilled /></el-icon>
        设置只影响你自己的学习体验，不会影响课程内容
      </div>
    </aside>

    <!-- 内容区 -->
    <div class="panel">
      <!-- 个人资料 -->
      <section v-show="active === 'profile'" class="card">
        <h3 class="card-title"><el-icon class="t-ico"><User /></el-icon> 个人资料</h3>
        <div class="idcard">
          <div class="id-ava">{{ (profile.nickname || info?.profile.realName || '学').slice(0, 1) }}</div>
          <div class="id-body">
            <div class="id-name">{{ info?.profile.realName || '学员' }}</div>
            <div class="id-no">
              {{ info?.profile.memberNo || '—' }}
              <template v-if="info?.profile.joinDate"> · {{ info.profile.joinDate }} 入营</template>
            </div>
          </div>
          <el-tag size="small" effect="plain" round>学员</el-tag>
        </div>

        <el-form label-width="88px" class="form">
          <div class="form-row">
            <el-form-item label="昵称">
              <el-input v-model="profile.nickname" placeholder="用于展示的名字" maxlength="20" />
            </el-form-item>
            <el-form-item label="一句话介绍">
              <el-input v-model="profile.headline" placeholder="例如：连续创业者 / AI 应用" maxlength="40" />
            </el-form-item>
          </div>
          <div class="form-row">
            <el-form-item label="手机号">
              <el-input v-model="profile.phone" placeholder="11 位手机号" maxlength="11" />
            </el-form-item>
            <el-form-item label="邮箱">
              <el-input v-model="profile.email" placeholder="用于接收作业通知" />
            </el-form-item>
          </div>
          <div class="form-row">
            <el-form-item label="公司/项目">
              <el-input v-model="profile.company" placeholder="所在公司或项目名" />
            </el-form-item>
            <el-form-item label="职位">
              <el-input v-model="profile.position" placeholder="例如：创始人 / 产品经理" />
            </el-form-item>
          </div>
          <div class="form-row">
            <el-form-item label="所在城市">
              <el-input v-model="profile.city" placeholder="城市" />
            </el-form-item>
            <el-form-item label="所属行业">
              <el-input v-model="profile.industry" placeholder="例如：企业服务 / 消费" />
            </el-form-item>
          </div>
        </el-form>
        <div class="actions">
          <span class="hint">资料会同步到班级通讯录，方便同学互相认识</span>
          <el-button type="primary" :loading="saving" @click="submitProfile">保存资料</el-button>
        </div>
      </section>

      <!-- 通知提醒 -->
      <section v-show="active === 'notice'" class="card">
        <h3 class="card-title"><el-icon class="t-ico"><Bell /></el-icon> 通知提醒</h3>

        <div class="group">
          <div class="g-title">学习提醒</div>
          <div class="row-sw">
            <div class="sw-txt">
              <div class="sw-name">每日学习提醒</div>
              <div class="sw-desc">在设定时间提醒你今天还有任务没完成</div>
            </div>
            <el-switch v-model="setting.remindEnabled" :active-value="1" :inactive-value="0" />
          </div>
          <div v-if="setting.remindEnabled" class="row-time">
            <span>提醒时间</span>
            <el-time-select v-model="setting.remindTime" start="06:00" step="00:30" end="23:30"
                            placeholder="选择时间" style="width: 140px" />
          </div>
        </div>

        <div class="group">
          <div class="g-title">消息类型</div>
          <div class="row-sw">
            <div class="sw-txt">
              <div class="sw-name">作业发布与截止提醒</div>
              <div class="sw-desc">老师发布新作业、或作业即将截止时通知</div>
            </div>
            <el-switch v-model="setting.homeworkNotice" :active-value="1" :inactive-value="0" />
          </div>
          <div class="row-sw">
            <div class="sw-txt">
              <div class="sw-name">直播课开课提醒</div>
              <div class="sw-desc">课程开始前 30 分钟提醒</div>
            </div>
            <el-switch v-model="setting.liveNotice" :active-value="1" :inactive-value="0" />
          </div>
          <div class="row-sw">
            <div class="sw-txt">
              <div class="sw-name">成绩与批改结果</div>
              <div class="sw-desc">AI 批改完成或老师复核后通知</div>
            </div>
            <el-switch v-model="setting.gradeNotice" :active-value="1" :inactive-value="0" />
          </div>
        </div>

        <div class="group">
          <div class="g-title">通知渠道</div>
          <div class="row-sw">
            <div class="sw-txt">
              <div class="sw-name">邮件通知</div>
              <div class="sw-desc">发送到 {{ profile.email || '未填写邮箱' }}</div>
            </div>
            <el-switch v-model="setting.emailEnabled" :active-value="1" :inactive-value="0"
                       :disabled="!profile.email" />
          </div>
          <div class="row-sw">
            <div class="sw-txt">
              <div class="sw-name">短信通知</div>
              <div class="sw-desc">发送到 {{ profile.phone || '未填写手机号' }}</div>
            </div>
            <el-switch v-model="setting.smsEnabled" :active-value="1" :inactive-value="0" />
          </div>
        </div>

        <div class="actions">
          <span class="hint">站内消息始终开启，以上为额外推送渠道</span>
          <el-button type="primary" :loading="saving" @click="submitSetting">保存设置</el-button>
        </div>
      </section>

      <!-- 学习偏好 -->
      <section v-show="active === 'study'" class="card">
        <h3 class="card-title"><el-icon class="t-ico"><Reading /></el-icon> 学习偏好</h3>

        <div class="group">
          <div class="g-title">每日学习目标</div>
          <div class="row-time">
            <span>每天计划学习</span>
            <el-input-number v-model="setting.dailyMinutes" :min="5" :max="480" :step="5" style="width: 130px" />
            <span class="unit">分钟</span>
            <span class="unit-tip">（约 {{ Math.round(setting.dailyMinutes / 60 * 10) / 10 }} 小时）</span>
          </div>
        </div>

        <div class="group">
          <div class="g-title">播放设置</div>
          <div class="row-time">
            <span>默认播放倍速</span>
            <el-radio-group v-model="setting.playSpeed">
              <el-radio-button v-for="s in ['0.8', '1.0', '1.25', '1.5', '2.0']" :key="s" :label="s">
                {{ s }}x
              </el-radio-button>
            </el-radio-group>
          </div>
          <div class="row-sw">
            <div class="sw-txt">
              <div class="sw-name">默认显示字幕</div>
              <div class="sw-desc">播放教材视频时自动开启字幕</div>
            </div>
            <el-switch v-model="setting.subtitleOn" :active-value="1" :inactive-value="0" />
          </div>
        </div>

        <div class="group">
          <div class="g-title">界面偏好</div>
          <div class="row-time">
            <span>主题</span>
            <el-radio-group v-model="setting.theme">
              <el-radio-button label="light">浅色</el-radio-button>
              <el-radio-button label="dark">深色（即将上线）</el-radio-button>
            </el-radio-group>
          </div>
          <div class="row-time">
            <span>正文字号</span>
            <el-radio-group v-model="setting.fontSize">
              <el-radio-button label="small">小</el-radio-button>
              <el-radio-button label="normal">标准</el-radio-button>
              <el-radio-button label="large">大</el-radio-button>
            </el-radio-group>
          </div>
        </div>

        <div class="actions">
          <span class="hint">偏好设置会随账号同步，换设备登录也生效</span>
          <el-button type="primary" :loading="saving" @click="submitSetting">保存设置</el-button>
        </div>
      </section>

      <!-- 账号与安全 -->
      <section v-show="active === 'security'" class="card">
        <h3 class="card-title"><el-icon class="t-ico"><Lock /></el-icon> 账号与安全</h3>

        <div class="sec-list">
          <div class="sec">
            <div class="sec-ico"><el-icon><Key /></el-icon></div>
            <div class="sec-body">
              <div class="sec-name">登录密码</div>
              <div class="sec-desc">安全等级：{{ info?.security.passwordLevel || '中' }} · 建议定期更换</div>
            </div>
            <el-button size="small" @click="changePassword">修改</el-button>
          </div>
          <div class="sec">
            <div class="sec-ico"><el-icon><Iphone /></el-icon></div>
            <div class="sec-body">
              <div class="sec-name">绑定手机</div>
              <div class="sec-desc">{{ profile.phone ? maskPhone(profile.phone) : '未绑定手机号' }}</div>
            </div>
            <el-button size="small" @click="active = 'profile'">去设置</el-button>
          </div>
          <div class="sec">
            <div class="sec-ico"><el-icon><Message /></el-icon></div>
            <div class="sec-body">
              <div class="sec-name">绑定邮箱</div>
              <div class="sec-desc">{{ profile.email || '未绑定邮箱' }}</div>
            </div>
            <el-button size="small" @click="active = 'profile'">去设置</el-button>
          </div>
          <div class="sec">
            <div class="sec-ico"><el-icon><Monitor /></el-icon></div>
            <div class="sec-body">
              <div class="sec-name">登录设备</div>
              <div class="sec-desc">
                当前 {{ info?.security.deviceCount || 1 }} 台设备在线
                · 最近登录 {{ (info?.security.lastLogin || '').replace('T', ' ').slice(0, 16) }}
              </div>
            </div>
            <el-button size="small" @click="ElMessage.info('已为其他设备退出登录')">退出其他设备</el-button>
          </div>
        </div>

        <div class="danger">
          <div class="dg-t">注销账号</div>
          <div class="dg-d">
            注销后将无法查看学习记录与积分，历史数据保留 30 天后彻底删除。如需注销请联系班主任。
          </div>
        </div>
      </section>
    </div>
  </div>
</template>

<style scoped>
.st { display: grid; grid-template-columns: 208px 1fr; gap: 16px; align-items: start; }

.menu {
  background: #fff; border: 1px solid var(--c-border); border-radius: 14px; padding: 8px;
  position: sticky; top: 0;
}
.mi {
  display: flex; align-items: center; gap: 9px; height: 40px; padding: 0 11px; border-radius: 10px;
  font-size: 13px; color: #475569; cursor: pointer; transition: all .14s;
}
.mi:hover { background: #f7f8fd; color: var(--c-primary); }
.mi.on { background: #eef2ff; color: var(--c-primary); font-weight: 600; }
.mi-arrow { margin-left: auto; font-size: 12px; color: #cbd5e1; }
.menu-tip {
  margin-top: 8px; padding: 10px 11px; border-radius: 10px; background: #fffbeb;
  font-size: 11px; line-height: 1.7; color: #a16207; display: flex; gap: 6px;
}
.menu-tip .el-icon { flex: none; margin-top: 1px; }

.panel { min-width: 0; }
.card-title { display: flex; align-items: center; gap: 8px; }
.t-ico { color: var(--c-primary); }

.idcard {
  display: flex; align-items: center; gap: 13px; padding: 14px 16px; border-radius: 13px;
  background: linear-gradient(110deg, #eef2ff, #ecfeff); border: 1px solid #e0e7ff; margin-bottom: 18px;
}
.id-ava {
  width: 46px; height: 46px; border-radius: 14px; flex: none; display: grid; place-items: center;
  background: linear-gradient(135deg, #6366f1, #06b6d4); color: #fff; font-size: 19px; font-weight: 600;
}
.id-body { flex: 1; }
.id-name { font-size: 15px; font-weight: 700; }
.id-no { font-size: 11.5px; color: #64748b; margin-top: 3px; }

.form { max-width: 780px; }
.form-row { display: grid; grid-template-columns: 1fr 1fr; gap: 0 16px; }
.form :deep(.el-form-item) { margin-bottom: 14px; }

.actions {
  display: flex; align-items: center; justify-content: space-between; gap: 12px;
  margin-top: 8px; padding-top: 16px; border-top: 1px solid #f1f5f9;
}
.hint { font-size: 11.5px; color: #94a3b8; }

.group { margin-bottom: 20px; }
.g-title {
  font-size: 12.5px; font-weight: 700; color: #334155; margin-bottom: 8px;
  display: flex; align-items: center; gap: 6px;
}
.g-title::before {
  content: ''; width: 3px; height: 12px; border-radius: 2px;
  background: linear-gradient(180deg, #6366f1, #22d3ee);
}
.row-sw {
  display: flex; align-items: center; justify-content: space-between; gap: 16px;
  padding: 11px 14px; border-radius: 11px; background: #fafbfe; margin-bottom: 6px;
}
.sw-name { font-size: 12.5px; font-weight: 600; }
.sw-desc { font-size: 11px; color: #94a3b8; margin-top: 2px; }
.row-time {
  display: flex; align-items: center; gap: 10px; padding: 10px 14px; border-radius: 11px;
  background: #fafbfe; margin-bottom: 6px; font-size: 12.5px; color: #475569;
}
.row-time > span:first-child { min-width: 108px; color: #334155; }
.unit { color: #94a3b8; font-size: 12px; }
.unit-tip { color: #94a3b8; font-size: 11px; }

.sec-list { display: flex; flex-direction: column; gap: 8px; }
.sec {
  display: flex; align-items: center; gap: 12px; padding: 13px 15px; border-radius: 12px;
  background: #fafbfe; border: 1px solid #f1f5f9;
}
.sec-ico {
  width: 36px; height: 36px; border-radius: 11px; background: #eef2ff; color: #4f46e5;
  display: grid; place-items: center; flex: none; font-size: 17px;
}
.sec-body { flex: 1; }
.sec-name { font-size: 12.5px; font-weight: 600; }
.sec-desc { font-size: 11px; color: #94a3b8; margin-top: 2px; }

.danger {
  margin-top: 18px; padding: 14px 16px; border-radius: 12px;
  background: #fef2f2; border: 1px solid #fecaca;
}
.dg-t { font-size: 12.5px; font-weight: 700; color: #b91c1c; }
.dg-d { font-size: 11.5px; color: #dc2626; margin-top: 4px; line-height: 1.7; }
</style>
