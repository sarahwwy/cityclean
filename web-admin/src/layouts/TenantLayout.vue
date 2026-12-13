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
          <el-badge :value="unreadCount" :hidden="unreadCount === 0" :max="99">
            <el-button size="small" circle @click="openNotifications" title="异步消息通知中心">
              <el-icon><Bell /></el-icon>
            </el-button>
          </el-badge>
          <span class="user-info">{{ auth.user?.realName }}（{{ (auth.user?.roles || []).join(', ') }}）</span>
          <el-button size="small" @click="handleLogout">退出登录</el-button>
        </div>
      </header>
      <main class="content">
        <router-view />
      </main>
    </div>

    <el-drawer v-model="notifDrawer" title="异步消息通知中心（RabbitMQ）" size="460px">
      <div style="display: flex; justify-content: space-between; align-items: center; margin-bottom: 14px">
        <span style="font-size: 13px; color: #64748b">未读 {{ unreadCount }} 条 · 租户隔离投递</span>
        <el-button size="small" type="primary" link @click="markAllRead" :disabled="unreadCount === 0">全部标为已读</el-button>
      </div>
      <div v-if="!notifications.length" style="text-align: center; color: #94a3b8; padding: 36px 0; font-size: 13px">暂无消息通知</div>
      <div
        v-for="n in notifications"
        :key="n.id"
        class="notif-item"
        :class="{ unread: !n.isRead }"
        @click="markOneRead(n)"
      >
        <div style="display: flex; justify-content: space-between; align-items: center; margin-bottom: 4px">
          <el-tag size="small" :type="notifTagType(n.category)">{{ n.category }}</el-tag>
          <span style="font-size: 11px; color: #94a3b8">{{ n.createdAt }}</span>
        </div>
        <div style="font-size: 14px; font-weight: 600; color: #0f172a">{{ n.title }}</div>
        <div style="font-size: 12px; color: #475569; margin-top: 4px; line-height: 1.5">{{ n.content }}</div>
      </div>
    </el-drawer>
  </div>
</template>

<script setup lang="ts">
import { computed, onMounted, ref } from 'vue'
import { useRouter } from 'vue-router'
import { useAuthStore } from '@/stores/auth'
import http from '@/api/http'

const auth = useAuthStore()
const router = useRouter()
const notifDrawer = ref(false)
const notifications = ref<any[]>([])
const unreadCount = ref(0)

async function loadUnread() {
  try {
    const res: any = await http.get('/api/v1/tenant/notifications/unread-count')
    unreadCount.value = res?.count || 0
  } catch {}
}

async function openNotifications() {
  notifDrawer.value = true
  notifications.value = await http.get('/api/v1/tenant/notifications')
  await loadUnread()
}

async function markOneRead(n: any) {
  if (n.isRead) return
  await http.post(`/api/v1/tenant/notifications/${n.id}/read`)
  n.isRead = 1
  unreadCount.value = Math.max(0, unreadCount.value - 1)
}

async function markAllRead() {
  await http.post('/api/v1/tenant/notifications/read-all')
  notifications.value.forEach((n) => (n.isRead = 1))
  unreadCount.value = 0
}

function notifTagType(cat: string) {
  if (cat === 'COMPLAINT' || cat === 'LOW_STOCK') return 'danger'
  if (cat === 'ATTENDANCE') return 'warning'
  if (cat === 'BILLING') return 'success'
  return 'primary'
}

onMounted(() => {
  auth.refreshMe().catch(() => {})
  loadUnread()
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
    '/ai-analytics': 'TrendCharts',
    '/org': 'UserFilled',
    '/customers': 'OfficeBuilding',
    '/home-orders': 'House',
    '/commercial': 'Suitcase',
    '/complaints': 'Warning',
    '/tasks': 'List',
    '/workforce': 'Calendar',
    '/resources': 'Box',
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

.notif-item {
  padding: 12px 14px;
  border: 1px solid #e2e8f0;
  border-radius: 10px;
  margin-bottom: 10px;
  cursor: pointer;
  background: #ffffff;
  transition: background 0.14s ease;
}

.notif-item.unread {
  background: #f0fdfa;
  border-color: #99f6e4;
}

.notif-item:hover {
  background: #f8fafc;
}
</style>
