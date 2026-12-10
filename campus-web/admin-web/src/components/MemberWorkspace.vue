<script setup lang="ts">
/**
 * 用户中心视图（「我的中心」整页）。
 * 两种使用方式：
 *  - mode="self"：当前登录人自助查看与维护自己的资料
 *  - mode="view"：会员管理员在会员管理中「浏览」某会员，看到与该会员本人完全一致的界面与字段
 * 两者共用同一套模板与字段，保证视角一致。
 */
import { computed, onMounted, ref, watch } from 'vue'
import { useRouter } from 'vue-router'
import { useUserStore } from '@/stores/user'
import { statsMy, type MyWorkbench } from '@/api/stats'
import {
  memberWorkspace, myMemberCard, type MemberCard, type MemberWorkspace
} from '@/api/memberCenter'
import MemberProfileForm from '@/components/MemberProfileForm.vue'

const props = withDefaults(defineProps<{ memberId?: number; mode?: 'self' | 'view' }>(), {
  mode: 'self'
})

const router = useRouter()
const user = useUserStore()

const loading = ref(false)
const mine = ref<MemberCard | null>(null)
const notice = ref('')
const editVisible = ref(false)

const account = ref<{
  realName?: string; roleName?: string; username?: string; memberNo?: string
  teamName?: string; levelName?: string; title?: string; statusText?: string; avatar?: string
}>({})
const perms = ref<{ code: string; name: string }[]>([])
const stats = ref<{ points?: number; rank?: number; materialTotal?: number; materialPassed?: number }>({})

const ROLE_NAMES: Record<string, string> = {
  admin: '平台管理员', auditor: '内容审核', coach: '创业教练',
  teacher: '讲师', talent: '讲师/助教', traffic: '流量运营', decision: '决策层'
}
const TEAM_COLORS: Record<string, string> = {
  coach: 'var(--c-primary)', teacher: '#7c3aed', talent: '#059669', traffic: '#ea580c', decision: '#db2777'
}

const teamColor = computed(() => TEAM_COLORS[mine.value?.teamCode ?? user.role ?? ''] ?? '#64748b')
const initial = computed(() => (mine.value?.nickname || account.value.realName || 'U').slice(0, 1))
const isView = computed(() => props.mode === 'view')

const PERM_LABELS: Record<string, string> = {
  'material:upload': '素材上传', 'material:audit': '素材审核',
  'textbook:publish': '教材发布', 'teach:all': '授课管理',
  'user:manage': '用户管理', 'member:manage': '会员管理', 'learn:study': '学员学习'
}
const permList = computed(() => perms.value.map((p) => ({ code: p.code, label: p.name || PERM_LABELS[p.code] || p.code })))

const MODAL_OVERLAY = { background: 'rgba(255,255,255,.22)', borderColor: 'transparent', color: '#fff' }

async function loadSelf() {
  loading.value = true
  try {
    try {
      const res = await myMemberCard()
      mine.value = res.member
      notice.value = res.message ?? ''
    } catch { /* 无档案时保留提示 */ }
    account.value = {
      realName: user.realName,
      roleName: ROLE_NAMES[user.role] ?? user.role,
      username: mine.value?.username,
      memberNo: mine.value?.memberNo,
      teamName: mine.value?.teamName ?? ROLE_NAMES[user.role],
      levelName: mine.value?.levelName,
      title: mine.value?.title,
      statusText: '在线',
      avatar: mine.value?.avatar
    }
    const raw: string[] = JSON.parse(localStorage.getItem('campus_perms') || '[]')
    perms.value = raw.map((c) => ({ code: c, name: PERM_LABELS[c] ?? c }))
    try {
      const s: MyWorkbench = await statsMy()
      stats.value = {
        points: s.myPoints ?? 0, rank: s.myRank ?? undefined,
        materialTotal: s.myMaterialTotal ?? 0, materialPassed: s.myMaterialPassed ?? 0
      }
    } catch { /* 无工作台数据的角色忽略 */ }
  } finally {
    loading.value = false
  }
}

async function loadView(id: number) {
  loading.value = true
  try {
    const d: MemberWorkspace = await memberWorkspace(id)
    mine.value = d.member
    account.value = {
      realName: d.account?.realName,
      roleName: d.account?.roleName ?? ROLE_NAMES[d.account?.roleCode ?? ''] ?? d.account?.roleCode,
      username: d.account?.username,
      memberNo: d.account?.memberNo ?? d.member?.memberNo,
      teamName: d.account?.teamName ?? d.member?.teamName,
      levelName: d.account?.levelName ?? d.member?.levelName,
      title: d.account?.title ?? d.member?.title,
      statusText: d.account?.statusText,
      avatar: d.member?.avatar ?? d.account?.avatar
    }
    perms.value = d.perms ?? []
    stats.value = d.stats ?? {}
  } finally {
    loading.value = false
  }
}

function reload() {
  if (isView.value && props.memberId) loadView(props.memberId)
  else loadSelf()
}

watch(() => props.memberId, () => reload())

onMounted(reload)

