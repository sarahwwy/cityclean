<template>
  <div>
    <div class="page-header">
      <div>
        <h1>家庭保洁业务管理</h1>
        <p>完整 10 态订单生命周期：预约 → 确认 → 报价 → 不可变收款 → 多人分工派单 → 现场履约 → 验收 → 算薪结算</p>
      </div>
      <div style="display: flex; gap: 10px">
        <el-button type="primary" @click="openCreateOrder">新建家庭预约单</el-button>
        <el-button @click="svcDialog = true">新增服务项目</el-button>
      </div>
    </div>

    <div class="surface-card">
      <el-tabs v-model="tab">
        <el-tab-pane label="家庭保洁订单" name="orders">
          <div class="toolbar-row">
            <div class="toolbar-left">
              <el-select v-model="statusFilter" clearable placeholder="按订单状态筛选" style="width: 180px" @change="load">
                <el-option v-for="(lbl, key) in statusLabels" :key="key" :label="lbl" :value="key" />
              </el-select>
              <el-button @click="load">刷新</el-button>
            </div>
          </div>

          <el-table :data="orders" stripe size="small">
            <el-table-column prop="orderNo" label="订单号" width="148" />
            <el-table-column label="客户 / 地址" min-width="170" show-overflow-tooltip>
              <template #default="{ row }">
                <div style="font-weight: 600">{{ row.customerName }} ({{ row.customerPhone }})</div>
                <div style="font-size: 12px; color: #64748b">{{ row.address }}</div>
              </template>
            </el-table-column>
            <el-table-column prop="serviceName" label="服务项目" width="145" show-overflow-tooltip />
            <el-table-column label="预约时间" width="128">
              <template #default="{ row }">
                <div>{{ row.scheduledDate }}</div>
                <div style="font-size: 12px; color: #64748b">{{ String(row.startTime).slice(0, 5) }}-{{ String(row.endTime).slice(0, 5) }}</div>
              </template>
            </el-table-column>
            <el-table-column label="应付 / 实收" width="108">
              <template #default="{ row }">
                <div>¥{{ row.payableAmount }}</div>
                <div style="font-size: 12px; color: #0f766e">收 ¥{{ row.paidAmount }}</div>
              </template>
            </el-table-column>
            <el-table-column label="状态" width="90">
              <template #default="{ row }">
                <el-tag size="small" :type="tagType(row.orderStatus)">{{ row.orderStatusLabel }}</el-tag>
              </template>
            </el-table-column>
            <el-table-column label="流转操作" width="175">
              <template #default="{ row }">
                <el-button v-if="row.orderStatus === 'PENDING_CONFIRM'" size="small" type="primary" @click="doConfirm(row)">确认</el-button>
                <el-button v-if="row.orderStatus === 'PENDING_QUOTE'" size="small" type="primary" @click="openQuote(row)">报价</el-button>
                <el-button v-if="row.orderStatus === 'PENDING_PAYMENT'" size="small" type="success" @click="openPayment(row)">收款</el-button>
                <el-button v-if="row.orderStatus === 'PENDING_DISPATCH' || row.orderStatus === 'DISPATCHED'" size="small" type="warning" @click="openDispatch(row)">派单</el-button>
                <el-button v-if="row.orderStatus === 'COMPLETED'" size="small" type="success" @click="openSettle(row)">结算</el-button>
                <el-button size="small" plain @click="openDetail(row.id)">详情</el-button>
              </template>
            </el-table-column>
          </el-table>
        </el-tab-pane>

        <el-tab-pane label="服务项目与定价配置" name="services">
          <el-table :data="services" stripe>
            <el-table-column prop="serviceCode" label="编码" width="120" />
            <el-table-column prop="serviceName" label="服务名称" min-width="180" />
            <el-table-column prop="pricingMode" label="计价方式" width="110" />
            <el-table-column label="基准价格" width="110">
              <template #default="{ row }">¥{{ row.basePrice }}</template>
            </el-table-column>
            <el-table-column prop="estimatedHours" label="预计时长(h)" width="110" />
            <el-table-column prop="requiredStaff" label="建议人数" width="100" />
          </el-table>
        </el-tab-pane>
      </el-tabs>
    </div>

    <!-- 新建订单 -->
    <el-dialog v-model="createDialog" title="新建家庭保洁预约单" width="520px">
      <el-form :model="createForm" label-width="92px">
        <el-form-item label="家庭客户">
          <el-select v-model="createForm.customerId" style="width: 100%" @change="loadCustomerLocations">
            <el-option v-for="c in homeCustomers" :key="c.id" :label="`${c.customerName} (${c.phone})`" :value="c.id" />
          </el-select>
        </el-form-item>
        <el-form-item label="服务地址">
          <el-select v-model="createForm.locationId" style="width: 100%">
            <el-option v-for="l in customerLocations" :key="l.id" :label="`${l.label} - ${l.address}`" :value="l.id" />
          </el-select>
        </el-form-item>
        <el-form-item label="服务项目">
          <el-select v-model="createForm.serviceId" style="width: 100%">
            <el-option v-for="s in services" :key="s.id" :label="`${s.serviceName} (¥${s.basePrice} / ${s.pricingMode})`" :value="s.id" />
          </el-select>
        </el-form-item>
        <el-form-item label="预约日期"><el-date-picker v-model="createForm.scheduledDate" type="date" value-format="YYYY-MM-DD" style="width: 100%" /></el-form-item>
        <div style="display: grid; grid-template-columns: 1fr 1fr; gap: 12px">
          <el-form-item label="开始时间"><el-input v-model="createForm.startTime" placeholder="09:00:00" /></el-form-item>
          <el-form-item label="结束时间"><el-input v-model="createForm.endTime" placeholder="12:00:00" /></el-form-item>
        </div>
        <el-form-item label="特殊需求"><el-input v-model="createForm.specialRequirements" type="textarea" /></el-form-item>
      </el-form>
      <template #footer>
        <el-button @click="createDialog = false">取消</el-button>
        <el-button type="primary" @click="submitCreateOrder">创建预约单</el-button>
      </template>
    </el-dialog>

    <!-- 报价弹窗 -->
    <el-dialog v-model="quoteDialog.visible" title="订单报价确认" width="440px">
      <el-form label-width="96px">
        <el-form-item label="报价金额(元)"><el-input-number v-model="quoteDialog.quotedAmount" :min="0" /></el-form-item>
        <el-form-item label="优惠金额(元)"><el-input-number v-model="quoteDialog.discountAmount" :min="0" /></el-form-item>
        <el-form-item label="付款规则">
          <el-switch v-model="quoteDialog.skipPrepay" active-text="免预付直接待派单" inactive-text="需先付款" />
        </el-form-item>
        <el-form-item label="备注"><el-input v-model="quoteDialog.remark" /></el-form-item>
      </el-form>
      <template #footer>
        <el-button @click="quoteDialog.visible = false">取消</el-button>
        <el-button type="primary" @click="submitQuote">确认报价</el-button>
      </template>
    </el-dialog>

    <!-- 登记收款 -->
    <el-dialog v-model="payDialog.visible" title="登记不可变收款流水" width="440px">
      <el-form label-width="96px">
        <el-form-item label="收款金额(元)"><el-input-number v-model="payDialog.amount" :min="0.01" /></el-form-item>
        <el-form-item label="收款方式">
          <el-select v-model="payDialog.paymentMethod" style="width: 100%">
            <el-option label="微信转账" value="WECHAT_TRANSFER" />
            <el-option label="支付宝" value="ALIPAY" />
            <el-option label="银行转账" value="BANK_TRANSFER" />
            <el-option label="现金" value="CASH" />
          </el-select>
        </el-form-item>
        <el-form-item label="流水单号"><el-input v-model="payDialog.referenceNo" placeholder="选填外部交易号" /></el-form-item>
        <el-form-item label="备注"><el-input v-model="payDialog.remark" /></el-form-item>
      </el-form>
      <template #footer>
        <el-button @click="payDialog.visible = false">取消</el-button>
        <el-button type="primary" @click="submitPayment">确认入账</el-button>
      </template>
    </el-dialog>

    <!-- 多人分工派单弹窗（含智能派单推荐） -->
    <el-dialog v-model="dispatchDialog.visible" title="智能分工派单（五维推荐 + 冲突硬检测）" width="680px">
      <div style="background: #f0fdf4; border: 1px solid #bbf7d0; border-radius: 8px; padding: 10px 12px; margin-bottom: 14px">
        <div style="display: flex; justify-content: space-between; align-items: center; margin-bottom: 8px">
          <div style="font-size: 13px; font-weight: 600; color: #166534">
            智能派单推荐（技能 30% · GPS距离 25% · 负载均衡 20% · 口碑熟客 25%）
          </div>
          <el-button size="small" type="success" :disabled="!dispatchDialog.rec?.recommendedTeam?.length" @click="applyHomeRecommendation">
            一键采纳推荐方案
          </el-button>
        </div>
        <div v-if="dispatchDialog.loadingRec" style="font-size: 12px; color: #64748b">正在综合排班冲突、距离与口碑计算最优人选...</div>
        <div v-else-if="dispatchDialog.rec?.candidates?.length" style="display: flex; flex-direction: column; gap: 6px; max-height: 185px; overflow-y: auto">
          <div
            v-for="c in dispatchDialog.rec.candidates.slice(0, 5)"
            :key="c.employeeId"
            style="display: flex; justify-content: space-between; align-items: center; background: #fff; border: 1px solid #e2e8f0; border-radius: 6px; padding: 6px 10px; font-size: 12px"
          >
            <div>
              <el-tag size="small" :type="c.eligible ? (c.rank === 1 ? 'success' : 'primary') : 'danger'" style="margin-right: 6px">
                {{ c.eligible ? `#${c.rank} · ${c.totalScore}分` : '不可派' }}
              </el-tag>
              <strong>{{ c.fullName }}</strong>
              <span style="color: #64748b; margin-left: 6px">{{ (c.reasons || []).slice(0, 3).join(' · ') }}</span>
            </div>
            <div style="color: #64748b; white-space: nowrap">
              技{{ c.breakdown?.skillScore }} / 距{{ c.breakdown?.distanceScore }} / 负{{ c.breakdown?.workloadScore }} / 质{{ c.breakdown?.qualityScore }}
            </div>
          </div>
        </div>
      </div>

      <div v-for="(item, idx) in dispatchDialog.rows" :key="idx" style="display: grid; grid-template-columns: 1.2fr 1.2fr 80px 56px; gap: 8px; margin-bottom: 10px; align-items: center">
        <el-select v-model="item.employeeId" placeholder="选择员工">
          <el-option v-for="e in employees" :key="e.id" :label="`${e.fullName} (${e.skillsCsv || ''})`" :value="e.id" />
        </el-select>
        <el-input v-model="item.assignedArea" placeholder="负责区域，如 厨房与卫生间" />
        <el-checkbox v-model="item.isLeader">组长</el-checkbox>
        <el-button type="danger" link @click="dispatchDialog.rows.splice(idx, 1)" :disabled="dispatchDialog.rows.length <= 1">删</el-button>
      </div>
      <el-button size="small" plain @click="dispatchDialog.rows.push({ employeeId: null, assignedArea: '客厅与卧室', isLeader: false })">
        + 增加协作员工
      </el-button>
      <template #footer>
        <el-button @click="dispatchDialog.visible = false">取消</el-button>
        <el-button type="primary" @click="submitDispatch">确认派单</el-button>
      </template>
    </el-dialog>

    <!-- 算薪预览与结算 -->
    <el-dialog v-model="settleDialog.visible" title="订单财务结算与员工薪资预览" width="600px">
      <el-table :data="settleDialog.preview" stripe size="small">
        <el-table-column prop="employeeName" label="员工" width="100" />
        <el-table-column prop="assignedArea" label="负责区域" width="120" />
        <el-table-column prop="workHours" label="工时(h)" width="80" />
        <el-table-column label="基础工资" width="90"><template #default="{ row }">¥{{ row.baseWage }}</template></el-table-column>
        <el-table-column label="计件提成" width="90"><template #default="{ row }">¥{{ row.commissionAmount }}</template></el-table-column>
        <el-table-column label="合计" width="100"><template #default="{ row }"><strong>¥{{ row.totalAmount }}</strong></template></el-table-column>
      </el-table>
      <template #footer>
        <el-button @click="settleDialog.visible = false">取消</el-button>
        <el-button type="success" @click="confirmSettle">确认生成薪资并结单</el-button>
      </template>
    </el-dialog>

    <!-- 订单详情抽屉 -->
    <el-drawer v-model="detailDrawer.visible" :title="`订单详情 · ${detailDrawer.data?.orderNo || ''}`" size="600px">
      <div v-if="detailDrawer.data">
        <el-descriptions :column="2" border size="small" style="margin-bottom: 16px">
          <el-descriptions-item label="状态">{{ detailDrawer.data.orderStatusLabel }}</el-descriptions-item>
          <el-descriptions-item label="服务项目">{{ detailDrawer.data.serviceName }}</el-descriptions-item>
          <el-descriptions-item label="客户">{{ detailDrawer.data.customerName }}</el-descriptions-item>
          <el-descriptions-item label="时间">{{ detailDrawer.data.scheduledDate }} {{ detailDrawer.data.startTime }}</el-descriptions-item>
          <el-descriptions-item label="应付/实收">¥{{ detailDrawer.data.payableAmount }} / ¥{{ detailDrawer.data.paidAmount }}</el-descriptions-item>
          <el-descriptions-item label="地址">{{ detailDrawer.data.address }}</el-descriptions-item>
        </el-descriptions>
        <h4 style="margin: 12px 0 8px">状态流转日志（审计留痕）</h4>
        <el-timeline>
          <el-timeline-item v-for="lg in detailDrawer.data.statusLogs" :key="lg.id" :timestamp="lg.createdAt">
            <strong>{{ lg.toStatus }}</strong> · {{ lg.remark }}（{{ lg.operatorName }}）
          </el-timeline-item>
        </el-timeline>
      </div>
    </el-drawer>

    <!-- 新增服务项目 -->
    <el-dialog v-model="svcDialog" title="自定义家庭保洁服务项目" width="460px">
      <el-form :model="svcForm" label-width="96px">
        <el-form-item label="服务名称"><el-input v-model="svcForm.serviceName" placeholder="如 油烟机深度拆洗" /></el-form-item>
        <el-form-item label="计价方式">
          <el-select v-model="svcForm.pricingMode" style="width: 100%">
            <el-option label="固定价格 (FIXED)" value="FIXED" />
            <el-option label="按小时 (HOURLY)" value="HOURLY" />
            <el-option label="按面积 (PER_SQM)" value="PER_SQM" />
          </el-select>
        </el-form-item>
        <el-form-item label="基础单价"><el-input-number v-model="svcForm.basePrice" :min="1" /></el-form-item>
        <el-form-item label="预计时长(h)"><el-input-number v-model="svcForm.estimatedHours" :min="1" /></el-form-item>
        <el-form-item label="所需人数"><el-input-number v-model="svcForm.requiredStaff" :min="1" /></el-form-item>
      </el-form>
      <template #footer>
        <el-button @click="svcDialog = false">取消</el-button>
        <el-button type="primary" @click="saveService">保存</el-button>
      </template>
    </el-dialog>
  </div>
