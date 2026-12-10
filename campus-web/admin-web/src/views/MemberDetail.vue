<script setup lang="ts">
import { computed, onMounted, ref } from 'vue'
import { useRoute, useRouter } from 'vue-router'
import { memberDetail, type MemberCard } from '@/api/memberCenter'

const route = useRoute()
const router = useRouter()
const loading = ref(true)
const m = ref<MemberCard | null>(null)

const TEAM_COLORS: Record<string, string> = {
  coach: 'var(--c-primary)', teacher: '#7c3aed', talent: '#059669', traffic: '#ea580c', decision: '#db2777'
}
const teamColor = computed(() => TEAM_COLORS[m.value?.teamCode ?? ''] ?? '#64748b')
const initial = computed(() => (m.value?.nickname || m.value?.realName || '?').slice(0, 1))

const GENDERS: Record<string, string> = { unknown: '未填', male: '男', female: '女' }
const STATUS: Record<string, string> = { ACTIVE: '正常', DISABLED: '已停用', PENDING: '待激活' }
const SOURCE: Record<string, string> = { ADMIN: '后台创建', SELF: '自助注册' }
const AUDIT: Record<string, { text: string; type: 'success' | 'warning' | 'info' | 'danger' }> = {
  PENDING: { text: '待审核', type: 'warning' },
  AUDITING: { text: '审核中', type: 'info' },
  PASSED: { text: '已通过', type: 'success' },
  REJECTED: { text: '已驳回', type: 'danger' }
}
const DIM: Record<string, string> = { dao: '道', fa: '法', shu: '术', qi: '器', shi: '势', xin: '心' }
const LEVEL: Record<string, string> = { primary: '初级', middle: '中级', high: '高级' }
const FILE_TYPE: Record<string, string> = { pdf: 'PDF', ppt: 'PPT', doc: '文档', img: '图片', audio: '音频', video: '视频' }

/** 账号状态：sys_user.status 为 1 正常 / 0 停用 */
const acctText = (v?: string | number) => {
  if (v === 1 || v === '1') return '正常'
  if (v === 0 || v === '0') return '已停用'
  return v ? String(v) : '—'
}

const fmtSize = (n?: number) => {  if (!n) return '0 B'
  const u = ['B', 'KB', 'MB', 'GB']
  let i = 0
  let v = n
  while (v >= 1024 && i < u.length - 1) { v /= 1024; i++ }
  return `${v.toFixed(i === 0 ? 0 : 1)} ${u[i]}`
}

onMounted(async () => {
  try {
    m.value = await memberDetail(Number(route.params.id))
  } finally {
    loading.value = false
  }
})
</script>

