<script setup lang="ts">
import { computed, onMounted, ref } from 'vue'
import { useRoute, useRouter } from 'vue-router'
import { incrMemberView, memberIntro, myMemberCard, type MemberCard } from '@/api/memberCenter'
import MemberProfileForm from '@/components/MemberProfileForm.vue'

const route = useRoute()
const router = useRouter()

const isMe = computed(() => route.path === '/member-center/me')
const memberId = computed(() => Number(route.params.id))

const loading = ref(true)
const card = ref<MemberCard | null>(null)
const emptyMsg = ref('')

const TEAM_COLORS: Record<string, string> = {
  coach: 'var(--c-primary)', teacher: '#7c3aed', talent: '#059669', traffic: '#ea580c', decision: '#db2777'
}
const teamColor = computed(() => TEAM_COLORS[card.value?.teamCode ?? ''] ?? '#64748b')
const initial = computed(() => (card.value?.nickname || card.value?.realName || '?').slice(0, 1))

async function load() {
  loading.value = true
  try {
    if (isMe.value) {
      const res = await myMemberCard()
      card.value = res.member
      emptyMsg.value = res.message ?? ''
    } else {
      card.value = await memberIntro(memberId.value)
      if (card.value && !card.value.self) incrMemberView(memberId.value).catch(() => {})
    }
  } finally {
    loading.value = false
  }
}

// ---------------- 编辑档案 ----------------
const editVisible = ref(false)
function openEdit() { editVisible.value = true }

onMounted(load)
</script>

