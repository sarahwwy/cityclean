<template>
  <div>
    <div class="page-header">
      <div>
        <h1>商业保洁项目与质量巡检</h1>
        <p>企业客户 → 服务合同 → 保洁项目 → 服务站点 → 周期计划自动生单 → 主管现场巡检与整改复检</p>
      </div>
      <div style="display: flex; gap: 10px">
        <el-button type="primary" @click="generateTasks">一键生成未来 3 天周期任务（幂等）</el-button>
        <el-button @click="inspDialog = true">登记现场巡检</el-button>
      </div>
    </div>

    <div class="surface-card">
      <el-tabs v-model="tab">
        <el-tab-pane label="服务合同" name="contracts">
          <div class="toolbar-row">
            <div />
            <el-button type="primary" size="small" @click="contractDialog = true">新建商业合同</el-button>
          </div>
          <el-table :data="contracts" stripe size="small">
            <el-table-column prop="contractNo" label="合同编号" width="128" />
            <el-table-column prop="contractName" label="合同名称" min-width="190" show-overflow-tooltip />
            <el-table-column prop="customerName" label="企业客户" width="160" show-overflow-tooltip />
            <el-table-column label="月费 / 总额" width="165">
              <template #default="{ row }">¥{{ row.monthlyAmount }}/月 · 总 ¥{{ row.totalAmount }}</template>
            </el-table-column>
            <el-table-column label="合同周期" width="180">
              <template #default="{ row }">{{ row.startDate }} ~ {{ row.endDate }}</template>
            </el-table-column>
            <el-table-column prop="headcount" label="编制" width="68" />
          </el-table>
        </el-tab-pane>

        <el-tab-pane label="保洁项目与月度毛利" name="projects">
          <div class="toolbar-row">
            <div />
            <el-button type="primary" size="small" @click="projectDialog = true">新建项目</el-button>
          </div>
          <el-table :data="projects" stripe>
            <el-table-column prop="projectCode" label="项目编码" width="130" />
            <el-table-column prop="projectName" label="项目名称" min-width="210" />
            <el-table-column prop="customerName" label="归属企业" width="170" />
            <el-table-column label="月预算" width="110"><template #default="{ row }">¥{{ row.monthlyBudget }}</template></el-table-column>
            <el-table-column label="站点 / 计划" width="120">
              <template #default="{ row }">{{ row.siteCount }} 站点 / {{ row.planCount }} 计划</template>
            </el-table-column>
            <el-table-column label="操作" width="210" fixed="right">
              <template #default="{ row }">
                <el-button size="small" type="primary" plain @click="openSummary(row.id)">月度经营毛利</el-button>
                <el-button size="small" plain @click="openAddSite(row.id)">加站点</el-button>
              </template>
            </el-table-column>
          </el-table>
        </el-tab-pane>

        <el-tab-pane label="服务站点与周期计划" name="plans">
          <div class="toolbar-row">
            <div />
            <el-button type="primary" size="small" @click="planDialog = true">新建周期服务计划</el-button>
          </div>
          <el-table :data="plans" stripe>
            <el-table-column prop="planName" label="计划名称" min-width="180" />
            <el-table-column prop="areaName" label="负责区域" width="140" />
            <el-table-column prop="frequency" label="执行频率" width="100" />
            <el-table-column label="时间段" width="150">
              <template #default="{ row }">{{ row.startTime }} - {{ row.endTime }}</template>
            </el-table-column>
            <el-table-column prop="serviceContent" label="服务内容" min-width="220" />
          </el-table>
        </el-tab-pane>

        <el-tab-pane label="质量巡检与整改闭环" name="quality">
          <h4 style="margin: 0 0 10px">巡检记录</h4>
          <el-table :data="inspections" stripe size="small" style="margin-bottom: 20px">
            <el-table-column prop="inspectedAt" label="巡检时间" width="170" />
            <el-table-column prop="inspectorName" label="巡检人" width="100" />
            <el-table-column prop="score" label="评分" width="80" />
            <el-table-column label="结论" width="90">
              <template #default="{ row }">
                <el-tag :type="row.passed ? 'success' : 'danger'">{{ row.passed ? '合格' : '不合格' }}</el-tag>
              </template>
            </el-table-column>
            <el-table-column prop="issuesFound" label="发现问题" min-width="220" />
          </el-table>

          <h4 style="margin: 0 0 10px">整改任务闭环</h4>
          <el-table :data="rectifications" stripe size="small">
            <el-table-column prop="id" label="整改单#" width="85" />
            <el-table-column prop="issueDescription" label="问题描述" min-width="220" />
            <el-table-column prop="dueAt" label="整改期限" width="170" />
            <el-table-column label="状态" width="110">
              <template #default="{ row }">
                <el-tag :type="row.status === 'CLOSED' ? 'success' : row.status === 'SUBMITTED' ? 'warning' : 'danger'">
                  {{ row.status }}
                </el-tag>
              </template>
            </el-table-column>
            <el-table-column prop="recheckComment" label="复检意见" min-width="150" />
            <el-table-column label="操作" width="170" fixed="right">
              <template #default="{ row }">
                <el-button v-if="row.status !== 'CLOSED'" size="small" type="success" plain @click="recheck(row.id, true)">复检通过</el-button>
                <el-button v-if="row.status !== 'CLOSED'" size="small" type="danger" plain @click="recheck(row.id, false)">退回</el-button>
              </template>
            </el-table-column>
          </el-table>
        </el-tab-pane>

        <el-tab-pane label="月度自动账单与回款" name="bills">
          <div class="toolbar-row">
            <div class="toolbar-left">
              <el-date-picker v-model="billMonth" type="month" value-format="YYYY-MM" placeholder="选择账期月份" style="width: 150px" />
              <el-button type="primary" size="small" @click="generateBills">一键自动核算并生成月度账单</el-button>
            </div>
            <el-button size="small" @click="load">刷新</el-button>
          </div>
          <el-table :data="bills" stripe size="small">
            <el-table-column prop="billNo" label="账单号" width="155" />
            <el-table-column prop="billMonth" label="账期" width="84" />
            <el-table-column prop="projectName" label="商业项目" min-width="160" show-overflow-tooltip />
            <el-table-column label="收入 / 成本" width="160">
              <template #default="{ row }">
                <div>收入 ¥{{ row.contractRevenue }}</div>
                <div style="font-size: 11px; color: #64748b">人 ¥{{ row.laborCost }} · 料 ¥{{ row.materialCost }} · 杂 ¥{{ row.otherExpense }}</div>
              </template>
            </el-table-column>
            <el-table-column label="毛利 / 毛利率" width="128">
              <template #default="{ row }">
                <strong style="color: #0f766e">¥{{ row.grossProfit }}</strong>
                <div style="font-size: 11px; color: #64748b">{{ row.grossMarginPct }}%</div>
              </template>
            </el-table-column>
            <el-table-column label="已回款" width="95">
              <template #default="{ row }">¥{{ row.paidAmount }}</template>
            </el-table-column>
            <el-table-column label="状态" width="96">
              <template #default="{ row }">
                <el-tag size="small" :type="row.billStatus === 'PAID' ? 'success' : row.billStatus === 'ISSUED' ? 'warning' : 'info'">
                  {{ row.billStatus }}
                </el-tag>
              </template>
            </el-table-column>
            <el-table-column label="操作" width="155">
              <template #default="{ row }">
                <el-button v-if="row.billStatus === 'DRAFT'" size="small" type="primary" plain @click="issueBill(row.id)">出账</el-button>
                <el-button v-if="row.billStatus !== 'PAID'" size="small" type="success" plain @click="openBillPay(row)">登记回款</el-button>
              </template>
            </el-table-column>
          </el-table>
        </el-tab-pane>
      </el-tabs>
    </div>

    <!-- 项目月度毛利抽屉 -->
    <el-drawer v-model="summaryDrawer.visible" title="商业保洁项目月度经营分析（真实成本核算）" size="500px">
      <div v-if="summaryDrawer.data">
        <h3 style="margin-top: 0">{{ summaryDrawer.data.projectName }}</h3>
        <div class="kpi-grid" style="grid-template-columns: 1fr 1fr">
          <div class="kpi-card">
            <div class="kpi-label">当月合同收入</div>
            <div class="kpi-value" style="font-size: 22px">¥{{ summaryDrawer.data.monthlyRevenue }}</div>
          </div>
          <div class="kpi-card">
            <div class="kpi-label">真实核算项目毛利</div>
            <div class="kpi-value" style="font-size: 22px; color: #0f766e">¥{{ summaryDrawer.data.grossProfit }}</div>
          </div>
          <div class="kpi-card">
            <div class="kpi-label">打卡核算人工成本</div>
            <div class="kpi-value" style="font-size: 20px">¥{{ summaryDrawer.data.laborCost }}</div>
            <div class="kpi-sub">累计工时 {{ summaryDrawer.data.totalWorkHours }} 小时</div>
          </div>
          <div class="kpi-card">
            <div class="kpi-label">真实耗材 + 其他支出</div>
            <div class="kpi-value" style="font-size: 20px">¥{{ Number(summaryDrawer.data.materialCost || 0) + Number(summaryDrawer.data.otherExpense || 0) }}</div>
            <div class="kpi-sub">耗材 ¥{{ summaryDrawer.data.materialCost || 0 }} · 其他 ¥{{ summaryDrawer.data.otherExpense || 0 }}</div>
          </div>
          <div class="kpi-card">
            <div class="kpi-label">质量均分 / 完成率</div>
            <div class="kpi-value" style="font-size: 20px">{{ summaryDrawer.data.avgQualityScore }} 分</div>
            <div class="kpi-sub">任务完成率 {{ summaryDrawer.data.completionRate }}%</div>
          </div>
        </div>
      </div>
    </el-drawer>

    <!-- 新建商业合同 -->
    <el-dialog v-model="contractDialog" title="新建商业服务合同" width="500px">
      <el-form :model="contractForm" label-width="96px">
        <el-form-item label="企业客户">
          <el-select v-model="contractForm.customerId" style="width: 100%">
            <el-option v-for="c in enterpriseCustomers" :key="c.id" :label="c.customerName" :value="c.id" />
          </el-select>
        </el-form-item>
        <el-form-item label="合同名称"><el-input v-model="contractForm.contractName" /></el-form-item>
        <el-form-item label="月度费用"><el-input-number v-model="contractForm.monthlyAmount" :min="100" /></el-form-item>
        <el-form-item label="合同总额"><el-input-number v-model="contractForm.totalAmount" :min="100" /></el-form-item>
        <el-form-item label="开始日期"><el-date-picker v-model="contractForm.startDate" type="date" value-format="YYYY-MM-DD" style="width: 100%" /></el-form-item>
        <el-form-item label="结束日期"><el-date-picker v-model="contractForm.endDate" type="date" value-format="YYYY-MM-DD" style="width: 100%" /></el-form-item>
        <el-form-item label="服务标准"><el-input v-model="contractForm.serviceStandard" type="textarea" /></el-form-item>
      </el-form>
      <template #footer>
        <el-button @click="contractDialog = false">取消</el-button>
        <el-button type="primary" @click="saveContract">保存合同</el-button>
      </template>
    </el-dialog>

    <!-- 新建项目 -->
    <el-dialog v-model="projectDialog" title="新建商业保洁项目" width="460px">
      <el-form :model="projectForm" label-width="92px">
        <el-form-item label="关联合同">
          <el-select v-model="projectForm.contractId" style="width: 100%">
            <el-option v-for="c in contracts" :key="c.id" :label="c.contractName" :value="c.id" />
          </el-select>
        </el-form-item>
        <el-form-item label="项目名称"><el-input v-model="projectForm.projectName" /></el-form-item>
        <el-form-item label="月度预算"><el-input-number v-model="projectForm.monthlyBudget" :min="0" /></el-form-item>
        <el-form-item label="编制人数"><el-input-number v-model="projectForm.headcount" :min="1" /></el-form-item>
      </el-form>
      <template #footer>
        <el-button @click="projectDialog = false">取消</el-button>
        <el-button type="primary" @click="saveProject">保存</el-button>
      </template>
    </el-dialog>

    <!-- 新增站点 -->
    <el-dialog v-model="siteDialog" title="新增项目服务站点" width="460px">
      <el-form :model="siteForm" label-width="92px">
        <el-form-item label="站点名称"><el-input v-model="siteForm.siteName" placeholder="如 B座 1-5F" /></el-form-item>
        <el-form-item label="详细地址"><el-input v-model="siteForm.address" /></el-form-item>
        <el-form-item label="纬度"><el-input-number v-model="siteForm.latitude" :precision="6" /></el-form-item>
        <el-form-item label="经度"><el-input-number v-model="siteForm.longitude" :precision="6" /></el-form-item>
      </el-form>
      <template #footer>
        <el-button @click="siteDialog = false">取消</el-button>
        <el-button type="primary" @click="saveSite">保存站点</el-button>
      </template>
    </el-dialog>

    <!-- 新建周期计划 -->
    <el-dialog v-model="planDialog" title="新建商业周期服务计划" width="480px">
      <el-form :model="planForm" label-width="92px">
        <el-form-item label="所属项目">
          <el-select v-model="planForm.projectId" style="width: 100%">
            <el-option v-for="p in projects" :key="p.id" :label="p.projectName" :value="p.id" />
          </el-select>
        </el-form-item>
        <el-form-item label="服务站点">
          <el-select v-model="planForm.siteId" style="width: 100%">
            <el-option v-for="s in sites" :key="s.id" :label="s.siteName" :value="s.id" />
          </el-select>
        </el-form-item>
        <el-form-item label="计划名称"><el-input v-model="planForm.planName" /></el-form-item>
        <el-form-item label="清洁区域"><el-input v-model="planForm.areaName" placeholder="如 大厅与卫生间" /></el-form-item>
        <el-form-item label="频率">
          <el-select v-model="planForm.frequency" style="width: 100%">
            <el-option label="每日 (DAILY)" value="DAILY" />
            <el-option label="每周 (WEEKLY)" value="WEEKLY" />
            <el-option label="每月 (MONTHLY)" value="MONTHLY" />
          </el-select>
        </el-form-item>
        <div style="display: grid; grid-template-columns: 1fr 1fr; gap: 10px">
          <el-form-item label="开始"><el-input v-model="planForm.startTime" /></el-form-item>
          <el-form-item label="结束"><el-input v-model="planForm.endTime" /></el-form-item>
        </div>
        <el-form-item label="工作内容"><el-input v-model="planForm.serviceContent" /></el-form-item>
      </el-form>
      <template #footer>
        <el-button @click="planDialog = false">取消</el-button>
        <el-button type="primary" @click="savePlan">保存计划</el-button>
      </template>
    </el-dialog>

    <!-- 登记巡检 -->
    <el-dialog v-model="inspDialog" title="主管现场质量巡检" width="480px">
      <el-form :model="inspForm" label-width="96px">
        <el-form-item label="所属项目">
          <el-select v-model="inspForm.projectId" style="width: 100%">
            <el-option v-for="p in projects" :key="p.id" :label="p.projectName" :value="p.id" />
          </el-select>
        </el-form-item>
        <el-form-item label="巡检站点">
          <el-select v-model="inspForm.siteId" style="width: 100%">
            <el-option v-for="s in sites" :key="s.id" :label="s.siteName" :value="s.id" />
          </el-select>
        </el-form-item>
        <el-form-item label="质量评分">
          <el-slider v-model="inspForm.score" :min="0" :max="100" show-input />
        </el-form-item>
        <el-form-item label="巡检结论">
          <el-switch v-model="inspForm.passed" active-text="合格" inactive-text="不合格（自动建整改任务）" />
        </el-form-item>
        <el-form-item label="发现问题"><el-input v-model="inspForm.issuesFound" type="textarea" placeholder="不合格时必填问题描述" /></el-form-item>
        <el-form-item v-if="!inspForm.passed" label="整改责任人">
          <el-select v-model="inspForm.assigneeEmployeeId" clearable style="width: 100%">
            <el-option v-for="e in employees" :key="e.id" :label="e.fullName" :value="e.id" />
          </el-select>
        </el-form-item>
      </el-form>
      <template #footer>
        <el-button @click="inspDialog = false">取消</el-button>
        <el-button type="primary" @click="saveInspection">提交巡检</el-button>
      </template>
    </el-dialog>

    <!-- 商业账单回款 -->
    <el-dialog v-model="billPayDialog.visible" title="登记商业账单回款（入不可变流水账本）" width="440px">
      <el-form label-width="96px">
        <el-form-item label="回款金额(元)"><el-input-number v-model="billPayDialog.amount" :min="1" /></el-form-item>
        <el-form-item label="收款方式">
          <el-select v-model="billPayDialog.paymentMethod" style="width: 100%">
            <el-option label="对公银行转账" value="BANK_TRANSFER" />
            <el-option label="微信/支付宝" value="WECHAT_TRANSFER" />
          </el-select>
        </el-form-item>
        <el-form-item label="银行回单号"><el-input v-model="billPayDialog.referenceNo" /></el-form-item>
        <el-form-item label="备注"><el-input v-model="billPayDialog.remark" /></el-form-item>
      </el-form>
      <template #footer>
        <el-button @click="billPayDialog.visible = false">取消</el-button>
        <el-button type="primary" @click="submitBillPay">确认入账</el-button>
      </template>
    </el-dialog>
  </div>
