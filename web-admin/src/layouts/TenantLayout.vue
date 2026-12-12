<template>
  <div class="shell">
    <aside class="sidebar">
      <div class="sidebar-brand">
        <div class="logo-box">CC</div>
        <div>
          <div class="logo-title">CityClean</div>
          <div class="logo-sub">{{ auth.tenant?.companyName || '企业运营后台' }}</div>
        </div>
      </div>

      <nav class="nav-list">
        <router-link
          v-for="m in auth.menus"
          :key="m.id"
          :to="m.routePath"
          class="nav-item"
          active-class="active"
        >
          <el-icon><component :is="iconFor(m.routePath)" /></el-icon>
          <span>{{ m.permName }}</span>
        </router-link>
      </nav>

      <div class="sidebar-footer">
        <div class="badge-row">
          <el-tag size="small" type="success" effect="dark">{{ auth.tenant?.tenantCode }}</el-tag>
          <el-tag size="small" effect="plain">
            {{ auth.hasFeature('COMMERCIAL_CLEANING') ? '家庭+商业双线' : '仅家庭保洁' }}
          </el-tag>
        </div>
        <div class="scope-note">数据范围：{{ scopeLabel }}</div>
      </div>
    </aside>

    <div class="main-wrap">
      <header class="topbar">
        <div class="topbar-left">
          <span class="tenant-pill">{{ auth.tenant?.companyName }}</span>
          <el-tag v-if="!auth.hasFeature('COMMERCIAL_CLEANING')" size="small" type="warning">
            基础版套餐（商业保洁模块已隐藏）
          </el-tag>
        </div>
        <div class="topbar-right">
          <span class="user-info">{{ auth.user?.realName }}（{{ (auth.user?.roles || []).join(', ') }}）</span>
          <el-button size="small" @click="handleLogout">退出登录</el-button>
        </div>
      </header>
      <main class="content">
        <router-view />
      </main>
    </div>
  </div>
</template>

<script setup lang="ts">
import { computed, onMounted } from 'vue'
import { useRouter } from 'vue-router'
import { useAuthStore } from '@/stores/auth'

const auth = useAuthStore()
const router = useRouter()

onMounted(() => {
  auth.refreshMe().catch(() => {})
})

const scopeLabel = computed(() => {
  const map: Record<string, string> = {
    ALL: '全公司数据',
    DEPT: '本部门数据',
    TEAM: '本班组数据',
    SELF: '仅本人数据'
  }
  return map[auth.user?.dataScope] || '仅本人数据'
})

function iconFor(path: string) {
  const icons: Record<string, string> = {
    '/dashboard': 'DataBoard',
    '/org': 'UserFilled',
    '/customers': 'OfficeBuilding',
    '/home-orders': 'House',
    '/commercial': 'Suitcase',
    '/tasks': 'List',
    '/workforce': 'Calendar',
    '/finance': 'Wallet',
    '/system': 'Setting'
  }
  return icons[path] || 'Menu'
}

function handleLogout() {
  auth.logout()
  router.push('/login')
}
</script>

<style scoped>
.shell {
  display: flex;
  min-height: 100vh;
}

.sidebar {
  width: 244px;
  background: #0f172a;
  color: #cbd5e1;
  display: flex;
  flex-direction: column;
  flex-shrink: 0;
}

.sidebar-brand {
  display: flex;
  align-items: center;
  gap: 12px;
  padding: 20px 18px;
  border-bottom: 1px solid rgba(255, 255, 255, 0.08);
}

.logo-box {
  width: 36px;
  height: 36px;
  border-radius: 9px;
  background: #0f766e;
  color: #fff;
  font-weight: 800;
  font-size: 14px;
  display: flex;
  align-items: center;
  justify-content: center;
  flex-shrink: 0;
}

.logo-title {
  font-size: 15px;
  font-weight: 700;
  color: #f8fafc;
}

.logo-sub {
  font-size: 11px;
  color: #94a3b8;
  max-width: 156px;
  overflow: hidden;
  text-overflow: ellipsis;
  white-space: nowrap;
}

.nav-list {
  flex: 1;
  padding: 14px 12px;
  display: flex;
  flex-direction: column;
  gap: 4px;
}

.nav-item {
  display: flex;
  align-items: center;
  gap: 10px;
  padding: 10px 12px;
  border-radius: 8px;
  color: #cbd5e1;
  text-decoration: none;
  font-size: 14px;
  font-weight: 500;
  transition: all 0.14s ease;
}

.nav-item:hover {
  background: rgba(255, 255, 255, 0.07);
  color: #ffffff;
}

.nav-item.active {
  background: #0f766e;
  color: #ffffff;
}

.sidebar-footer {
  padding: 14px 16px;
  border-top: 1px solid rgba(255, 255, 255, 0.08);
}

.badge-row {
  display: flex;
  flex-wrap: wrap;
  gap: 6px;
  margin-bottom: 6px;
}

.scope-note {
  font-size: 12px;
  color: #94a3b8;
}

.main-wrap {
  flex: 1;
  display: flex;
  flex-direction: column;
  min-width: 0;
}

.topbar {
  height: 58px;
  background: #ffffff;
  border-bottom: 1px solid #e2e8f0;
  padding: 0 24px;
  display: flex;
  align-items: center;
  justify-content: space-between;
}

.topbar-left, .topbar-right {
  display: flex;
  align-items: center;
  gap: 12px;
}

.tenant-pill {
  font-size: 14px;
  font-weight: 600;
  color: #0f172a;
}

.user-info {
  font-size: 13px;
  color: #475569;
}

.content {
  flex: 1;
  padding: 24px;
  max-width: 1440px;
  width: 100%;
  margin: 0 auto;
}
</style>
