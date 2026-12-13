<template>
  <div>
    <div class="page-header">
      <div>
        <h1>SaaS 商业化运营与监控中心</h1>
        <p>实时管理企业租户订阅配额、增购席位/存储、监控系统健康告警并处理客户支持工单</p>
      </div>
      <el-button type="primary" @click="load">刷新全部数据</el-button>
    </div>

    <div class="kpi-grid">
      <div class="kpi-card">
        <div class="kpi-label">入驻企业 / 活跃订阅</div>
        <div class="kpi-value">{{ overview.activeTenants }} / {{ overview.totalTenants }}</div>
        <div class="kpi-sub">独立 tenant_id 严格 SQL 隔离</div>
      </div>
      <div class="kpi-card">
        <div class="kpi-label">平台健康状态</div>
        <div class="kpi-value" :style="{ color: monitoring.status === 'HEALTHY' ? '#16a34a' : '#dc2626' }">
          {{ monitoring.status === 'HEALTHY' ? '健康运行' : '存在降级' }}
        </div>
        <div class="kpi-sub">
          MySQL {{ monitoring.services?.mysql || '-' }} · Redis {{ monitoring.services?.redis || '-' }} · MQ {{ monitoring.services?.rabbitmq || '-' }}
        </div>
      </div>
      <div class="kpi-card">
        <div class="kpi-label">配额硬拦截累计</div>
        <div class="kpi-value">
          {{ (monitoring.metrics?.employeeQuotaRejections || 0) + (monitoring.metrics?.storageQuotaRejections || 0) }}
        </div>
        <div class="kpi-sub">
          员工席位 {{ monitoring.metrics?.employeeQuotaRejections || 0 }} 次 · 存储 {{ monitoring.metrics?.storageQuotaRejections || 0 }} 次
        </div>
      </div>
      <div class="kpi-card">
        <div class="kpi-label">待处理支持工单</div>
        <div class="kpi-value">{{ openTicketCount }}</div>
        <div class="kpi-sub">共 {{ tickets.length }} 条租户支持工单</div>
      </div>
    </div>

    <div class="surface-card">
      <el-tabs v-model="activeTab">
        <el-tab-pane label="租户与配额监控" name="tenants">
          <el-table :data="tenants" stripe size="small">
            <el-table-column label="入驻企业" min-width="170">
              <template #default="{ row }">
                <div style="font-weight: 600">{{ row.companyName }}</div>
                <div style="font-size: 12px; color: #64748b">{{ row.tenantCode }} · {{ row.contactName || '-' }}</div>
              </template>
            </el-table-column>
            <el-table-column label="订阅套餐" width="165">
              <template #default="{ row }">
                <el-tag size="small" :type="row.packageCode === 'ENTERPRISE' ? 'success' : row.packageCode === 'PRO' ? 'primary' : 'info'">
                  {{ row.packageName || '未订阅' }}
                </el-tag>
                <div style="font-size: 11px; color: #64748b; margin-top: 2px">止 {{ row.subscriptionEndDate || '-' }}</div>
              </template>
            </el-table-column>
            <el-table-column label="员工席位配额" width="150">
              <template #default="{ row }">
                <div style="display: flex; justify-content: space-between; font-size: 12px; margin-bottom: 2px">
                  <span>{{ row.employeeCount }} / {{ row.maxEmployees }} 人</span>
                  <span v-if="row.extraEmployees" style="color: #0284c7">
                    ({{ row.extraEmployees > 0 ? `+${row.extraEmployees}` : row.extraEmployees }})
                  </span>
                </div>
                <el-progress
                  :percentage="row.employeeUsagePct || 0"
                  :stroke-width="6"
                  :show-text="false"
                  :status="row.employeeUsagePct >= 100 ? 'exception' : row.employeeUsagePct >= 80 ? 'warning' : 'success'"
                />
              </template>
            </el-table-column>
            <el-table-column label="存储空间配额" width="150">
              <template #default="{ row }">
                <div style="display: flex; justify-content: space-between; font-size: 12px; margin-bottom: 2px">
                  <span>{{ row.storageUsedMb }} / {{ row.maxStorageMb }} MB</span>
                  <span v-if="row.extraStorageMb" style="color: #0284c7">
                    ({{ row.extraStorageMb > 0 ? `+${row.extraStorageMb}` : row.extraStorageMb }})
                  </span>
                </div>
                <el-progress
                  :percentage="row.storageUsagePct || 0"
                  :stroke-width="6"
                  :show-text="false"
                  :status="row.storageUsagePct >= 100 ? 'exception' : row.storageUsagePct >= 80 ? 'warning' : 'success'"
                />
              </template>
            </el-table-column>
            <el-table-column label="状态" width="75">
              <template #default="{ row }">
                <el-tag size="small" :type="row.status === 'ACTIVE' ? 'success' : 'danger'">
                  {{ row.status === 'ACTIVE' ? '正常' : '停用' }}
                </el-tag>
              </template>
            </el-table-column>
            <el-table-column label="操作" width="195">
              <template #default="{ row }">
                <el-button size="small" type="primary" link @click="openPkgDialog(row)">换套餐</el-button>
                <el-button size="small" type="success" link @click="openAddonDialog(row)">增购配额</el-button>
                <el-button
                  size="small"
                  :type="row.status === 'ACTIVE' ? 'danger' : 'success'"
                  link
                  @click="toggleStatus(row)"
                >
                  {{ row.status === 'ACTIVE' ? '停用' : '启用' }}
                </el-button>
              </template>
            </el-table-column>
          </el-table>
        </el-tab-pane>

        <el-tab-pane label="平台监控与告警" name="monitoring">
          <div style="display: grid; grid-template-columns: repeat(4, 1fr); gap: 12px; margin-bottom: 18px">
            <div class="service-box">
              <div class="service-title">MySQL 8 数据库</div>
              <el-tag :type="monitoring.services?.mysql === 'UP' ? 'success' : 'danger'">
                {{ monitoring.services?.mysql || 'UNKNOWN' }}
              </el-tag>
            </div>
            <div class="service-box">
              <div class="service-title">Redis 7 缓存</div>
              <el-tag :type="monitoring.services?.redis === 'UP' ? 'success' : 'danger'">
                {{ monitoring.services?.redis || 'UNKNOWN' }}
              </el-tag>
            </div>
            <div class="service-box">
              <div class="service-title">RabbitMQ 消息队列</div>
              <el-tag :type="monitoring.services?.rabbitmq === 'UP' ? 'success' : 'danger'">
                {{ monitoring.services?.rabbitmq || 'UNKNOWN' }}
              </el-tag>
            </div>
            <div class="service-box">
              <div class="service-title">Prometheus 指标端点</div>
              <code style="font-size: 12px; color: #0f766e">{{ monitoring.metrics?.prometheusEndpoint || '/actuator/prometheus' }}</code>
            </div>
          </div>

          <div style="display: grid; grid-template-columns: 2fr 1fr; gap: 16px; margin-bottom: 18px">
            <div class="service-box" style="text-align: left">
              <div style="display: flex; justify-content: space-between; margin-bottom: 8px; font-size: 13px">
                <span style="font-weight: 600">JVM 堆内存占用</span>
                <span>{{ monitoring.jvmHeapUsedMb || 0 }} MB / {{ monitoring.jvmHeapMaxMb || 0 }} MB ({{ heapPct }}%)</span>
              </div>
              <el-progress :percentage="heapPct" :status="heapPct >= 85 ? 'exception' : heapPct >= 70 ? 'warning' : 'success'" />
            </div>
            <div class="service-box" style="text-align: left">
              <div style="font-weight: 600; font-size: 13px; margin-bottom: 6px">运行时环境</div>
              <div style="font-size: 13px; color: #475569">
                CPU 核数：<strong>{{ monitoring.cpuCores || '-' }}</strong> · 已运行：<strong>{{ formatUptime(monitoring.uptimeSeconds || 0) }}</strong>
              </div>
            </div>
          </div>

          <h4 style="margin: 0 0 10px; font-size: 14px">实时活跃告警列表</h4>
          <el-table :data="monitoring.activeAlerts || []" stripe size="small" empty-text="当前无活跃告警，所有核心服务与租户配额运行正常">
            <el-table-column label="级别" width="110">
              <template #default="{ row }">
                <el-tag size="small" :type="row.level === 'CRITICAL' ? 'danger' : row.level === 'WARNING' ? 'warning' : 'info'">
                  {{ row.level }}
                </el-tag>
              </template>
            </el-table-column>
            <el-table-column prop="source" label="来源" width="130" />
            <el-table-column prop="message" label="告警详情" min-width="320" />
          </el-table>
        </el-tab-pane>

        <el-tab-pane label="客户工单支持" name="tickets">
          <el-table :data="tickets" stripe size="small" empty-text="暂无客户支持工单">
            <el-table-column prop="companyName" label="企业名称" width="150" />
            <el-table-column label="类型" width="95">
              <template #default="{ row }">
                <el-tag size="small" :type="row.category === 'QUOTA' ? 'warning' : row.category === 'BILLING' ? 'primary' : 'info'">
                  {{ categoryLabel(row.category) }}
                </el-tag>
              </template>
            </el-table-column>
            <el-table-column prop="subject" label="工单主题" min-width="180" />
            <el-table-column prop="content" label="诉求内容" min-width="200" show-overflow-tooltip />
            <el-table-column label="状态" width="90">
              <template #default="{ row }">
                <el-tag size="small" :type="row.status === 'RESOLVED' ? 'success' : row.status === 'IN_PROGRESS' ? 'warning' : 'danger'">
                  {{ statusLabel(row.status) }}
                </el-tag>
              </template>
            </el-table-column>
            <el-table-column label="操作" width="90">
              <template #default="{ row }">
                <el-button size="small" type="primary" link @click="openReplyDialog(row)">回复处理</el-button>
              </template>
            </el-table-column>
          </el-table>
        </el-tab-pane>

        <el-tab-pane label="SaaS 订阅套餐" name="packages">
          <el-table :data="packages" stripe size="small">
            <el-table-column prop="packageCode" label="编码" width="110" />
            <el-table-column prop="packageName" label="套餐名称" width="150" />
            <el-table-column label="建议月费" width="110">
              <template #default="{ row }">¥{{ row.monthlyPrice }}/月</template>
            </el-table-column>
            <el-table-column label="默认配额" width="160">
              <template #default="{ row }">{{ row.maxEmployees }}人 / {{ row.maxStorageMb }}MB</template>
            </el-table-column>
            <el-table-column prop="featuresJson" label="已授权功能模块" min-width="220" />
            <el-table-column prop="description" label="说明" min-width="180" />
          </el-table>
        </el-tab-pane>
      </el-tabs>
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

    <el-dialog v-model="addonDialog.visible" title="增购 / 调整租户配额" width="440px">
      <el-form label-position="top">
        <el-form-item label="目标企业">
          <el-input :model-value="addonDialog.companyName" disabled />
        </el-form-item>
        <el-form-item label="增额员工席位（人，支持正负调整）">
          <el-input-number v-model="addonDialog.extraEmployees" :min="-500" :max="2000" style="width: 100%" />
        </el-form-item>
        <el-form-item label="增额存储空间（MB，支持正负调整）">
          <el-input-number v-model="addonDialog.extraStorageMb" :min="-50000" :max="500000" :step="1024" style="width: 100%" />
        </el-form-item>
      </el-form>
      <template #footer>
        <el-button @click="addonDialog.visible = false">取消</el-button>
        <el-button type="primary" @click="confirmAddon">保存配额调整</el-button>
      </template>
    </el-dialog>

    <el-dialog v-model="replyDialog.visible" title="回复租户支持工单" width="480px">
      <el-form label-position="top">
        <el-form-item label="工单主题">
          <el-input :model-value="replyDialog.subject" disabled />
        </el-form-item>
        <el-form-item label="处理状态">
          <el-select v-model="replyDialog.status" style="width: 100%">
            <el-option label="处理中 (IN_PROGRESS)" value="IN_PROGRESS" />
            <el-option label="已解决 (RESOLVED)" value="RESOLVED" />
          </el-select>
        </el-form-item>
        <el-form-item label="官方回复内容（将通过消息队列异步推送给租户管理员）">
          <el-input v-model="replyDialog.reply" type="textarea" :rows="4" placeholder="请输入处理结果或扩容确认信息..." />
        </el-form-item>
      </el-form>
      <template #footer>
        <el-button @click="replyDialog.visible = false">取消</el-button>
        <el-button type="primary" @click="confirmReply">发送回复</el-button>
      </template>
    </el-dialog>
  </div>