</template>

<script setup lang="ts">
import { onMounted, reactive, ref } from 'vue'
import { ElMessage } from 'element-plus'
import http from '@/api/http'

const tab = ref('contracts')
const billMonth = ref(new Date().toISOString().slice(0, 7))
const contracts = ref<any[]>([])
const projects = ref<any[]>([])
const sites = ref<any[]>([])
const plans = ref<any[]>([])
const inspections = ref<any[]>([])
const rectifications = ref<any[]>([])
const bills = ref<any[]>([])
const enterpriseCustomers = ref<any[]>([])
const employees = ref<any[]>([])

const contractDialog = ref(false)
const projectDialog = ref(false)
const siteDialog = ref(false)
const planDialog = ref(false)
const inspDialog = ref(false)
const summaryDrawer = reactive<any>({ visible: false, data: null })
const billPayDialog = reactive<any>({ visible: false, billId: 0, amount: 0, paymentMethod: 'BANK_TRANSFER', referenceNo: '', remark: '' })

const contractForm = reactive<any>({ customerId: null, contractName: '', monthlyAmount: 30000, totalAmount: 360000, startDate: '2026-12-01', endDate: '2027-11-30', serviceStandard: 'A级写字楼日常清洁标准' })
const projectForm = reactive<any>({ contractId: null, projectName: '', monthlyBudget: 30000, headcount: 4 })
const siteForm = reactive<any>({ projectId: null, siteName: '', address: '', latitude: 31.2361, longitude: 121.5055 })
const planForm = reactive<any>({ projectId: null, siteId: null, planName: '', areaName: '办公区', frequency: 'DAILY', startTime: '08:00:00', endTime: '11:00:00', serviceContent: '日常地面与桌面保洁' })
const inspForm = reactive<any>({ projectId: null, siteId: null, score: 72, passed: false, issuesFound: '', assigneeEmployeeId: null })

