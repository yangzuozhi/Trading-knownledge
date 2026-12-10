<template>
  <div class="nf">
    <h1>404</h1>
    <p>页面不存在，或当前账号无权访问该功能</p>
    <el-button type="primary" @click="$router.push('/dashboard')">返回看板</el-button>
  </div>
</template>

<style scoped>
.nf { height: 100vh; display: grid; place-content: center; text-align: center; gap: 12px; color: var(--c-text-sub); }
.nf h1 { font-size: 64px; margin: 0; color: var(--c-primary); }
</style>
