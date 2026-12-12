<template>
  <div>
    <div class="page-header">
      <div>
        <h1>SaaS 租户与套餐管理</h1>
        <p>实时管理入驻保洁企业的启用状态、订阅周期及功能模块授权（切换套餐立即生效）</p>
      </div>
      <el-button type="primary" @click="load">刷新数据</el-button>
    </div>

    <div class="kpi-grid">
      <div class="kpi-card">
        <div class="kpi-label">入驻企业总数</div>
        <div class="kpi-value">{{ overview.totalTenants }}</div>
        <div class="kpi-sub">独立 tenant_id 严格隔离</div>
      </div>
      <div class="kpi-card">
        <div class="kpi-label">活跃订阅企业</div>
        <div class="kpi-value">{{ overview.activeTenants }}</div>
        <div class="kpi-sub">正常提供运营服务</div>
      </div>
      <div class="kpi-card">
        <div class="kpi-label">在售 SaaS 套餐</div>
        <div class="kpi-value">{{ packages.length }}</div>
        <div class="kpi-sub">基础版 / 专业版 / 企业版</div>
      </div>
    </div>

    <div class="surface-card" style="margin-bottom: 20px">
      <h3 style="margin: 0 0 14px; font-size: 15px">企业租户列表</h3>
      <el-table :data="tenants" stripe>
        <el-table-column prop="tenantCode" label="企业编码" width="140" />
        <el-table-column prop="companyName" label="企业名称" min-width="200" />
        <el-table-column prop="contactName" label="联系人" width="100" />
        <el-table-column prop="contactPhone" label="电话" width="130" />
        <el-table-column label="当前套餐" width="170">
          <template #default="{ row }">
            <el-tag :type="row.packageCode === 'ENTERPRISE' ? 'success' : row.packageCode === 'PRO' ? 'primary' : 'info'">
              {{ row.packageName }}
            </el-tag>
          </template>
        </el-table-column>
        <el-table-column prop="subscriptionEndDate" label="到期日" width="120" />
        <el-table-column label="状态" width="100">
          <template #default="{ row }">
            <el-tag :type="row.status === 'ACTIVE' ? 'success' : 'danger'">
              {{ row.status === 'ACTIVE' ? '正常' : '停用' }}
            </el-tag>
          </template>
        </el-table-column>
        <el-table-column label="操作" width="220" fixed="right">
          <template #default="{ row }">
            <el-button size="small" type="primary" plain @click="openPkgDialog(row)">变更套餐</el-button>
            <el-button
              size="small"
              :type="row.status === 'ACTIVE' ? 'danger' : 'success'"
              plain
              @click="toggleStatus(row)"
            >
              {{ row.status === 'ACTIVE' ? '停用' : '启用' }}
            </el-button>
          </template>
        </el-table-column>
      </el-table>
    </div>

    <div class="surface-card">
      <h3 style="margin: 0 0 14px; font-size: 15px">SaaS 订阅套餐规格</h3>
      <el-table :data="packages" stripe>
        <el-table-column prop="packageCode" label="编码" width="120" />
        <el-table-column prop="packageName" label="套餐名称" width="180" />
        <el-table-column label="建议月费" width="120">
          <template #default="{ row }">¥{{ row.monthlyPrice }}/月</template>
        </el-table-column>
        <el-table-column prop="maxEmployees" label="员工配额" width="100" />
        <el-table-column prop="featuresJson" label="已授权功能模块" min-width="260" />
        <el-table-column prop="description" label="说明" min-width="220" />
      </el-table>
    </div>

    <el-dialog v-model="pkgDialog.visible" title="变更租户订阅套餐" width="440px">
      <el-form label-position="top">
        <el-form-item label="目标企业">
          <el-input :model-value="pkgDialog.companyName" disabled />
        </el-form-item>
        <el-form-item label="选择新套餐">
          <el-select v-model="pkgDialog.packageCode" style="width: 100%">
            <el-option v-for="p in packages" :key="p.packageCode" :label="`${p.packageName} (¥${p.monthlyPrice}/月)`" :value="p.packageCode" />
          </el-select>
        </el-form-item>
        <el-form-item label="订阅时长（月）">
          <el-input-number v-model="pkgDialog.months" :min="1" :max="36" style="width: 100%" />
        </el-form-item>
      </el-form>
      <template #footer>
        <el-button @click="pkgDialog.visible = false">取消</el-button>
        <el-button type="primary" @click="confirmChangePkg">确认变更</el-button>
      </template>
    </el-dialog>
  </div>
</template>

<script setup lang="ts">
import { onMounted, reactive, ref } from 'vue'
import { ElMessage } from 'element-plus'
import http from '@/api/http'

const overview = ref<any>({ totalTenants: 0, activeTenants: 0 })
const tenants = ref<any[]>([])
const packages = ref<any[]>([])

const pkgDialog = reactive({
  visible: false,
  tenantId: 0,
  companyName: '',
  packageCode: 'PRO',
  months: 12
})

async function load() {
  const [ov, ts, ps]: any = await Promise.all([
    http.get('/api/v1/platform/overview'),
    http.get('/api/v1/platform/tenants'),
    http.get('/api/v1/platform/packages')
  ])
  overview.value = ov
  tenants.value = ts
  packages.value = ps
}

function openPkgDialog(row: any) {
  pkgDialog.tenantId = row.id
  pkgDialog.companyName = row.companyName
  pkgDialog.packageCode = row.packageCode || 'BASIC'
  pkgDialog.months = 12
  pkgDialog.visible = true
}

async function confirmChangePkg() {
  await http.post(`/api/v1/platform/tenants/${pkgDialog.tenantId}/subscription`, {
    packageCode: pkgDialog.packageCode,
    months: pkgDialog.months
  })
  ElMessage.success('套餐变更已生效')
  pkgDialog.visible = false
  load()
}

async function toggleStatus(row: any) {
  const next = row.status === 'ACTIVE' ? 'SUSPENDED' : 'ACTIVE'
  await http.patch(`/api/v1/platform/tenants/${row.id}/status`, { status: next })
  ElMessage.success(`租户已${next === 'ACTIVE' ? '启用' : '停用'}`)
  load()
}

onMounted(load)
</script>