</template>

<script setup lang="ts">
import { onMounted, reactive, ref } from 'vue'
import { ElMessage } from 'element-plus'
import http from '@/api/http'

const tab = ref('orders')
const statusFilter = ref('')
const orders = ref<any[]>([])
const services = ref<any[]>([])
const homeCustomers = ref<any[]>([])
const customerLocations = ref<any[]>([])
const employees = ref<any[]>([])

const statusLabels: Record<string, string> = {
  PENDING_CONFIRM: '待确认', PENDING_QUOTE: '待报价', PENDING_PAYMENT: '待付款',
  PENDING_DISPATCH: '待派单', DISPATCHED: '已派单', PENDING_SERVICE: '待服务',
  IN_SERVICE: '服务中', PENDING_ACCEPTANCE: '待验收', COMPLETED: '已完成',
  SETTLED: '已结算', CANCELLED: '已取消', REFUNDED: '已退款'
}

const createDialog = ref(false)
const svcDialog = ref(false)
const createForm = reactive<any>({
  customerId: null, locationId: null, serviceId: null,
  scheduledDate: new Date().toISOString().slice(0, 10),
  startTime: '14:00:00', endTime: '17:00:00', specialRequirements: ''
})
const svcForm = reactive({ serviceName: '', pricingMode: 'FIXED', basePrice: 260, estimatedHours: 3, requiredStaff: 1 })