// 让父组件可主动刷新（如代为编辑后）
defineExpose({ reload })
</script>

<template>
  <div v-loading="loading" class="ws">
    <div v-if="isView" class="view-tip">
      <el-icon><View /></el-icon>
      <span>你正在以管理员身份浏览 <b>{{ account.realName || mine?.realName || '该会员' }}</b> 的用户中心，字段与其本人登录后所见完全一致</span>
      <el-button link type="primary" @click="editVisible = true" v-if="mine">代为编辑档案</el-button>
    </div>

    <el-row :gutter="16">
      <el-col :span="8">
        <!-- 账号卡 -->
        <div class="profile-card" :style="{ background: `linear-gradient(135deg, ${teamColor}, ${teamColor}cc)` }">
          <div class="avatar">
            <img v-if="account.avatar || mine?.avatar" :src="account.avatar || mine?.avatar" alt="" />
            <span v-else>{{ initial }}</span>
          </div>
          <div class="p-name">{{ account.realName || '—' }}</div>
          <div class="p-role">{{ account.title || account.roleName || '—' }}</div>
          <el-divider />
          <div class="p-row"><span class="k">登录账号</span><span>{{ account.username || '—' }}</span></div>
          <div class="p-row"><span class="k">所属团</span><span>{{ account.teamName || account.roleName || '—' }}</span></div>
          <div class="p-row"><span class="k">会员编号</span><span>{{ account.memberNo || '未建档' }}</span></div>
          <div class="p-row"><span class="k">会员等级</span><span>{{ account.levelName || '—' }}</span></div>
          <div class="p-row">
            <span class="k">账号状态</span>
            <el-tag size="small" effect="dark" :style="MODAL_OVERLAY">{{ account.statusText || '—' }}</el-tag>
          </div>
        </div>

        <!-- 非会员提示（仅本人视角） -->
        <div v-if="!mine && !isView" class="no-member">
          <el-icon color="#f59e0b" :size="20"><WarningFilled /></el-icon>
          <div>
            <div class="nm-title">当前账号还没有会员档案</div>
            <div class="nm-sub">{{ notice || '会员档案与账号一一对应，建档后即可维护个人资料与名片' }}</div>
            <div class="nm-actions">
              <el-button type="primary" size="small" @click="router.push('/register')">提交入会申请</el-button>
              <el-button size="small" @click="router.push('/member-center')">浏览会员主页</el-button>
            </div>
          </div>
        </div>
      </el-col>

      <el-col :span="16">
        <!-- 我的资料 -->
        <div class="card-block">
          <div class="blk-head">
            <h4>我的资料</h4>
            <el-button v-if="mine" type="primary" size="small" :icon="'Edit'" @click="editVisible = true">
              {{ isView ? '代为编辑' : '修改资料' }}
            </el-button>
          </div>

          <template v-if="mine">
            <div class="comp-row">
              <span class="comp-label">档案完整度</span>
              <el-progress :percentage="mine.completeness?.percent ?? 0" :stroke-width="8" style="flex: 1"
                           :status="(mine.completeness?.percent ?? 0) >= 80 ? 'success' : undefined" />
              <span class="comp-num">{{ mine.completeness?.percent ?? 0 }}%</span>
            </div>

            <div class="mlist">
              <div class="mrow"><span>一句话介绍</span><b>{{ mine.headline || '—' }}</b></div>
              <div class="mrow"><span>个人介绍</span><b class="ellipsis">{{ mine.intro || '—' }}</b></div>
              <div class="mrow">
                <span>擅长领域</span>
                <b>
                  <template v-if="mine.expertiseList?.length">
                    <el-tag v-for="e in mine.expertiseList" :key="e" size="small" effect="plain" class="tag-gap">{{ e }}</el-tag>
                  </template>
                  <template v-else>—</template>
                </b>
              </div>
              <div class="mrow"><span>行业 / 阶段</span><b>{{ mine.industry || '—' }}<template v-if="mine.stageName"> · {{ mine.stageName }}</template></b></div>
              <div class="mrow"><span>公司 / 职位</span><b>{{ mine.company || '—' }}<template v-if="mine.position"> · {{ mine.position }}</template></b></div>
              <div class="mrow"><span>城市 / 院校</span><b>{{ mine.city || '—' }}<template v-if="mine.school"> · {{ mine.school }}</template></b></div>
              <div class="mrow"><span>联系方式</span><b>{{ mine.wechat || mine.phone || '—' }}</b></div>
              <div class="mrow">
                <span>个人标签</span>
                <b>
                  <template v-if="mine.tagsList?.length">
                    <el-tag v-for="t in mine.tagsList" :key="t" size="small" type="info" effect="plain" class="tag-gap">{{ t }}</el-tag>
                  </template>
                  <template v-else>—</template>
                </b>
              </div>
            </div>

            <div class="more-actions">
              <el-button size="small" @click="router.push(`/member-center/${mine.id}`)">会员简介</el-button>
              <el-button size="small" @click="router.push(`/member-center/${mine.id}/detail`)">完整档案</el-button>
            </div>
          </template>
          <el-empty v-else description="该会员尚未完善档案" :image-size="64" />
        </div>

        <!-- 权限与数据 -->
        <div class="card-block">
          <h4>我的权限（{{ permList.length }}）</h4>
          <div class="perm-tags">
            <el-tag v-for="p in permList" :key="p.code" effect="plain">{{ p.label }}</el-tag>
            <span v-if="!permList.length" class="muted">暂无权限</span>
          </div>

          <el-divider />

          <h4>个人数据</h4>
          <div class="stat-grid">
            <div class="stat-box">
              <div class="n">{{ stats.points ?? 0 }}</div>
              <div class="l">我的积分</div>
            </div>
            <div class="stat-box">
              <div class="n">{{ stats.rank ?? '—' }}</div>
              <div class="l">月度排名</div>
            </div>
            <div class="stat-box">
              <div class="n">{{ stats.materialTotal ?? 0 }}</div>
              <div class="l">上传素材</div>
            </div>
            <div class="stat-box">
              <div class="n ok">{{ stats.materialPassed ?? 0 }}</div>
              <div class="l">已通过</div>
            </div>
          </div>

          <div class="quick">
            <el-button type="primary" plain size="small" @click="router.push('/workbench')">进入工作台</el-button>
            <el-button size="small" @click="router.push('/my-materials')">我的上传</el-button>
            <el-button size="small" @click="router.push('/member-center')">会员主页</el-button>
          </div>
        </div>
      </el-col>
    </el-row>

    <MemberProfileForm v-model="editVisible" :member="mine" @saved="reload" />
  </div>