</template>

<script setup lang="ts">
import { computed, onMounted, reactive, ref } from 'vue'
import { ElMessage } from 'element-plus'
import http from '@/api/http'

const activeTab = ref('tenants')
const overview = ref<any>({ totalTenants: 0, activeTenants: 0 })
const tenants = ref<any[]>([])
const packages = ref<any[]>([])
const monitoring = ref<any>({ status: 'HEALTHY', services: {}, metrics: {}, activeAlerts: [] })
const tickets = ref<any[]>([])

const openTicketCount = computed(() => tickets.value.filter((t) => t.status !== 'RESOLVED').length)
const heapPct = computed(() => {
  const max = monitoring.value.jvmHeapMaxMb || 0
  if (!max) return 0
  return Math.min(100, Math.round(((monitoring.value.jvmHeapUsedMb || 0) * 100) / max))
})

const pkgDialog = reactive({
  visible: false,
  tenantId: 0,
  companyName: '',
  packageCode: 'PRO',
  months: 12
})

const addonDialog = reactive({
  visible: false,
  tenantId: 0,
  companyName: '',
  extraEmployees: 0,
  extraStorageMb: 0
})

const replyDialog = reactive({
  visible: false,
  id: 0,
  subject: '',
  status: 'RESOLVED',
  reply: ''
})