const quoteDialog = reactive<any>({ visible: false, orderId: 0, quotedAmount: 0, discountAmount: 0, skipPrepay: false, remark: '' })
const payDialog = reactive<any>({ visible: false, orderId: 0, amount: 0, paymentMethod: 'WECHAT_TRANSFER', referenceNo: '', remark: '' })
const dispatchDialog = reactive<any>({ visible: false, orderId: 0, rows: [], rec: null, loadingRec: false })
const settleDialog = reactive<any>({ visible: false, orderId: 0, preview: [] })
const detailDrawer = reactive<any>({ visible: false, data: null })

function tagType(st: string) {
  if (st === 'SETTLED' || st === 'COMPLETED') return 'success'
  if (st === 'IN_SERVICE' || st === 'DISPATCHED') return 'primary'
  if (st === 'PENDING_DISPATCH' || st === 'PENDING_ACCEPTANCE') return 'warning'
  if (st === 'CANCELLED' || st === 'REFUNDED') return 'danger'
  return 'info'
}

async function load() {
  const [ords, svcs, custs, emps]: any = await Promise.all([
    http.get('/api/v1/tenant/home/orders', { params: { status: statusFilter.value || undefined } }),
    http.get('/api/v1/tenant/home/services'),
    http.get('/api/v1/tenant/customers', { params: { type: 'HOME' } }),
    http.get('/api/v1/tenant/org/employees')
  ])
  orders.value = ords
  services.value = svcs
  homeCustomers.value = custs
  employees.value = emps
}

