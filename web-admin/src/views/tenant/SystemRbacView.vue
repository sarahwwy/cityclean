<template>
  <div>
    <div class="page-header">
      <div>
        <h1>角色权限、配额与审计</h1>
        <p>细粒度 RBAC 权限 + 数据范围隔离 + 企业订阅配额实时监控 + 平台技术支持工单</p>
      </div>
      <div style="display: flex; gap: 10px">
        <el-button @click="openTicketDialog('QUOTA')">申请扩容 / 提交工单</el-button>
        <el-button type="primary" @click="roleDialog = true">新建自定义角色</el-button>
      </div>
    </div>

    <div class="surface-card">
      <el-tabs v-model="tab">
        <el-tab-pane label="订阅套餐与配额用量" name="subscription">
          <div style="display: grid; grid-template-columns: repeat(3, 1fr); gap: 14px; margin-bottom: 18px">
            <div class="quota-box">
              <div class="quota-label">当前订阅套餐</div>
              <div class="quota-val">
                {{ usage.packageName || '-' }}
                <el-tag size="small" type="success" style="margin-left: 6px">{{ usage.packageCode }}</el-tag>
              </div>
              <div class="quota-sub">
                有效期至 {{ usage.subscriptionEndDate || '-' }}（剩余 {{ usage.daysRemaining ?? '-' }} 天）
              </div>
            </div>

            <div class="quota-box">
              <div style="display: flex; justify-content: space-between; align-items: center">
                <div class="quota-label">在职员工席位</div>
                <span style="font-size: 12px; font-weight: 600">
                  {{ usage.employeeCount || 0 }} / {{ usage.employeeLimit || 0 }} 人
                </span>
              </div>
              <el-progress
                style="margin: 10px 0 6px"
                :percentage="usage.employeeUsagePct || 0"
                :status="usage.employeeUsagePct >= 100 ? 'exception' : usage.employeeUsagePct >= 80 ? 'warning' : 'success'"
              />
              <div class="quota-sub">
                达到上限将触发硬拦截（4033）<span v-if="usage.extraEmployees"> · 含增额 {{ usage.extraEmployees }} 人</span>
              </div>
            </div>

            <div class="quota-box">
              <div style="display: flex; justify-content: space-between; align-items: center">
                <div class="quota-label">企业文件存储空间</div>
                <span style="font-size: 12px; font-weight: 600">
                  {{ usage.storageUsedMb || 0 }} / {{ usage.storageLimitMb || 0 }} MB
                </span>
              </div>
              <el-progress
                style="margin: 10px 0 6px"
                :percentage="usage.storageUsagePct || 0"
                :status="usage.storageUsagePct >= 100 ? 'exception' : usage.storageUsagePct >= 80 ? 'warning' : 'success'"
              />
              <div class="quota-sub">
                打卡照片 / 验收留证共用存储配额<span v-if="usage.extraStorageMb"> · 含增额 {{ usage.extraStorageMb }} MB</span>
              </div>
            </div>
          </div>

          <div class="quota-box">
            <div class="quota-label" style="margin-bottom: 10px">当前套餐已授权功能模块</div>
            <div style="display: flex; flex-wrap: wrap; gap: 8px">
              <el-tag v-for="feat in usage.enabledFeatures || []" :key="feat" type="primary" effect="plain">
                {{ featureLabel(feat) }}
              </el-tag>
            </div>
          </div>
        </el-tab-pane>

        <el-tab-pane label="平台技术支持工单" name="support">
          <div style="display: flex; justify-content: flex-end; margin-bottom: 12px">
            <el-button size="small" type="primary" @click="openTicketDialog('QUOTA')">新建支持工单</el-button>
          </div>
          <el-table :data="tickets" stripe size="small" empty-text="暂无支持工单，如需扩容员工席位或存储空间请点击右上角提交">
            <el-table-column label="类别" width="100">
              <template #default="{ row }">
                <el-tag size="small" :type="row.category === 'QUOTA' ? 'warning' : 'info'">{{ categoryLabel(row.category) }}</el-tag>
              </template>
            </el-table-column>
            <el-table-column prop="subject" label="工单主题" width="200" />
            <el-table-column prop="content" label="详细说明" min-width="200" show-overflow-tooltip />
            <el-table-column label="状态" width="90">
              <template #default="{ row }">
                <el-tag size="small" :type="row.status === 'RESOLVED' ? 'success' : row.status === 'IN_PROGRESS' ? 'warning' : 'danger'">
                  {{ statusLabel(row.status) }}
                </el-tag>
              </template>
            </el-table-column>
            <el-table-column prop="platformReply" label="平台官方回复" min-width="200" show-overflow-tooltip />
          </el-table>
        </el-tab-pane>

        <el-tab-pane label="角色与数据范围" name="roles">
          <el-table :data="roles" stripe size="small">
            <el-table-column prop="roleCode" label="角色编码" width="150" />
            <el-table-column prop="roleName" label="角色名称" width="170" />
            <el-table-column label="数据权限范围" width="140">
              <template #default="{ row }">
                <el-tag size="small" :type="row.dataScope === 'ALL' ? 'success' : row.dataScope === 'SELF' ? 'info' : 'warning'">
                  {{ row.dataScope }}
                </el-tag>
              </template>
            </el-table-column>
            <el-table-column label="已授权限数" width="120">
              <template #default="{ row }">{{ row.permissionIds?.length || 0 }} 项</template>
            </el-table-column>
            <el-table-column label="类型" width="100">
              <template #default="{ row }">{{ row.isBuiltin ? '系统内置' : '自定义' }}</template>
            </el-table-column>
          </el-table>
        </el-tab-pane>

        <el-tab-pane label="系统登录账号" name="users">
          <el-table :data="users" stripe size="small">
            <el-table-column prop="username" label="登录账号" width="140" />
            <el-table-column prop="realName" label="姓名" width="120" />
            <el-table-column prop="phone" label="手机号" width="130" />
            <el-table-column label="绑定员工档案" width="130">
              <template #default="{ row }">{{ row.employeeId ? `员工 #${row.employeeId}` : '独立管理账号' }}</template>
            </el-table-column>
            <el-table-column label="拥有角色" min-width="180">
              <template #default="{ row }">
                <el-tag v-for="r in row.roles" :key="r.id" size="small" style="margin-right: 6px">{{ r.roleName }}</el-tag>
              </template>
            </el-table-column>
            <el-table-column prop="status" label="状态" width="90" />
          </el-table>
        </el-tab-pane>

        <el-tab-pane label="操作审计日志" name="audit">
          <el-table :data="auditLogs" stripe size="small">
            <el-table-column prop="createdAt" label="时间" width="165" />
            <el-table-column prop="operatorName" label="操作人" width="105" />
            <el-table-column prop="module" label="模块" width="105" />
            <el-table-column prop="action" label="动作" width="150" />
            <el-table-column prop="detail" label="详情" min-width="240" />
          </el-table>
        </el-tab-pane>
      </el-tabs>
    </div>

    <el-dialog v-model="roleDialog" title="新建自定义角色" width="520px">
      <el-form :model="roleForm" label-width="96px">
        <el-form-item label="角色编码"><el-input v-model="roleForm.roleCode" placeholder="如 AREA_LEAD" /></el-form-item>
        <el-form-item label="角色名称"><el-input v-model="roleForm.roleName" placeholder="如 片区调度长" /></el-form-item>
        <el-form-item label="数据权限范围">
          <el-select v-model="roleForm.dataScope" style="width: 100%">
            <el-option label="全公司数据 (ALL)" value="ALL" />
            <el-option label="本部门数据 (DEPT)" value="DEPT" />
            <el-option label="本班组数据 (TEAM)" value="TEAM" />
            <el-option label="仅本人数据 (SELF)" value="SELF" />
          </el-select>
        </el-form-item>
        <el-form-item label="授权权限">
          <el-checkbox-group v-model="roleForm.permissionIds" style="display: grid; grid-template-columns: 1fr 1fr; gap: 6px">
            <el-checkbox v-for="p in permissions" :key="p.id" :label="p.id">{{ p.permName }}</el-checkbox>
          </el-checkbox-group>
        </el-form-item>
      </el-form>
      <template #footer>
        <el-button @click="roleDialog = false">取消</el-button>
        <el-button type="primary" @click="saveRole">保存角色</el-button>
      </template>
    </el-dialog>

    <el-dialog v-model="ticketDialog" title="提交平台支持 / 扩容工单" width="480px">
      <el-form :model="ticketForm" label-position="top">
        <el-form-item label="工单类别">
          <el-select v-model="ticketForm.category" style="width: 100%">
            <el-option label="配额扩容申请（员工席位 / 存储空间）" value="QUOTA" />
            <el-option label="套餐升级与账单咨询" value="BILLING" />
            <el-option label="技术故障与功能支持" value="TECH" />
            <el-option label="常规业务咨询" value="GENERAL" />
          </el-select>
        </el-form-item>
        <el-form-item label="工单主题">
          <el-input v-model="ticketForm.subject" placeholder="例如：申请增购 20 个员工席位" />
        </el-form-item>
        <el-form-item label="详细需求描述">
          <el-input v-model="ticketForm.content" type="textarea" :rows="4" placeholder="请填写期望扩容数量、期望生效时间或具体问题描述..." />
        </el-form-item>
      </el-form>
      <template #footer>
        <el-button @click="ticketDialog = false">取消</el-button>
        <el-button type="primary" @click="submitTicket">提交工单</el-button>
      </template>
    </el-dialog>
  </div>
