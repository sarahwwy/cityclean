<template>
  <div>
    <div class="page-header">
      <div>
        <h1>物资库存与设备领还管理</h1>
        <p>耗材出入库自动触发安全库存预警（RabbitMQ）并归集至商业项目真实物料成本；设备领用/归还/报修自动联动维保任务</p>
      </div>
      <div style="display: flex; gap: 10px">
        <el-button type="primary" @click="itemDialog = true">新增耗材</el-button>
        <el-button @click="eqDialog = true">登记设备资产</el-button>
        <el-button @click="expDialog = true">登记项目支出</el-button>
      </div>
    </div>

    <div class="surface-card">
      <el-tabs v-model="tab">
        <el-tab-pane label="耗材库存与预警" name="inventory">
          <div class="toolbar-row">
            <div class="toolbar-left">
              <el-checkbox v-model="lowStockOnly" @change="load">仅看低库存预警物品</el-checkbox>
            </div>
            <el-button size="small" @click="load">刷新</el-button>
          </div>
          <el-table :data="inventory" stripe size="small">
            <el-table-column prop="itemCode" label="编码" width="110" />
            <el-table-column prop="itemName" label="耗材名称" min-width="190" show-overflow-tooltip />
            <el-table-column prop="category" label="分类" width="115" />
            <el-table-column label="单价" width="90"><template #default="{ row }">¥{{ row.unitCost }}/{{ row.unit }}</template></el-table-column>
            <el-table-column label="当前库存 / 预警线" width="150">
              <template #default="{ row }">
                <strong :style="{ color: row.lowStock ? '#dc2626' : '#0f766e' }">{{ row.currentStock }}</strong>
                / {{ row.minStock }} {{ row.unit }}
                <el-tag v-if="row.lowStock" size="small" type="danger" style="margin-left: 6px">低库存</el-tag>
              </template>
            </el-table-column>
            <el-table-column prop="storageLocation" label="库位" width="120" />
            <el-table-column label="操作" width="155">
              <template #default="{ row }">
                <el-button size="small" type="success" plain @click="openStockTx(row, 'IN')">入库</el-button>
                <el-button size="small" type="warning" plain @click="openStockTx(row, 'OUT')">出库领用</el-button>
              </template>
            </el-table-column>
          </el-table>
        </el-tab-pane>

        <el-tab-pane label="出入库成本流水" name="stockTx">
          <el-table :data="stockTxs" stripe size="small">
            <el-table-column prop="createdAt" label="时间" width="160" />
            <el-table-column prop="itemName" label="耗材" min-width="160" show-overflow-tooltip />
            <el-table-column label="类型" width="80">
              <template #default="{ row }">
                <el-tag size="small" :type="row.txType === 'IN' ? 'success' : 'warning'">{{ row.txType }}</el-tag>
              </template>
            </el-table-column>
            <el-table-column label="数量" width="90"><template #default="{ row }">{{ row.quantity }} {{ row.unit }}</template></el-table-column>
            <el-table-column label="成本总额" width="100"><template #default="{ row }">¥{{ row.totalCost }}</template></el-table-column>
            <el-table-column prop="projectId" label="归属项目#" width="95" />
            <el-table-column prop="employeeName" label="领用人" width="100" />
            <el-table-column prop="remark" label="备注" min-width="160" show-overflow-tooltip />
          </el-table>
        </el-tab-pane>

        <el-tab-pane label="设备资产领还与维保" name="equipment">
          <el-table :data="equipment" stripe size="small">
            <el-table-column prop="assetCode" label="资产号" width="105" />
            <el-table-column prop="equipmentName" label="设备名称" min-width="170" show-overflow-tooltip />
            <el-table-column prop="model" label="型号" width="135" show-overflow-tooltip />
            <el-table-column label="状态" width="105">
              <template #default="{ row }">
                <el-tag size="small" :type="row.status === 'AVAILABLE' ? 'success' : row.status === 'IN_USE' ? 'primary' : 'danger'">
                  {{ eqStatusText(row.status) }}
                </el-tag>
              </template>
            </el-table-column>
            <el-table-column label="当前保管人" width="110">
              <template #default="{ row }">{{ row.currentHolderName || '在库' }}</template>
            </el-table-column>
            <el-table-column prop="nextMaintenanceDate" label="下次保养日" width="110" />
            <el-table-column label="操作" width="215">
              <template #default="{ row }">
                <el-button v-if="row.status === 'AVAILABLE'" size="small" type="primary" plain @click="openCheckout(row)">领用</el-button>
                <el-button v-if="row.status === 'IN_USE'" size="small" type="success" plain @click="doReturn(row)">归还</el-button>
                <el-button v-if="row.status !== 'MAINTENANCE'" size="small" type="danger" plain @click="openRepair(row)">报修</el-button>
                <el-button v-if="row.status === 'MAINTENANCE'" size="small" type="success" @click="openMaintDone(row)">维修完工</el-button>
              </template>
            </el-table-column>
          </el-table>
        </el-tab-pane>

        <el-tab-pane label="项目经营支出" name="expenses">
          <el-table :data="expenses" stripe size="small">
            <el-table-column prop="expenseDate" label="支出日期" width="115" />
            <el-table-column prop="projectId" label="关联项目#" width="100" />
            <el-table-column prop="category" label="类别" width="110" />
            <el-table-column label="金额" width="110"><template #default="{ row }"><strong>¥{{ row.amount }}</strong></template></el-table-column>
            <el-table-column prop="remark" label="说明" min-width="220" />
          </el-table>
        </el-tab-pane>
      </el-tabs>
    </div>

    <!-- 新增耗材 -->
    <el-dialog v-model="itemDialog" title="新增保洁耗材档案" width="460px">
      <el-form :model="itemForm" label-width="92px">
        <el-form-item label="耗材名称"><el-input v-model="itemForm.itemName" /></el-form-item>
        <el-form-item label="分类">
          <el-select v-model="itemForm.category" style="width: 100%">
            <el-option label="清洁剂 (CLEANER)" value="CLEANER" />
            <el-option label="消毒用品 (DISINFECTANT)" value="DISINFECTANT" />
            <el-option label="日常耗材 (CONSUMABLE)" value="CONSUMABLE" />
            <el-option label="保洁工具 (TOOL)" value="TOOL" />
          </el-select>
        </el-form-item>
        <el-form-item label="单位"><el-input v-model="itemForm.unit" placeholder="瓶/桶/包" /></el-form-item>
        <el-form-item label="单价(元)"><el-input-number v-model="itemForm.unitCost" :min="0" /></el-form-item>
        <el-form-item label="初始库存"><el-input-number v-model="itemForm.currentStock" :min="0" /></el-form-item>
        <el-form-item label="预警阈值"><el-input-number v-model="itemForm.minStock" :min="0" /></el-form-item>
        <el-form-item label="库位"><el-input v-model="itemForm.storageLocation" /></el-form-item>
      </el-form>
      <template #footer>
        <el-button @click="itemDialog = false">取消</el-button>
        <el-button type="primary" @click="saveItem">保存</el-button>
      </template>
    </el-dialog>

    <!-- 出入库弹窗 -->
    <el-dialog v-model="txDialog.visible" :title="`${txDialog.txType === 'IN' ? '采购入库' : '出库领用'} — ${txDialog.itemName}`" width="460px">
      <el-form label-width="96px">
        <el-form-item label="数量"><el-input-number v-model="txDialog.quantity" :min="1" /></el-form-item>
        <el-form-item v-if="txDialog.txType === 'OUT'" label="归属商业项目">
          <el-select v-model="txDialog.projectId" clearable placeholder="选填（计入该项目月度耗材成本）" style="width: 100%">
            <el-option v-for="p in projects" :key="p.id" :label="p.projectName" :value="p.id" />
          </el-select>
        </el-form-item>
        <el-form-item label="领用/经手员工">
          <el-select v-model="txDialog.employeeId" clearable style="width: 100%">
            <el-option v-for="e in employees" :key="e.id" :label="e.fullName" :value="e.id" />
          </el-select>
        </el-form-item>
        <el-form-item label="备注"><el-input v-model="txDialog.remark" /></el-form-item>
      </el-form>
      <template #footer>
        <el-button @click="txDialog.visible = false">取消</el-button>
        <el-button type="primary" @click="submitStockTx">确认提交</el-button>
      </template>
    </el-dialog>

    <!-- 新增设备 -->
    <el-dialog v-model="eqDialog" title="登记保洁设备资产" width="450px">
      <el-form :model="eqForm" label-width="92px">
        <el-form-item label="设备名称"><el-input v-model="eqForm.equipmentName" placeholder="如 高压蒸汽清洗机" /></el-form-item>
        <el-form-item label="型号规格"><el-input v-model="eqForm.model" /></el-form-item>
        <el-form-item label="采购价格"><el-input-number v-model="eqForm.purchaseCost" :min="0" /></el-form-item>
      </el-form>
      <template #footer>
        <el-button @click="eqDialog = false">取消</el-button>
        <el-button type="primary" @click="saveEq">保存</el-button>
      </template>
    </el-dialog>

    <!-- 设备领用 -->
    <el-dialog v-model="checkoutDialog.visible" title="设备领用登记" width="440px">
      <el-form label-width="92px">
        <el-form-item label="领用员工">
          <el-select v-model="checkoutDialog.employeeId" style="width: 100%">
            <el-option v-for="e in employees" :key="e.id" :label="e.fullName" :value="e.id" />
          </el-select>
        </el-form-item>
        <el-form-item label="使用项目">
          <el-select v-model="checkoutDialog.projectId" clearable style="width: 100%">
            <el-option v-for="p in projects" :key="p.id" :label="p.projectName" :value="p.id" />
          </el-select>
        </el-form-item>
        <el-form-item label="备注"><el-input v-model="checkoutDialog.notes" /></el-form-item>
      </el-form>
      <template #footer>
        <el-button @click="checkoutDialog.visible = false">取消</el-button>
        <el-button type="primary" @click="submitCheckout">确认领用</el-button>
      </template>
    </el-dialog>

    <!-- 报修 -->
    <el-dialog v-model="repairDialog.visible" title="设备报修（自动创建维保任务）" width="440px">
      <el-form label-width="92px">
        <el-form-item label="故障描述"><el-input v-model="repairDialog.notes" type="textarea" /></el-form-item>
        <el-form-item label="指派维保人">
          <el-select v-model="repairDialog.assigneeEmployeeId" clearable style="width: 100%">
            <el-option v-for="e in employees" :key="e.id" :label="e.fullName" :value="e.id" />
          </el-select>
        </el-form-item>
      </el-form>
      <template #footer>
        <el-button @click="repairDialog.visible = false">取消</el-button>
        <el-button type="danger" @click="submitRepair">提交报修</el-button>
      </template>
    </el-dialog>

    <!-- 维修完工 -->
    <el-dialog v-model="maintDialog.visible" title="维修完工归库" width="420px">
      <el-form label-width="92px">
        <el-form-item label="维修费用(元)"><el-input-number v-model="maintDialog.repairCost" :min="0" /></el-form-item>
        <el-form-item label="维保记录"><el-input v-model="maintDialog.notes" /></el-form-item>
      </el-form>
      <template #footer>
        <el-button @click="maintDialog.visible = false">取消</el-button>
        <el-button type="success" @click="submitMaintDone">确认完工</el-button>
      </template>
    </el-dialog>

    <!-- 登记项目支出 -->
    <el-dialog v-model="expDialog" title="登记经营/项目支出" width="440px">
      <el-form :model="expForm" label-width="92px">
        <el-form-item label="关联项目">
          <el-select v-model="expForm.projectId" clearable style="width: 100%">
            <el-option v-for="p in projects" :key="p.id" :label="p.projectName" :value="p.id" />
          </el-select>
        </el-form-item>
        <el-form-item label="费用类别">
          <el-select v-model="expForm.category" style="width: 100%">
            <el-option label="外协费用 (SUBCONTRACT)" value="SUBCONTRACT" />
            <el-option label="设备费用 (EQUIPMENT)" value="EQUIPMENT" />
            <el-option label="物料采购 (MATERIAL)" value="MATERIAL" />
            <el-option label="其他支出 (OTHER)" value="OTHER" />
          </el-select>
        </el-form-item>
        <el-form-item label="金额(元)"><el-input-number v-model="expForm.amount" :min="1" /></el-form-item>
        <el-form-item label="支出说明"><el-input v-model="expForm.remark" /></el-form-item>
      </el-form>
      <template #footer>
        <el-button @click="expDialog = false">取消</el-button>
        <el-button type="primary" @click="saveExp">保存支出</el-button>
      </template>
    </el-dialog>
  </div>