<template>
  <div v-loading="loading" class="intro-page">
    <el-empty v-if="!loading && !card" :description="emptyMsg || '会员不存在'">
      <el-button type="primary" @click="router.push('/member-center')">返回会员主页</el-button>
      <el-button v-if="isMe" @click="router.push('/register')">去注册会员</el-button>
    </el-empty>

    <template v-else-if="card">
      <!-- 顶部名片头 -->
      <div class="banner" :style="{ background: `linear-gradient(120deg, ${teamColor}, ${teamColor}cc)` }">
        <div class="banner-inner">
          <div class="big-av">
            <img v-if="card.avatar" :src="card.avatar" alt="" />
            <span v-else>{{ initial }}</span>
          </div>
          <div class="banner-main">
            <div class="row1">
              <h2>{{ card.realName }}</h2>
              <span v-if="card.nickname" class="nick">@{{ card.nickname }}</span>
              <el-tag size="small" effect="dark" class="team-tag">{{ card.teamName }}</el-tag>
              <el-tag v-if="card.level !== 'normal'" size="small" type="warning" effect="dark">{{ card.levelName }}</el-tag>
            </div>
            <div class="row2">{{ card.title || card.position || '会员' }}<span v-if="card.company"> · {{ card.company }}</span></div>
            <div class="row3">{{ card.headline || '这位会员还没有写一句话介绍' }}</div>
            <div class="row4">
              <span v-if="card.city"><el-icon><Location /></el-icon>{{ card.city }}</span>
              <span v-if="card.industry"><el-icon><Briefcase /></el-icon>{{ card.industry }}</span>
              <span v-if="card.stageName"><el-icon><TrendCharts /></el-icon>{{ card.stageName }}</span>
              <span><el-icon><View /></el-icon>{{ card.viewCount ?? 0 }} 次浏览</span>
              <span><el-icon><Calendar /></el-icon>{{ card.joinDate || '—' }} 加入</span>
            </div>
          </div>
          <div class="banner-actions">
            <el-button v-if="card.canEdit" type="primary" :icon="'Edit'" @click="openEdit">编辑档案</el-button>
            <el-button v-if="card.canEdit" :icon="'Document'" @click="router.push(`/member-center/${card.id}/detail`)">
              会员详情
            </el-button>
            <el-button text class="back" @click="router.push('/member-center')">返回会员主页</el-button>
          </div>
        </div>
      </div>

      <el-row :gutter="16" class="body">
        <el-col :span="9">
          <!-- 名片信息 -->
          <div class="page-card">
            <h4 class="blk-title">名片信息</h4>
            <div class="kv"><span>会员编号</span><b>{{ card.memberNo }}</b></div>
            <div class="kv"><span>所属团</span><b>{{ card.teamName }}（{{ card.teamCode }}）</b></div>
            <div class="kv"><span>会员等级</span><b>{{ card.levelName }}</b></div>
            <div class="kv"><span>行业</span><b>{{ card.industry || '—' }}</b></div>
            <div class="kv"><span>创业阶段</span><b>{{ card.stageName || '—' }}</b></div>
            <div class="kv"><span>城市</span><b>{{ card.city || '—' }}</b></div>
            <div class="kv"><span>从业年限</span><b>{{ card.workYears ? card.workYears + ' 年' : '—' }}</b></div>
            <div class="kv"><span>毕业院校</span><b>{{ card.school || '—' }}</b></div>

            <el-divider />
            <h4 class="blk-title">联系方式</h4>
            <div class="kv"><span>微信</span><b>{{ card.wechat || '—' }}</b></div>
            <div class="kv"><span>手机</span><b>{{ card.phone || '—' }}</b></div>
            <div class="kv"><span>邮箱</span><b>{{ card.email || '—' }}</b></div>
            <div class="kv">
              <span>主页</span>
              <b v-if="card.website"><a :href="card.website" target="_blank" rel="noreferrer">{{ card.website }}</a></b>
              <b v-else>—</b>
            </div>

            <el-divider />
            <div class="comp-head">
              <h4 class="blk-title" style="margin: 0">档案完整度</h4>
              <span class="comp-val">{{ card.completeness?.percent ?? 0 }}%</span>
            </div>
            <el-progress :percentage="card.completeness?.percent ?? 0" :stroke-width="8"
                         :status="(card.completeness?.percent ?? 0) >= 80 ? 'success' : undefined" />
            <div class="comp-tip">
              已填写 {{ card.completeness?.filled ?? 0 }} / {{ card.completeness?.total ?? 12 }} 项关键信息
              <template v-if="card.canEdit && (card.completeness?.percent ?? 0) < 100">
                ，<el-button link type="primary" @click="openEdit">补充档案</el-button>
              </template>
            </div>
          </div>

          <!-- 数据 -->
          <div class="page-card">
            <h4 class="blk-title">会员数据</h4>
            <div class="mini-stats">
              <div><b>{{ card.contribution?.materialCount ?? 0 }}</b><span>贡献素材</span></div>
              <div><b>{{ card.contribution?.passedCount ?? 0 }}</b><span>已通过</span></div>
              <div><b>{{ card.points ?? 0 }}</b><span>积分</span></div>
              <div><b>{{ card.joinDays ?? 0 }}</b><span>加入天数</span></div>
            </div>
          </div>
        </el-col>

        <el-col :span="15">
          <!-- 个人介绍 -->
          <div class="page-card">
            <h4 class="blk-title">个人介绍</h4>
            <p v-if="card.intro" class="intro-text">{{ card.intro }}</p>
            <el-empty v-else description="还没有填写自我介绍" :image-size="56" />
          </div>

          <!-- 擅长领域 -->
          <div class="page-card">
            <h4 class="blk-title">擅长领域</h4>
            <div v-if="card.expertiseList?.length" class="chips">
              <span v-for="e in card.expertiseList" :key="e" class="chip" :style="{ borderColor: teamColor + '44', color: teamColor, background: teamColor + '0f' }">{{ e }}</span>
            </div>
            <el-empty v-else description="未填写" :image-size="48" />
          </div>

          <!-- 资源对接 -->
          <el-row :gutter="16">
            <el-col :span="12">
              <div class="page-card res">
                <h4 class="blk-title"><el-icon color="#16a34a"><Opportunity /></el-icon> 可提供的资源</h4>
                <ul v-if="card.offerList?.length">
                  <li v-for="o in card.offerList" :key="o">{{ o }}</li>
                </ul>
                <div v-else class="dim">未填写</div>
              </div>
            </el-col>
            <el-col :span="12">
              <div class="page-card res">
                <h4 class="blk-title"><el-icon color="#ea580c"><Aim /></el-icon> 需要的资源</h4>
                <ul v-if="card.needList?.length">
                  <li v-for="n in card.needList" :key="n">{{ n }}</li>
                </ul>
                <div v-else class="dim">未填写</div>
              </div>
            </el-col>
          </el-row>

          <!-- 公司项目 -->
          <div class="page-card">
            <h4 class="blk-title">公司 / 项目</h4>
            <div v-if="card.company || card.companyIntro">
              <div class="co-name">{{ card.company || '—' }}<span v-if="card.position" class="co-pos">{{ card.position }}</span></div>
              <p class="intro-text">{{ card.companyIntro || '暂无简介' }}</p>
            </div>
            <el-empty v-else description="未填写" :image-size="48" />
          </div>

          <!-- 个人标签 -->
          <div class="page-card">
            <h4 class="blk-title">个人标签</h4>
            <div v-if="card.tagsList?.length" class="chips">
              <el-tag v-for="t in card.tagsList" :key="t" size="small" effect="plain">{{ t }}</el-tag>
            </div>
            <div v-else class="dim">未填写</div>
          </div>
        </el-col>
      </el-row>
    </template>

    <MemberProfileForm v-model="editVisible" :member="card" @saved="load" />
  </div>
