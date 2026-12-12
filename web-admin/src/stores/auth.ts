import { defineStore } from 'pinia'
import http from '@/api/http'

export interface MenuItem {
  id: number
  permCode: string
  permName: string
  routePath: string
  featureCode?: string | null
  sortOrder: number
}

export interface AuthState {
  token: string
  user: any | null
  tenant: any | null
  menus: MenuItem[]
  features: string[]
}

function loadSaved(): Partial<AuthState> {
  try {
    const raw = localStorage.getItem('cc_auth')
    return raw ? JSON.parse(raw) : {}
  } catch {
    return {}
  }
}

export const useAuthStore = defineStore('auth', {
  state: (): AuthState => {
    const saved = loadSaved()
    return {
      token: localStorage.getItem('cc_token') || '',
      user: saved.user || null,
      tenant: saved.tenant || null,
      menus: saved.menus || [],
      features: saved.features || []
    }
  },
  getters: {
    isAuthenticated: (s) => Boolean(s.token),
    isPlatformAdmin: (s) => s.user?.userType === 'PLATFORM_ADMIN',
    hasFeature: (s) => (code: string) => s.features.includes(code),
    hasPerm: (s) => (code: string) => (s.user?.permissions || []).includes(code)
  },
  actions: {
    applyPayload(payload: any) {
      if (payload.token) {
        this.token = payload.token
        localStorage.setItem('cc_token', payload.token)
      }
      this.user = payload.user || null
      this.tenant = payload.tenant || null
      this.menus = payload.menus || []
      this.features = Array.isArray(payload.features) ? payload.features : []
      localStorage.setItem(
        'cc_auth',
        JSON.stringify({
          user: this.user,
          tenant: this.tenant,
          menus: this.menus,
          features: this.features
        })
      )
    },
    async loginTenant(tenantCode: string, username: string, password: string) {
      const data: any = await http.post('/api/v1/auth/tenant/login', { tenantCode, username, password })
      this.applyPayload(data)
      return data
    },
    async loginPlatform(username: string, password: string) {
      const data: any = await http.post('/api/v1/auth/platform/login', { username, password })
      this.applyPayload(data)
      return data
    },
    async registerTenant(form: any) {
      const data: any = await http.post('/api/v1/auth/tenant/register', form)
      this.applyPayload(data)
      return data
    },
    async refreshMe() {
      if (!this.token) return
      const data: any = await http.get('/api/v1/auth/me')
      this.applyPayload(data)
    },
    logout() {
      this.token = ''
      this.user = null
      this.tenant = null
      this.menus = []
      this.features = []
      localStorage.removeItem('cc_token')
      localStorage.removeItem('cc_auth')
    }
  }
})