</template>

<script setup lang="ts">
import { onMounted, reactive, ref } from 'vue'
import { ElMessage } from 'element-plus'
import http from '@/api/http'
import { useAuthStore } from '@/stores/auth'

const auth = useAuthStore()
const tab = ref('inventory')
const lowStockOnly = ref(false)
const inventory = ref<any[]>([])
const stockTxs = ref<any[]>([])
const equipment = ref<any[]>([])
const expenses = ref<any[]>([])
const employees = ref<any[]>([])
const projects = ref<any[]>([])

const itemDialog = ref(false)
const eqDialog = ref(false)
const expDialog = ref(false)

const itemForm = reactive({ itemName: '', category: 'CLEANER', unit: '瓶', unitCost: 35, currentStock: 20, minStock: 10, storageLocation: '总仓 A区' })
const eqForm = reactive({ equipmentName: '', model: '', purchaseCost: 3000 })
const expForm = reactive<any>({ projectId: null, category: 'OTHER', amount: 500, remark: '' })

const txDialog = reactive<any>({ visible: false, itemId: 0, itemName: '', txType: 'OUT', quantity: 2, projectId: null, employeeId: null, remark: '' })
const checkoutDialog = reactive<any>({ visible: false, id: 0, employeeId: null, projectId: null, notes: '' })
const repairDialog = reactive<any>({ visible: false, id: 0, notes: '', assigneeEmployeeId: null })
const maintDialog = reactive<any>({ visible: false, id: 0, repairCost: 0, notes: '保养试机正常' })

