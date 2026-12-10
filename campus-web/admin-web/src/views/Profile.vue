<script setup lang="ts">
import { useRouter } from 'vue-router'
import { useUserStore } from '@/stores/user'
import MemberWorkspace from '@/components/MemberWorkspace.vue'

const router = useRouter()
const user = useUserStore()
</script>

<template>
  <div class="page-card">
    <div class="page-header">
      <PageBack />
      <div class="ph-main">
        <h3 class="page-title">我的中心</h3>
        <p class="page-desc">账号与会员身份 · 我的资料自助维护 · 个人数据概览</p>
      </div>
      <el-button type="primary" :icon="'Postcard'" @click="router.push('/member-center/me')">
        查看我的名片
      </el-button>
    </div>

    <MemberWorkspace mode="self" />
  </div>
</template>
