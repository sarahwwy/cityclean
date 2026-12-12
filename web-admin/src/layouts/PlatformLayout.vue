<template>
  <div class="platform-shell">
    <header class="platform-header">
      <div class="left">
        <div class="badge">CC</div>
        <div>
          <div class="title">CityClean SaaS 平台运营管理端</div>
          <div class="sub">多租户治理 · 订阅套餐授权 · 平台运行监控</div>
        </div>
      </div>
      <div class="right">
        <span class="admin-name">{{ auth.user?.realName }}</span>
        <el-button size="small" @click="handleLogout">退出登录</el-button>
      </div>
    </header>
    <main class="platform-main">
      <router-view />
    </main>
  </div>
</template>

<script setup lang="ts">
import { useRouter } from 'vue-router'
import { useAuthStore } from '@/stores/auth'

const auth = useAuthStore()
const router = useRouter()

function handleLogout() {
  auth.logout()
  router.push('/login')
}
</script>

<style scoped>
.platform-shell {
  min-height: 100vh;
  background: #f4f6f9;
}

.platform-header {
  height: 64px;
  background: #0f172a;
  color: #f8fafc;
  padding: 0 28px;
  display: flex;
  align-items: center;
  justify-content: space-between;
}

.left, .right {
  display: flex;
  align-items: center;
  gap: 12px;
}

.badge {
  width: 36px;
  height: 36px;
  border-radius: 8px;
  background: #0f766e;
  display: flex;
  align-items: center;
  justify-content: center;
  font-weight: 800;
}

.title {
  font-size: 15px;
  font-weight: 700;
}

.sub {
  font-size: 12px;
  color: #94a3b8;
}

.admin-name {
  font-size: 13px;
  color: #cbd5e1;
}

.platform-main {
  max-width: 1280px;
  margin: 0 auto;
  padding: 24px;
}
</style>
