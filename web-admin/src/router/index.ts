import { createRouter, createWebHistory } from 'vue-router'
import { useAuthStore } from '@/stores/auth'

const router = createRouter({
  history: createWebHistory(),
  routes: [
    {
      path: '/login',
      name: 'Login',
      component: () => import('@/views/LoginView.vue'),
      meta: { public: true }
    },
    {
      path: '/platform',
      component: () => import('@/layouts/PlatformLayout.vue'),
      meta: { platformOnly: true },
      children: [
        { path: '', redirect: '/platform/tenants' },
        { path: 'tenants', name: 'PlatformTenants', component: () => import('@/views/platform/PlatformTenantsView.vue') }
      ]
    },
    {
      path: '/',
      component: () => import('@/layouts/TenantLayout.vue'),
      children: [
        { path: '', redirect: '/dashboard' },
        { path: 'dashboard', name: 'Dashboard', component: () => import('@/views/tenant/DashboardView.vue') },
        { path: 'ai-analytics', name: 'AiAnalytics', component: () => import('@/views/tenant/AiAnalyticsView.vue') },
        { path: 'org', name: 'Org', component: () => import('@/views/tenant/OrgEmployeesView.vue') },
        { path: 'customers', name: 'Customers', component: () => import('@/views/tenant/CustomersView.vue') },
        { path: 'home-orders', name: 'HomeOrders', component: () => import('@/views/tenant/HomeOrdersView.vue') },
        { path: 'commercial', name: 'Commercial', component: () => import('@/views/tenant/CommercialView.vue') },
        { path: 'complaints', name: 'Complaints', component: () => import('@/views/tenant/ComplaintsView.vue') },
        { path: 'tasks', name: 'Tasks', component: () => import('@/views/tenant/TaskCenterView.vue') },
        { path: 'workforce', name: 'Workforce', component: () => import('@/views/tenant/WorkforceView.vue') },
        { path: 'resources', name: 'Resources', component: () => import('@/views/tenant/ResourcesView.vue') },
        { path: 'finance', name: 'Finance', component: () => import('@/views/tenant/FinanceView.vue') },
        { path: 'system', name: 'System', component: () => import('@/views/tenant/SystemRbacView.vue') }
      ]
    }
  ]
})

router.beforeEach((to) => {
  const auth = useAuthStore()
  if (to.meta.public) {
    if (auth.isAuthenticated) {
      return auth.isPlatformAdmin ? '/platform/tenants' : '/dashboard'
    }
    return true
  }
  if (!auth.isAuthenticated) {
    return '/login'
  }
  if (to.meta.platformOnly && !auth.isPlatformAdmin) {
    return '/dashboard'
  }
  if (!to.meta.platformOnly && auth.isPlatformAdmin) {
    return '/platform/tenants'
  }
  return true
})

export default router
