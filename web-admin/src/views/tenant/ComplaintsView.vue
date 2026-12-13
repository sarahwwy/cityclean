<template>
  <div>
    <div class="page-header">
      <div>
        <h1>客户投诉工单中心</h1>
        <p>登记家庭与商业保洁投诉、指派责任人、一键联动生成返工整改任务，并通过 RabbitMQ 异步通知管理层与员工</p>
      </div>
      <div style="display: flex; gap: 10px">
        <el-button type="primary" @click="openCreate">登记客户投诉</el-button>
        <el-button @click="load">刷新</el-button>
      </div>
    </div>

    <div class="surface-card">
      <div class="toolbar-row">
        <div class="toolbar-left">
          <el-select v-model="statusFilter" clearable placeholder="按工单状态筛选" style="width: 150px" @change="load">
            <el-option label="待受理 (OPEN)" value="OPEN" />
            <el-option label="处理中 (INVESTIGATING)" value="INVESTIGATING" />
            <el-option label="已解决 (RESOLVED)" value="RESOLVED" />
            <el-option label="已闭环 (CLOSED)" value="CLOSED" />
          </el-select>
          <el-select v-model="severityFilter" clearable placeholder="按严重级别筛选" style="width: 150px" @change="load">
            <el-option label="低 (LOW)" value="LOW" />
            <el-option label="中 (MEDIUM)" value="MEDIUM" />
            <el-option label="高 (HIGH)" value="HIGH" />
            <el-option label="紧急 (CRITICAL)" value="CRITICAL" />
          </el-select>
        </div>
      </div>

      <el-table :data="complaints" stripe size="small">
        <el-table-column prop="complaintNo" label="工单编号" width="148" />
        <el-table-column label="严重度" width="84">
          <template #default="{ row }">
            <el-tag size="small" :type="sevType(row.severity)">{{ row.severity }}</el-tag>
          </template>
        </el-table-column>
        <el-table-column label="客户 / 业务" width="150" show-overflow-tooltip>
          <template #default="{ row }">
            <div style="font-weight: 600">{{ row.customerName }}</div>
            <div style="font-size: 12px; color: #64748b">{{ row.bizType === 'HOME_ORDER' ? '家庭保洁' : '商业项目' }}</div>
          </template>
        </el-table-column>
        <el-table-column label="投诉主题与详情" min-width="210" show-overflow-tooltip>
          <template #default="{ row }">
            <div style="font-weight: 600">{{ row.title }}</div>
            <div style="font-size: 12px; color: #64748b">{{ row.description }}</div>
          </template>
        </el-table-column>
        <el-table-column label="责任人 / 整改单" width="135">
          <template #default="{ row }">
            <div>{{ row.responsibleEmployeeName || '-' }}</div>
            <div v-if="row.rectificationTaskId" style="font-size: 12px; color: #0f766e">任务 #{{ row.rectificationTaskId }}</div>
          </template>
        </el-table-column>
        <el-table-column label="赔付" width="82">
          <template #default="{ row }">¥{{ row.compensationAmount || 0 }}</template>
        </el-table-column>
        <el-table-column label="状态" width="108">
          <template #default="{ row }">
            <el-tag size="small" :type="row.status === 'CLOSED' || row.status === 'RESOLVED' ? 'success' : row.status === 'INVESTIGATING' ? 'warning' : 'danger'">
              {{ row.status }}
            </el-tag>
          </template>
        </el-table-column>
        <el-table-column label="操作" width="105">
          <template #default="{ row }">
            <el-button size="small" type="primary" plain @click="openResolve(row)">
              {{ row.status === 'CLOSED' ? '查看' : '处理结案' }}
            </el-button>
          </template>
        </el-table-column>
      </el-table>
    </div>

    <!-- 登记投诉 -->
    <el-dialog v-model="createDialog" title="登记客户投诉工单" width="520px">
      <el-form :model="createForm" label-width="104px">
        <el-form-item label="投诉客户">
          <el-select v-model="createForm.customerId" style="width: 100%">
            <el-option v-for="c in customers" :key="c.id" :label="`${c.customerName} (${c.phone})`" :value="c.id" />
          </el-select>
        </el-form-item>
        <el-form-item label="业务线">
          <el-radio-group v-model="createForm.bizType">
            <el-radio label="HOME_ORDER">家庭保洁订单</el-radio>
            <el-radio label="COMMERCIAL_PROJECT">商业保洁项目</el-radio>
          </el-radio-group>
        </el-form-item>
        <el-form-item label="严重级别">
          <el-select v-model="createForm.severity" style="width: 100%">
            <el-option label="低 (LOW)" value="LOW" />
            <el-option label="中 (MEDIUM)" value="MEDIUM" />
            <el-option label="高 (HIGH)" value="HIGH" />
            <el-option label="紧急 (CRITICAL)" value="CRITICAL" />
          </el-select>
        </el-form-item>
        <el-form-item label="投诉主题"><el-input v-model="createForm.title" placeholder="例如 卫生间水垢清理不彻底" /></el-form-item>
        <el-form-item label="详细描述"><el-input v-model="createForm.description" type="textarea" :rows="3" /></el-form-item>
        <el-form-item label="关联责任员工">
          <el-select v-model="createForm.responsibleEmployeeId" clearable style="width: 100%">
            <el-option v-for="e in employees" :key="e.id" :label="`${e.fullName} (${e.jobTitle})`" :value="e.id" />
          </el-select>
        </el-form-item>
        <el-form-item label="联动整改任务">
          <el-switch v-model="createForm.spawnRectificationTask" active-text="自动派发返工整改任务" />
        </el-form-item>
      </el-form>
      <template #footer>
        <el-button @click="createDialog = false">取消</el-button>
        <el-button type="primary" @click="submitCreate">提交工单</el-button>
      </template>
    </el-dialog>

    <!-- 处理与结案 -->
    <el-dialog v-model="resolveDialog.visible" title="投诉工单处理与回访结案" width="480px">
      <el-form label-width="100px">
        <el-form-item label="工单状态">
          <el-select v-model="resolveDialog.status" style="width: 100%">
            <el-option label="调查处理中 (INVESTIGATING)" value="INVESTIGATING" />
            <el-option label="已解决待回访 (RESOLVED)" value="RESOLVED" />
            <el-option label="已回访闭环 (CLOSED)" value="CLOSED" />
          </el-select>
        </el-form-item>
        <el-form-item label="赔付金额(元)">
          <el-input-number v-model="resolveDialog.compensationAmount" :min="0" />
        </el-form-item>
        <el-form-item label="客户满意度">
          <el-switch v-model="resolveDialog.customerSatisfied" active-text="客户已满意" inactive-text="未确认/不满意" />
        </el-form-item>
        <el-form-item label="处理结果说明">
          <el-input v-model="resolveDialog.resolutionNotes" type="textarea" :rows="3" />
        </el-form-item>
      </el-form>
      <template #footer>
        <el-button @click="resolveDialog.visible = false">取消</el-button>
        <el-button type="primary" @click="submitResolve">保存更新</el-button>
      </template>
    </el-dialog>
  </div>