<template>
  <div v-loading="loading" class="detail-page">
    <el-empty v-if="!loading && !m" description="会员不存在或无权查看完整档案">
      <el-button type="primary" @click="router.push('/member-center')">返回会员主页</el-button>
    </el-empty>

    <template v-else-if="m">
      <!-- 头部 -->
      <div class="page-card head">
        <div class="head-left">
          <div class="av" :style="{ background: teamColor }">
            <img v-if="m.avatar" :src="m.avatar" alt="" />
            <span v-else>{{ initial }}</span>
          </div>
          <div>
            <div class="nm-row">
              <h3>{{ m.realName }}</h3>
              <span v-if="m.nickname" class="nick">@{{ m.nickname }}</span>
              <el-tag size="small" :style="{ color: teamColor, borderColor: teamColor + '55', background: teamColor + '12' }" effect="plain">
                {{ m.teamName }}
              </el-tag>
              <el-tag size="small" type="warning" effect="plain">{{ m.levelName }}</el-tag>
              <el-tag size="small" :type="m.status === 'ACTIVE' ? 'success' : 'info'" effect="plain">
                {{ STATUS[m.status ?? ''] ?? m.status }}
              </el-tag>
            </div>
            <p class="sub">{{ m.memberNo }} · {{ m.title || m.position || '—' }}
              <template v-if="m.company"> · {{ m.company }}</template>
            </p>
          </div>
        </div>
        <div class="head-actions">
          <el-button :icon="'Postcard'" @click="router.push(`/member-center/${m.id}`)">会员简介</el-button>
          <el-button text @click="router.push('/member-center')">返回主页</el-button>
        </div>
      </div>

      <!-- 贡献统计 -->
      <el-row :gutter="16" class="stats">
        <el-col :span="6"><div class="stat"><b>{{ m.contribution?.materialCount ?? 0 }}</b><span>贡献素材</span></div></el-col>
        <el-col :span="6"><div class="stat"><b>{{ m.contribution?.passedCount ?? 0 }}</b><span>审核通过</span></div></el-col>
        <el-col :span="6"><div class="stat"><b>{{ m.contribution?.pendingCount ?? 0 }}</b><span>待审核</span></div></el-col>
        <el-col :span="6"><div class="stat"><b>{{ m.points ?? 0 }}</b><span>累计积分</span></div></el-col>
      </el-row>

      <el-row :gutter="16">
        <el-col :span="12">
          <div class="page-card">
            <h4 class="blk">账号与组织</h4>
            <el-descriptions :column="1" size="small" border>
              <el-descriptions-item label="登录账号">{{ m.username || '—' }}</el-descriptions-item>
              <el-descriptions-item label="账号状态">
                {{ acctText(m.accountStatus) }}
              </el-descriptions-item>
              <el-descriptions-item label="所属团">{{ m.teamName }}（{{ m.teamCode }}）</el-descriptions-item>
              <el-descriptions-item label="会员来源">{{ SOURCE[m.source ?? ''] ?? (m.source || '—') }}</el-descriptions-item>
              <el-descriptions-item label="入会日期">{{ m.joinDate || '—' }}（已加入 {{ m.joinDays ?? 0 }} 天）</el-descriptions-item>
            </el-descriptions>
          </div>
        </el-col>
        <el-col :span="12">
          <div class="page-card">
            <h4 class="blk">基本信息</h4>
            <el-descriptions :column="1" size="small" border>
              <el-descriptions-item label="性别">{{ GENDERS[m.gender ?? 'unknown'] }}</el-descriptions-item>
              <el-descriptions-item label="生日">{{ m.birthday || '—' }}</el-descriptions-item>
              <el-descriptions-item label="从业年限">{{ m.workYears ? m.workYears + ' 年' : '—' }}</el-descriptions-item>
              <el-descriptions-item label="城市">{{ m.city || '—' }}</el-descriptions-item>
              <el-descriptions-item label="毕业院校">{{ m.school || '—' }}</el-descriptions-item>
            </el-descriptions>
          </div>
        </el-col>
      </el-row>

      <div class="page-card">
        <h4 class="blk">职业与项目</h4>
        <el-descriptions :column="2" size="small" border>
          <el-descriptions-item label="对外头衔">{{ m.title || '—' }}</el-descriptions-item>
          <el-descriptions-item label="所属行业">{{ m.industry || '—' }}</el-descriptions-item>
          <el-descriptions-item label="公司 / 项目">{{ m.company || '—' }}</el-descriptions-item>
          <el-descriptions-item label="职位">{{ m.position || '—' }}</el-descriptions-item>
          <el-descriptions-item label="创业阶段">{{ m.stageName || '—' }}</el-descriptions-item>
          <el-descriptions-item label="名片访问量">{{ m.viewCount ?? 0 }} 次</el-descriptions-item>
          <el-descriptions-item label="项目简介" :span="2">{{ m.companyIntro || '—' }}</el-descriptions-item>
        </el-descriptions>
      </div>

      <div class="page-card">
        <h4 class="blk">简介与资源</h4>
        <el-descriptions :column="1" size="small" border>
          <el-descriptions-item label="一句话介绍">{{ m.headline || '—' }}</el-descriptions-item>
          <el-descriptions-item label="个人介绍">
            <div class="pre">{{ m.intro || '—' }}</div>
          </el-descriptions-item>
          <el-descriptions-item label="擅长领域">
            <span v-if="m.expertiseList?.length" class="chips">
              <el-tag v-for="e in m.expertiseList" :key="e" size="small" effect="plain">{{ e }}</el-tag>
            </span>
            <span v-else>—</span>
          </el-descriptions-item>
          <el-descriptions-item label="可提供资源">{{ m.offer || '—' }}</el-descriptions-item>
          <el-descriptions-item label="需要的资源">{{ m.need || '—' }}</el-descriptions-item>
          <el-descriptions-item label="个人标签">
            <span v-if="m.tagsList?.length" class="chips">
              <el-tag v-for="t in m.tagsList" :key="t" size="small" type="info" effect="plain">{{ t }}</el-tag>
            </span>
            <span v-else>—</span>
          </el-descriptions-item>
        </el-descriptions>
      </div>

      <el-row :gutter="16">
        <el-col :span="12">
          <div class="page-card">
            <h4 class="blk">联系方式</h4>
            <el-descriptions :column="1" size="small" border>
              <el-descriptions-item label="手机">{{ m.phone || '—' }}</el-descriptions-item>
              <el-descriptions-item label="邮箱">{{ m.email || '—' }}</el-descriptions-item>
              <el-descriptions-item label="微信">{{ m.wechat || '—' }}</el-descriptions-item>
              <el-descriptions-item label="个人主页">{{ m.website || '—' }}</el-descriptions-item>
            </el-descriptions>
          </div>
        </el-col>
        <el-col :span="12">
          <div class="page-card">
            <h4 class="blk">档案完整度</h4>
            <div class="comp-row">
              <el-progress type="dashboard" :percentage="m.completeness?.percent ?? 0" :width="110"
                           :status="(m.completeness?.percent ?? 0) >= 80 ? 'success' : undefined" />
              <div class="comp-info">
                <div>已填写 <b>{{ m.completeness?.filled }}</b> / {{ m.completeness?.total }} 项关键信息</div>
                <div class="dim">素材总量：{{ fmtSize(m.contribution?.totalSize) }}</div>
                <div class="dim">推荐到主页：{{ m.featured ? '是' : '否' }}</div>
              </div>
            </div>
          </div>
        </el-col>
      </el-row>

      <div v-if="m.customFields?.length" class="page-card">
        <h4 class="blk">自定义扩展字段</h4>
        <el-descriptions :column="2" size="small" border>
          <el-descriptions-item v-for="f in m.customFields" :key="f.fieldId" :label="f.fieldName">
            <img v-if="f.fieldType === 'image' && f.value" :src="f.value" class="thumb" alt="" />
            <span v-else>{{ f.value || '—' }}</span>
          </el-descriptions-item>
        </el-descriptions>
      </div>

      <div class="page-card">
        <h4 class="blk">最近贡献的素材</h4>
        <el-table v-if="m.recentMaterials?.length" :data="m.recentMaterials" size="small">
          <el-table-column prop="title" label="素材标题" min-width="200" show-overflow-tooltip />
          <el-table-column label="类型" width="80">
            <template #default="{ row }">{{ FILE_TYPE[row.fileType] ?? row.fileType }}</template>
          </el-table-column>
          <el-table-column label="六维" width="110">
            <template #default="{ row }">
              <span v-if="row.mainAttr">{{ DIM[row.mainAttr] ?? row.mainAttr }}</span>
              <span v-else class="dim">未分类</span>
              <span v-if="row.level" class="dim"> · {{ LEVEL[row.level] ?? row.level }}</span>
            </template>
          </el-table-column>
          <el-table-column label="审核" width="90">
            <template #default="{ row }">
              <el-tag size="small" :type="AUDIT[row.auditStatus]?.type ?? 'info'" effect="plain">
                {{ AUDIT[row.auditStatus]?.text ?? row.auditStatus }}
              </el-tag>
            </template>
          </el-table-column>
          <el-table-column prop="createTime" label="提交时间" width="170" />
        </el-table>
        <el-empty v-else description="还没有贡献素材" :image-size="56" />
      </div>
    </template>
  </div>