async function load() {
  const [cts, prjs, sts, pls, insps, rects, bls, custs, emps]: any = await Promise.all([
    http.get('/api/v1/tenant/commercial/contracts'),
    http.get('/api/v1/tenant/commercial/projects'),
    http.get('/api/v1/tenant/commercial/sites'),
    http.get('/api/v1/tenant/commercial/plans'),
    http.get('/api/v1/tenant/commercial/inspections'),
    http.get('/api/v1/tenant/commercial/rectifications'),
    http.get('/api/v1/tenant/commercial/bills'),
    http.get('/api/v1/tenant/customers', { params: { type: 'ENTERPRISE' } }),
    http.get('/api/v1/tenant/org/employees')
  ])
  contracts.value = cts
  projects.value = prjs
  sites.value = sts
  plans.value = pls
  inspections.value = insps
  rectifications.value = rects
  bills.value = bls
  enterpriseCustomers.value = custs
  employees.value = emps
  if (prjs[0] && !inspForm.projectId) inspForm.projectId = prjs[0].id
  if (sts[0] && !inspForm.siteId) inspForm.siteId = sts[0].id
}

async function generateBills() {
  const res: any = await http.post(`/api/v1/tenant/commercial/bills/generate?billMonth=${billMonth.value}`)
  ElMessage.success(`账期 ${res.billMonth} 自动核算完成：新建 ${res.createdCount} 份，刷新 ${res.updatedCount} 份`)
  load()
}