</template>

<style scoped>
.intro-page { display: flex; flex-direction: column; gap: 16px; }
.banner { border-radius: 12px; color: #fff; padding: 22px 24px; position: relative; }
.banner-inner { display: flex; gap: 18px; align-items: flex-start; }
.big-av {
  width: 76px; height: 76px; border-radius: 14px; background: rgba(255, 255, 255, .22);
  display: grid; place-items: center; font-size: 30px; font-weight: 700; flex: none;
  overflow: hidden; border: 2px solid rgba(255, 255, 255, .5);
}
.big-av img { width: 100%; height: 100%; object-fit: cover; }
.banner-main { flex: 1; min-width: 0; }
.row1 { display: flex; align-items: center; gap: 8px; }
.row1 h2 { margin: 0; font-size: 22px; color: #fff; }
.nick { font-size: 13px; opacity: .85; }
.team-tag { background: rgba(255, 255, 255, .22); border-color: transparent; color: #fff; }
.row2 { font-size: 13px; opacity: .95; margin-top: 4px; }
.row3 { font-size: 14px; margin-top: 8px; font-weight: 500; }
.row4 { display: flex; flex-wrap: wrap; gap: 14px; margin-top: 10px; font-size: 12px; opacity: .9; }
.row4 span { display: inline-flex; align-items: center; gap: 4px; }
.banner-actions { display: flex; flex-direction: column; gap: 8px; align-items: flex-end; flex: none; }
.banner-actions .back { color: rgba(255, 255, 255, .85); }

.body { margin-top: 0; }
.page-card { margin-bottom: 16px; }
.blk-title { margin: 0 0 12px; font-size: 14px; font-weight: 600; display: flex; align-items: center; gap: 6px; }
.kv { display: flex; justify-content: space-between; gap: 12px; font-size: 13px; padding: 5px 0; }
.kv span { color: var(--c-text-sub); flex: none; }
.kv b { font-weight: 500; text-align: right; word-break: break-all; }
.kv a { color: var(--c-primary); }
.comp-head { display: flex; justify-content: space-between; align-items: center; margin-bottom: 8px; }
.comp-val { font-size: 13px; font-weight: 600; color: var(--c-primary); }
.comp-tip { font-size: 12px; color: var(--c-text-sub); margin-top: 6px; }
.mini-stats { display: grid; grid-template-columns: repeat(4, 1fr); gap: 8px; text-align: center; }
.mini-stats div { background: #f8fafc; border-radius: 8px; padding: 10px 4px; }
.mini-stats b { display: block; font-size: 18px; color: var(--c-text); }
.mini-stats span { font-size: 11px; color: var(--c-text-sub); }
.intro-text { font-size: 13.5px; line-height: 1.9; color: #334155; margin: 0; white-space: pre-wrap; }
.chips { display: flex; flex-wrap: wrap; gap: 8px; }
.chip { font-size: 12.5px; padding: 4px 10px; border: 1px solid; border-radius: 20px; }
.res ul { margin: 0; padding-left: 18px; font-size: 13px; line-height: 1.9; color: #334155; }
.dim { font-size: 13px; color: var(--c-text-sub); }
.co-name { font-size: 14px; font-weight: 600; display: flex; align-items: center; gap: 8px; }
.co-pos { font-size: 12px; font-weight: 400; color: var(--c-text-sub); }
</style>