</template>

<script setup lang="ts">
import { onMounted, reactive, ref } from 'vue'
import { ElMessage } from 'element-plus'
import http from '@/api/http'

const tab = ref('subscription')
const usage = ref<any>({})
const tickets = ref<any[]>([])
const roles = ref<any[]>([])
const users = ref<any[]>([])
const permissions = ref<any[]>([])
const auditLogs = ref<any[]>([])
const roleDialog = ref(false)
const ticketDialog = ref(false)
const roleForm = reactive<any>({ roleCode: '', roleName: '', dataScope: 'TEAM', permissionIds: [] })
const ticketForm = reactive<any>({ category: 'QUOTA', subject: '', content: '' })

async function load() {
  const [u, tks, rs, us, ps, logs]: any = await Promise.all([
    http.get('/api/v1/tenant/subscription/usage'),
    http.get('/api/v1/tenant/support/tickets'),
    http.get('/api/v1/tenant/system/roles'),
    http.get('/api/v1/tenant/system/users'),
    http.get('/api/v1/tenant/system/permissions'),
    http.get('/api/v1/tenant/system/audit-logs')
  ])
  usage.value = u
  tickets.value = tks
  roles.value = rs
  users.value = us
  permissions.value = ps
  auditLogs.value = logs
}

function openTicketDialog(cat = 'QUOTA') {
  ticketForm.category = cat
  ticketForm.subject = ''
  ticketForm.content = ''
  ticketDialog.value = true
}