async function issueBill(id: number) {
  await http.post(`/api/v1/tenant/commercial/bills/${id}/issue`)
  ElMessage.success('账单已正式出账并发送通知')
  load()
}

function openBillPay(row: any) {
  billPayDialog.billId = row.id
  billPayDialog.amount = Math.max(0, Number(row.contractRevenue) - Number(row.paidAmount || 0))
  billPayDialog.referenceNo = 'BANK-' + Date.now()
  billPayDialog.remark = `商业账单 ${row.billNo} 对公回款`
  billPayDialog.visible = true
}

async function submitBillPay() {
  await http.post(`/api/v1/tenant/commercial/bills/${billPayDialog.billId}/payments`, billPayDialog)
  ElMessage.success('商业账单回款已入账')
  billPayDialog.visible = false
  load()
}

async function generateTasks() {
  const res: any = await http.post('/api/v1/tenant/commercial/plans/generate-tasks?days=3')
  ElMessage.success(`幂等任务生成完成：本次新生成 ${res.generatedCount} 条商业日常任务`)
}

async function openSummary(projectId: number) {
  summaryDrawer.data = await http.get(`/api/v1/tenant/commercial/projects/${projectId}/summary`)
  summaryDrawer.visible = true
}

function openAddSite(projectId: number) {
  siteForm.projectId = projectId
  siteDialog.value = true
}