async function openCreateOrder() {
  if (homeCustomers.value.length > 0 && !createForm.customerId) {
    createForm.customerId = homeCustomers.value[0].id
    await loadCustomerLocations()
  }
  if (services.value.length > 0 && !createForm.serviceId) {
    createForm.serviceId = services.value[0].id
  }
  createDialog.value = true
}

async function loadCustomerLocations() {
  if (!createForm.customerId) return
  customerLocations.value = await http.get(`/api/v1/tenant/customers/${createForm.customerId}/locations`)
  createForm.locationId = customerLocations.value[0]?.id || null
}

async function submitCreateOrder() {
  await http.post('/api/v1/tenant/home/orders', createForm)
  ElMessage.success('家庭预约单已创建')
  createDialog.value = false
  load()
}

async function saveService() {
  await http.post('/api/v1/tenant/home/services', svcForm)
  ElMessage.success('服务项目已保存')
  svcDialog.value = false
  load()
}

async function doConfirm(row: any) {
  await http.post(`/api/v1/tenant/home/orders/${row.id}/confirm`, { remark: '客服已电话核实需求' })
  ElMessage.success('已确认预约，进入报价环节')
  load()
}

function openQuote(row: any) {
  quoteDialog.orderId = row.id
  quoteDialog.quotedAmount = Number(row.quotedAmount)
  quoteDialog.discountAmount = Number(row.discountAmount || 0)
  quoteDialog.skipPrepay = false
  quoteDialog.remark = ''
  quoteDialog.visible = true
}