async function submitTicket() {
  if (!ticketForm.subject.trim()) {
    ElMessage.warning('请填写工单主题')
    return
  }
  await http.post('/api/v1/tenant/support/tickets', ticketForm)
  ElMessage.success('工单已提交至 SaaS 平台支持团队')
  ticketDialog.value = false
  tab.value = 'support'
  load()
}

async function saveRole() {
  await http.post('/api/v1/tenant/system/roles', roleForm)
  ElMessage.success('自定义角色创建成功')
  roleDialog.value = false
  load()
}

function featureLabel(code: string) {
  const map: Record<string, string> = {
    CRM: '客户与合同管理',
    HOME_CLEANING: '家庭保洁模块',
    COMMERCIAL_CLEANING: '商业保洁项目',
    WORKFORCE: '排班考勤与算薪',
    QUALITY: '质检巡检与投诉',
    FINANCE: '财务与月度账单',
    INVENTORY: '库存耗材与设备',
    QUALITY_COMPLAINTS: '质检与客户投诉',
    ANALYTICS_ADVANCED: '高级经营分析报表'
  }
  return map[code] || code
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
.quota-box {
  border: 1px solid #e2e8f0;
  border-radius: 10px;
  padding: 16px;
  background: #f8fafc;
}
.quota-label {
  font-size: 13px;
  color: #64748b;
}
.quota-val {
  font-size: 20px;
  font-weight: 700;
  margin: 8px 0 4px;
  color: #0f172a;
}
.quota-sub {
  font-size: 12px;
  color: #64748b;
}
</style>
