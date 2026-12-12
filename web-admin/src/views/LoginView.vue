<template>
  <div class="auth-page">
    <div class="auth-shell">
      <div class="auth-brand">
        <div class="brand-mark">
          <div class="brand-logo">CC</div>
          <div>
            <div class="brand-name">CityClean SaaS</div>
            <div class="brand-sub">家政与商业保洁数字化运营平台</div>
          </div>
        </div>
        <h1>一套平台，同时驱动<br />家庭保洁与商业保洁</h1>
        <p class="brand-desc">
          面向 20～100 人规模保洁企业的多租户运营系统。支持多租户严格隔离、套餐级功能门禁、家庭 10 态订单闭环、商业合同与周期计划自动生单、统一任务调度及 GPS 考勤。
        </p>

        <div class="demo-box">
          <div class="demo-title">一键填入演示账号</div>
          <div class="demo-grid">
            <button type="button" class="demo-chip" @click="fillTenant('hongda-clean', 'admin', 'Admin@123')">
              <strong>宏达物业保洁（企业版）</strong>
              <span>hongda-clean / admin · 家庭+商业全开</span>
            </button>
            <button type="button" class="demo-chip" @click="fillTenant('blue-sky', 'admin', 'Admin@123')">
              <strong>蓝天家政（基础版）</strong>
              <span>blue-sky / admin · 仅家庭保洁模块</span>
            </button>
            <button type="button" class="demo-chip" @click="fillTenant('hongda-clean', 'supervisor1', 'Admin@123')">
              <strong>宏达 · 保洁主管</strong>
              <span>hongda-clean / supervisor1 · 班组数据权限</span>
            </button>
            <button type="button" class="demo-chip" @click="fillPlatform()">
              <strong>SaaS 平台运营端</strong>
              <span>platform_admin · 管理全部租户与套餐</span>
            </button>
          </div>
        </div>
      </div>

      <div class="auth-card">
        <el-tabs v-model="activeTab" stretch>
          <el-tab-pane label="企业登录" name="tenant">
            <el-form :model="tenantForm" label-position="top" @submit.prevent="handleTenantLogin">
              <el-form-item label="企业编码（Tenant Code）">
                <el-input v-model="tenantForm.tenantCode" placeholder="例如 hongda-clean 或 blue-sky" size="large" />
              </el-form-item>
              <el-form-item label="账号 / 手机号">
                <el-input v-model="tenantForm.username" placeholder="输入用户名或手机号" size="large" />
              </el-form-item>
              <el-form-item label="密码">
                <el-input v-model="tenantForm.password" type="password" show-password placeholder="输入密码" size="large" />
              </el-form-item>
              <el-button type="primary" size="large" :loading="loading" native-type="submit" style="width: 100%; margin-top: 8px">
                登录企业管理后台
              </el-button>
            </el-form>
          </el-tab-pane>

          <el-tab-pane label="新企业试用注册" name="register">
            <el-form :model="regForm" label-position="top" @submit.prevent="handleRegister">
              <el-form-item label="企业编码（唯一英文标识）">
                <el-input v-model="regForm.tenantCode" placeholder="如 sunshine-clean" />
              </el-form-item>
              <el-form-item label="企业名称">
                <el-input v-model="regForm.companyName" placeholder="如 阳光家政保洁有限公司" />
              </el-form-item>
              <div style="display: grid; grid-template-columns: 1fr 1fr; gap: 12px">
                <el-form-item label="联系人">
                  <el-input v-model="regForm.contactName" placeholder="姓名" />
                </el-form-item>
                <el-form-item label="联系电话">
                  <el-input v-model="regForm.contactPhone" placeholder="手机号" />
                </el-form-item>
              </div>
              <el-form-item label="选择订阅套餐">
                <el-select v-model="regForm.packageCode" style="width: 100%">
                  <el-option label="基础版 ¥199/月（家庭保洁 · ≤20人）" value="BASIC" />
                  <el-option label="专业版 ¥399/月（家庭+商业 · ≤50人）" value="PRO" />
                  <el-option label="企业版 ¥799/月（全功能旗舰 · ≤100人）" value="ENTERPRISE" />
                </el-select>
              </el-form-item>
              <div style="display: grid; grid-template-columns: 1fr 1fr; gap: 12px">
                <el-form-item label="管理员账号">
                  <el-input v-model="regForm.adminUsername" placeholder="默认 admin" />
                </el-form-item>
                <el-form-item label="初始密码">
                  <el-input v-model="regForm.adminPassword" type="password" show-password />
                </el-form-item>
              </div>
              <el-button type="primary" size="large" :loading="loading" native-type="submit" style="width: 100%">
                立即开通独立租户空间
              </el-button>
            </el-form>
          </el-tab-pane>

          <el-tab-pane label="SaaS 平台端" name="platform">
            <el-form :model="platformForm" label-position="top" @submit.prevent="handlePlatformLogin">
              <el-form-item label="平台管理员账号">
                <el-input v-model="platformForm.username" placeholder="platform_admin" size="large" />
              </el-form-item>
              <el-form-item label="密码">
                <el-input v-model="platformForm.password" type="password" show-password size="large" />
              </el-form-item>
              <el-button type="primary" size="large" :loading="loading" native-type="submit" style="width: 100%; margin-top: 8px">
                进入 SaaS 平台运营后台
              </el-button>
            </el-form>
          </el-tab-pane>
        </el-tabs>
      </div>
    </div>
  </div>