</template>

<style scoped>
.detail-page { display: flex; flex-direction: column; gap: 16px; }
.head { display: flex; justify-content: space-between; align-items: center; gap: 16px; }
.head-left { display: flex; gap: 14px; align-items: center; }
.av {
  width: 52px; height: 52px; border-radius: 12px; color: #fff; display: grid; place-items: center;
  font-size: 20px; font-weight: 600; overflow: hidden; flex: none;
}
.av img { width: 100%; height: 100%; object-fit: cover; }
.nm-row { display: flex; align-items: center; gap: 8px; }
.nm-row h3 { margin: 0; font-size: 18px; }
.nick { font-size: 12.5px; color: var(--c-text-sub); }
.sub { margin: 4px 0 0; font-size: 12.5px; color: var(--c-text-sub); }
.head-actions { display: flex; gap: 8px; flex: none; }
.stats { margin-bottom: 0; }
.stat { background: #fff; border: 1px solid var(--c-border); border-radius: 10px; padding: 14px 16px; }
.stat b { display: block; font-size: 22px; color: var(--c-text); line-height: 1.2; }
.stat span { font-size: 12px; color: var(--c-text-sub); }
.blk {
  margin: 0 0 12px; font-size: 14px; font-weight: 600; padding-left: 8px;
  border-left: 3px solid var(--c-primary);
}
.pre { white-space: pre-wrap; line-height: 1.8; }
.chips { display: inline-flex; flex-wrap: wrap; gap: 6px; }
.dim { color: var(--c-text-sub); font-size: 12px; }
.comp-row { display: flex; align-items: center; gap: 20px; }
.comp-info { font-size: 13px; line-height: 2; }
.thumb { width: 56px; height: 56px; object-fit: cover; border-radius: 6px; }
</style>