async function load() {
  const [ov, ts, ps, mon, tks]: any = await Promise.all([
    http.get('/api/v1/platform/overview'),
    http.get('/api/v1/platform/tenants/usage'),
    http.get('/api/v1/platform/packages'),
    http.get('/api/v1/platform/monitoring'),
    http.get('/api/v1/platform/support/tickets')
  ])
  overview.value = ov
  tenants.value = ts
  packages.value = ps
  monitoring.value = mon
  tickets.value = tks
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

function openAddonDialog(row: any) {
  addonDialog.tenantId = row.id
  addonDialog.companyName = row.companyName
  addonDialog.extraEmployees = row.extraEmployees || 0
  addonDialog.extraStorageMb = row.extraStorageMb || 0
  addonDialog.visible = true
}

async function confirmAddon() {
  await http.post(`/api/v1/platform/tenants/${addonDialog.tenantId}/quota-addon`, {
    extraEmployees: addonDialog.extraEmployees,
    extraStorageMb: addonDialog.extraStorageMb
  })
  ElMessage.success('租户增额配额已实时生效')
  addonDialog.visible = false
  load()
}

function openReplyDialog(row: any) {
  replyDialog.id = row.id
  replyDialog.subject = row.subject
  replyDialog.status = 'RESOLVED'
  replyDialog.reply = row.platformReply || ''
  replyDialog.visible = true
}

async function confirmReply() {
  await http.post(`/api/v1/platform/support/tickets/${replyDialog.id}/reply`, {
    status: replyDialog.status,
    reply: replyDialog.reply
  })
  ElMessage.success('工单回复已发送并通知租户管理员')
  replyDialog.visible = false
  load()
}

async function toggleStatus(row: any) {
  const next = row.status === 'ACTIVE' ? 'SUSPENDED' : 'ACTIVE'
  await http.patch(`/api/v1/platform/tenants/${row.id}/status`, { status: next })
  ElMessage.success(`租户已${next === 'ACTIVE' ? '启用' : '停用'}`)
  load()
}

function formatUptime(sec: number) {
  const h = Math.floor(sec / 3600)
  const m = Math.floor((sec % 3600) / 60)
  const s = sec % 60
  return h > 0 ? `${h}h ${m}m` : `${m}m ${s}s`
}

function categoryLabel(cat: string) {
  const map: Record<string, string> = { QUOTA: '配额扩容', BILLING: '订阅账单', TECH: '技术支持', GENERAL: '常规咨询' }
  return map[cat] || cat
}

function statusLabel(st: string) {
  const map: Record<string, string> = { OPEN: '待处理', IN_PROGRESS: '处理中', RESOLVED: '已解决' }
  return map[st] || st
}

onMounted(load)
</script>

<style scoped>
.service-box {
  border: 1px solid #e2e8f0;
  border-radius: 10px;
  padding: 14px;
  background: #f8fafc;
  text-align: center;
}
.service-title {
  font-size: 12px;
  color: #64748b;
  margin-bottom: 8px;
}
</style>