function eqStatusText(s: string) {
  return ({ AVAILABLE: '在库可用', IN_USE: '借用中', MAINTENANCE: '维保中', RETIRED: '已报废' } as any)[s] || s
}

async function load() {
  const [inv, txs, eqs, exps, emps]: any = await Promise.all([
    http.get('/api/v1/tenant/resources/inventory', { params: { lowStockOnly: lowStockOnly.value || undefined } }),
    http.get('/api/v1/tenant/resources/stock-transactions'),
    http.get('/api/v1/tenant/resources/equipment'),
    http.get('/api/v1/tenant/resources/expenses'),
    http.get('/api/v1/tenant/org/employees')
  ])
  inventory.value = inv
  stockTxs.value = txs
  equipment.value = eqs
  expenses.value = exps
  employees.value = emps
  if (auth.hasFeature('COMMERCIAL_CLEANING')) {
    try {
      projects.value = await http.get('/api/v1/tenant/commercial/projects')
    } catch {}
  }
}

async function saveItem() {
  await http.post('/api/v1/tenant/resources/inventory', itemForm)
  ElMessage.success('耗材已入档')
  itemDialog.value = false
  load()
}

function openStockTx(row: any, txType: string) {
  txDialog.itemId = row.id
  txDialog.itemName = row.itemName
  txDialog.txType = txType
  txDialog.quantity = 2
  txDialog.projectId = projects.value[0]?.id || null
  txDialog.employeeId = employees.value[0]?.id || null
  txDialog.remark = ''
  txDialog.visible = true
}