async function submitQuote() {
  await http.post(`/api/v1/tenant/home/orders/${quoteDialog.orderId}/quote`, quoteDialog)
  ElMessage.success('报价已确认')
  quoteDialog.visible = false
  load()
}

function openPayment(row: any) {
  payDialog.orderId = row.id
  payDialog.amount = Number(row.payableAmount) - Number(row.paidAmount || 0)
  payDialog.referenceNo = 'WX' + Date.now()
  payDialog.remark = '确认收款'
  payDialog.visible = true
}

async function submitPayment() {
  await http.post(`/api/v1/tenant/home/orders/${payDialog.orderId}/payments`, payDialog)
  ElMessage.success('收款流水已入账，订单进入待派单')
  payDialog.visible = false
  load()
}

async function openDispatch(row: any) {
  dispatchDialog.orderId = row.id
  dispatchDialog.rows = [{ employeeId: employees.value[0]?.id || null, assignedArea: '厨房与卫生间', isLeader: true }]
  dispatchDialog.rec = null
  dispatchDialog.loadingRec = true
  dispatchDialog.visible = true
  try {
    dispatchDialog.rec = await http.get(`/api/v1/tenant/dispatch/recommend/home-order/${row.id}`)
  } finally {
    dispatchDialog.loadingRec = false
  }
}

function applyHomeRecommendation() {
  const team = dispatchDialog.rec?.recommendedTeam || []
  if (!team.length) return
  dispatchDialog.rows = team.map((m: any) => ({
    employeeId: m.employeeId,
    assignedArea: m.assignedArea || '全区域',
    isLeader: Boolean(m.isLeader)
  }))
  ElMessage.success(`已采纳智能推荐（${team.length} 人最优组合）`)
}

async function submitDispatch() {
  await http.post(`/api/v1/tenant/home/orders/${dispatchDialog.orderId}/dispatch`, dispatchDialog.rows)
  ElMessage.success('派单成功！任务已推送至员工移动端')
  dispatchDialog.visible = false
  load()
}

async function openSettle(row: any) {
  settleDialog.orderId = row.id
  settleDialog.preview = await http.get(`/api/v1/tenant/home/orders/${row.id}/settlement-preview`)
  settleDialog.visible = true
}

async function confirmSettle() {
  await http.post(`/api/v1/tenant/home/orders/${settleDialog.orderId}/settle`)
  ElMessage.success('结算完成，员工薪资记录已生成')
  settleDialog.visible = false
  load()
}

async function openDetail(id: number) {
  detailDrawer.data = await http.get(`/api/v1/tenant/home/orders/${id}`)
  detailDrawer.visible = true
}

onMounted(load)
</script>