async function saveContract() {
  await http.post('/api/v1/tenant/commercial/contracts', contractForm)
  ElMessage.success('商业合同已创建')
  contractDialog.value = false
  load()
}

async function saveProject() {
  await http.post('/api/v1/tenant/commercial/projects', projectForm)
  ElMessage.success('商业项目已创建')
  projectDialog.value = false
  load()
}

async function saveSite() {
  await http.post('/api/v1/tenant/commercial/sites', siteForm)
  ElMessage.success('服务站点已添加')
  siteDialog.value = false
  load()
}

async function savePlan() {
  await http.post('/api/v1/tenant/commercial/plans', planForm)
  ElMessage.success('周期计划已创建')
  planDialog.value = false
  load()
}

async function saveInspection() {
  const res: any = await http.post('/api/v1/tenant/commercial/inspections', inspForm)
  ElMessage.success(res.rectification ? '巡检不合格，已自动创建整改单与整改任务' : '巡检记录已保存（合格）')
  inspDialog.value = false
  load()
}

async function recheck(id: number, passed: boolean) {
  await http.post(`/api/v1/tenant/commercial/rectifications/${id}/recheck`, {
    passed,
    comment: passed ? '复检合格关闭' : '仍未达标请继续整改'
  })
  ElMessage.success(passed ? '整改已关闭' : '已退回继续整改')
  load()
}

onMounted(load)
</script>