async function submitStockTx() {
  await http.post('/api/v1/tenant/resources/stock-transactions', txDialog)
  ElMessage.success(txDialog.txType === 'IN' ? '入库成功' : '出库成功，已同步成本与库存预警检测')
  txDialog.visible = false
  load()
}

async function saveEq() {
  await http.post('/api/v1/tenant/resources/equipment', eqForm)
  ElMessage.success('设备资产已登记')
  eqDialog.value = false
  load()
}

function openCheckout(row: any) {
  checkoutDialog.id = row.id
  checkoutDialog.employeeId = employees.value[0]?.id || null
  checkoutDialog.projectId = projects.value[0]?.id || null
  checkoutDialog.notes = ''
  checkoutDialog.visible = true
}

async function submitCheckout() {
  await http.post(`/api/v1/tenant/resources/equipment/${checkoutDialog.id}/checkout`, checkoutDialog)
  ElMessage.success('设备领用登记成功')
  checkoutDialog.visible = false
  load()
}

async function doReturn(row: any) {
  await http.post(`/api/v1/tenant/resources/equipment/${row.id}/return`, { notes: '设备完好归还入库' })
  ElMessage.success('设备已归还入库')
  load()
}

function openRepair(row: any) {
  repairDialog.id = row.id
  repairDialog.notes = ''
  repairDialog.assigneeEmployeeId = null
  repairDialog.visible = true
}

async function submitRepair() {
  await http.post(`/api/v1/tenant/resources/equipment/${repairDialog.id}/repair`, repairDialog)
  ElMessage.success('已报修并自动生成设备维保任务与通知')
  repairDialog.visible = false
  load()
}

function openMaintDone(row: any) {
  maintDialog.id = row.id
  maintDialog.repairCost = 0
  maintDialog.notes = '检修完成恢复可用'
  maintDialog.visible = true
}

async function submitMaintDone() {
  await http.post(`/api/v1/tenant/resources/equipment/${maintDialog.id}/maintenance-done`, maintDialog)
  ElMessage.success('设备维保完工，已恢复可用状态')
  maintDialog.visible = false
  load()
}

async function saveExp() {
  await http.post('/api/v1/tenant/resources/expenses', expForm)
  ElMessage.success('支出记录已保存')
  expDialog.value = false
  load()
}

onMounted(load)
</script>