</template>

<style scoped>
.ws { min-height: 200px; }
.view-tip {
  display: flex; align-items: center; gap: 8px; font-size: 12.5px; color: #92400e;
  background: #fffbeb; border: 1px dashed #fcd34d; border-radius: 8px; padding: 9px 14px; margin-bottom: 14px;
}
.view-tip .el-button { margin-left: auto; }

.profile-card { color: #fff; border-radius: 10px; padding: 24px; text-align: center; }
.avatar {
  width: 64px; height: 64px; border-radius: 50%; background: rgba(255,255,255,.2);
  display: grid; place-items: center; margin: 0 auto 10px; font-size: 26px; font-weight: 700;
  overflow: hidden;
}
.avatar img { width: 100%; height: 100%; object-fit: cover; }
.p-name { font-size: 18px; font-weight: 600; }
.p-role { font-size: 12px; opacity: .85; margin-top: 2px; }
.profile-card :deep(.el-divider) { border-color: rgba(255,255,255,.2); margin: 16px 0; }
.p-row { display: flex; justify-content: space-between; font-size: 13px; padding: 5px 4px; }
.p-row .k { opacity: .7; }

.no-member {
  display: flex; gap: 10px; margin-top: 14px; padding: 14px;
  background: #fffbeb; border: 1px dashed #fcd34d; border-radius: 10px;
}
.nm-title { font-size: 13.5px; font-weight: 600; }
.nm-sub { font-size: 12px; color: var(--c-text-sub); margin-top: 4px; line-height: 1.6; }
.nm-actions { margin-top: 10px; }

.card-block {
  background: #fff; border: 1px solid var(--c-border); border-radius: 10px;
  padding: 18px 20px; margin-bottom: 16px;
}
.card-block h4 { margin: 0 0 12px; font-size: 14px; }
.blk-head { display: flex; justify-content: space-between; align-items: center; margin-bottom: 12px; }
.blk-head h4 { margin: 0; }
.comp-row { display: flex; align-items: center; gap: 10px; margin-bottom: 14px; }
.comp-label { font-size: 12.5px; color: var(--c-text-sub); flex: none; }
.comp-num { font-size: 13px; font-weight: 600; color: var(--c-primary); width: 40px; text-align: right; }
.mlist { display: flex; flex-direction: column; gap: 8px; }
.mrow { display: flex; gap: 12px; font-size: 13px; align-items: flex-start; }
.mrow > span { width: 92px; flex: none; color: var(--c-text-sub); }
.mrow > b { font-weight: 500; flex: 1; min-width: 0; }
.ellipsis { display: -webkit-box; -webkit-line-clamp: 2; -webkit-box-orient: vertical; overflow: hidden; }
.tag-gap { margin-right: 6px; margin-bottom: 4px; }
.more-actions { margin-top: 14px; padding-top: 12px; border-top: 1px dashed var(--c-border); }
.perm-tags { display: flex; flex-wrap: wrap; gap: 8px; }
.muted { color: #94a3b8; font-size: 13px; }
.stat-grid { display: grid; grid-template-columns: repeat(4, 1fr); gap: 10px; }
.stat-box { background: #f8fafc; border: 1px solid var(--c-border); border-radius: 8px; padding: 12px; text-align: center; }
.stat-box .n { font-size: 20px; font-weight: 700; }
.stat-box .n.ok { color: #16a34a; }
.stat-box .l { font-size: 12px; color: var(--c-text-sub); margin-top: 2px; }
.quick { margin-top: 16px; }
</style>