</template>

<script setup lang="ts">
import { onMounted, reactive, ref } from 'vue'
import { ElMessage } from 'element-plus'
import http from '@/api/http'

const statusFilter = ref('')
const severityFilter = ref('')
const complaints = ref<any[]>([])
const customers = ref<any[]>([])
const employees = ref<any[]>([])
const createDialog = ref(false)

const createForm = reactive<any>({
  customerId: null,
  bizType: 'HOME_ORDER',
  severity: 'HIGH',
  title: '',
  description: '',
  responsibleEmployeeId: null,
  spawnRectificationTask: true
})

const resolveDialog = reactive<any>({
  visible: false,
  id: 0,
  status: 'CLOSED',
  compensationAmount: 0,
  customerSatisfied: true,
  resolutionNotes: ''
})

function sevType(s: string) {
  if (s === 'CRITICAL' || s === 'HIGH') return 'danger'
  if (s === 'MEDIUM') return 'warning'
  return 'info'
}

async function load() {
  const [cmps, custs, emps]: any = await Promise.all([
    http.get('/api/v1/tenant/complaints', {
      params: { status: statusFilter.value || undefined, severity: severityFilter.value || undefined }
    }),
    http.get('/api/v1/tenant/customers'),
    http.get('/api/v1/tenant/org/employees')
  ])
  complaints.value = cmps
  customers.value = custs
  employees.value = emps
}

function openCreate() {
  if (!createForm.customerId && customers.value[0]) createForm.customerId = customers.value[0].id
  createDialog.value = true
}

async function submitCreate() {
  await http.post('/api/v1/tenant/complaints', createForm)
  ElMessage.success('客户投诉工单已创建并异步推送通知')
  createDialog.value = false
  load()
}

function openResolve(row: any) {
  resolveDialog.id = row.id
  resolveDialog.status = row.status === 'OPEN' ? 'RESOLVED' : row.status
  resolveDialog.compensationAmount = Number(row.compensationAmount || 0)
  resolveDialog.customerSatisfied = row.customerSatisfied !== 0
  resolveDialog.resolutionNotes = row.resolutionNotes || ''
  resolveDialog.visible = true
}

async function submitResolve() {
  await http.put(`/api/v1/tenant/complaints/${resolveDialog.id}`, {
    status: resolveDialog.status,
    compensationAmount: resolveDialog.compensationAmount,
    customerSatisfied: resolveDialog.customerSatisfied,
    resolutionNotes: resolveDialog.resolutionNotes
  })
  ElMessage.success('投诉工单已更新')
  resolveDialog.visible = false
  load()
}

onMounted(load)
</script>