</template>

<script setup lang="ts">
import { reactive, ref } from 'vue'
import { useRouter } from 'vue-router'
import { ElMessage } from 'element-plus'
import { useAuthStore } from '@/stores/auth'

const router = useRouter()
const auth = useAuthStore()
const activeTab = ref('tenant')
const loading = ref(false)

const tenantForm = reactive({
  tenantCode: 'hongda-clean',
  username: 'admin',
  password: 'Admin@123'
})

const platformForm = reactive({
  username: 'platform_admin',
  password: 'Admin@123'
})

const regForm = reactive({
  tenantCode: '',
  companyName: '',
  contactName: '',
  contactPhone: '',
  packageCode: 'PRO',
  businessMode: 'BOTH',
  adminUsername: 'admin',
  adminPassword: 'Admin@123'
})

function fillTenant(code: string, user: string, pass: string) {
  activeTab.value = 'tenant'
  tenantForm.tenantCode = code
  tenantForm.username = user
  tenantForm.password = pass
}

function fillPlatform() {
  activeTab.value = 'platform'
  platformForm.username = 'platform_admin'
  platformForm.password = 'Admin@123'
}

async function handleTenantLogin() {
  loading.value = true
  try {
    await auth.loginTenant(tenantForm.tenantCode, tenantForm.username, tenantForm.password)
    ElMessage.success('登录成功')
    router.push('/dashboard')
  } finally {
    loading.value = false
  }
}

async function handlePlatformLogin() {
  loading.value = true
  try {
    await auth.loginPlatform(platformForm.username, platformForm.password)
    ElMessage.success('已进入 SaaS 平台管理端')
    router.push('/platform/tenants')
  } finally {
    loading.value = false
  }
}

async function handleRegister() {
  loading.value = true
  try {
    regForm.businessMode = regForm.packageCode === 'BASIC' ? 'HOME' : 'BOTH'
    await auth.registerTenant(regForm)
    ElMessage.success('企业租户开通成功，已自动登录')
    router.push('/dashboard')
  } finally {
    loading.value = false
  }
}
</script>

<style scoped>
.auth-page {
  min-height: 100vh;
  display: flex;
  align-items: center;
  justify-content: center;
  padding: 28px;
  background: linear-gradient(135deg, #f0fdfa 0%, #f8fafc 48%, #ecfeff 100%);
}

.auth-shell {
  width: 100%;
  max-width: 1080px;
  display: grid;
  grid-template-columns: 1.15fr 0.95fr;
  gap: 36px;
  align-items: center;
}

.brand-mark {
  display: flex;
  align-items: center;
  gap: 12px;
  margin-bottom: 24px;
}

.brand-logo {
  width: 44px;
  height: 44px;
  border-radius: 12px;
  background: #0f766e;
  color: #fff;
  font-weight: 800;
  font-size: 16px;
  display: flex;
  align-items: center;
  justify-content: center;
  letter-spacing: 0.04em;
}

.brand-name {
  font-size: 18px;
  font-weight: 700;
  color: #0f172a;
}

.brand-sub {
  font-size: 12px;
  color: #64748b;
}

.auth-brand h1 {
  margin: 0 0 14px;
  font-size: 32px;
  line-height: 1.25;
  letter-spacing: -0.02em;
  color: #0f172a;
}

.brand-desc {
  margin: 0 0 24px;
  font-size: 14px;
  line-height: 1.7;
  color: #475569;
}

.demo-box {
  background: rgba(255, 255, 255, 0.85);
  border: 1px solid #cbd5e1;
  border-radius: 12px;
  padding: 16px;
}

.demo-title {
  font-size: 12px;
  font-weight: 600;
  color: #475569;
  margin-bottom: 10px;
}

.demo-grid {
  display: grid;
  grid-template-columns: 1fr 1fr;
  gap: 8px;
}

.demo-chip {
  text-align: left;
  background: #ffffff;
  border: 1px solid #e2e8f0;
  border-radius: 8px;
  padding: 10px 12px;
  cursor: pointer;
  transition: all 0.15s ease;
  display: flex;
  flex-direction: column;
  gap: 3px;
}

.demo-chip:hover {
  border-color: #0f766e;
  background: #f0fdfa;
}

.demo-chip strong {
  font-size: 13px;
  color: #0f172a;
}

.demo-chip span {
  font-size: 11px;
  color: #64748b;
}

.auth-card {
  background: #ffffff;
  border: 1px solid #e2e8f0;
  border-radius: 14px;
  padding: 28px 30px;
  box-shadow: 0 12px 32px rgba(15, 23, 42, 0.08);
}

@media (max-width: 900px) {
  .auth-shell {
    grid-template-columns: 1fr;
  }
}
</style>
