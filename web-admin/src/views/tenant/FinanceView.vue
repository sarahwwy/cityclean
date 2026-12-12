<template>
  <div>
    <div class="page-header">
      <div>
        <h1>财务流水与员工薪资结算</h1>
        <p>所有收款、退款均采用只增不改的不可变流水账本记录，支持单笔订单自动核算时薪与提成</p>
      </div>
      <el-button @click="load">刷新账本</el-button>
    </div>

    <div class="surface-card">
      <el-tabs v-model="tab">
        <el-tab-pane label="收款与退款流水（不可变账本）" name="payments">
          <el-table :data="payments" stripe>
            <el-table-column prop="id" label="流水#" width="85" />
            <el-table-column prop="bizType" label="业务类型" width="140" />
            <el-table-column prop="bizId" label="关联单据ID" width="110" />
            <el-table-column label="类型" width="100">
              <template #default="{ row }">
                <el-tag :type="row.recordType === 'PAYMENT' ? 'success' : 'danger'">{{ row.recordType }}</el-tag>
              </template>
            </el-table-column>
            <el-table-column label="金额" width="120">
              <template #default="{ row }">
                <strong :style="{ color: Number(row.amount) >= 0 ? '#0f766e' : '#dc2626' }">¥{{ row.amount }}</strong>
              </template>
            </el-table-column>
            <el-table-column prop="paymentMethod" label="方式" width="140" />
            <el-table-column prop="referenceNo" label="交易参考号" width="180" />
            <el-table-column prop="remark" label="备注" min-width="180" />
            <el-table-column prop="createdAt" label="记账时间" width="170" />
          </el-table>
        </el-tab-pane>

        <el-tab-pane label="员工工资与提成结算单" name="salaries">
          <el-table :data="salaries" stripe>
            <el-table-column prop="id" label="结算#" width="85" />
            <el-table-column prop="employeeId" label="员工ID" width="90" />
            <el-table-column prop="bizType" label="业务来源" width="140" />
            <el-table-column prop="workHours" label="计薪工时(h)" width="110" />
            <el-table-column label="基础工资" width="110"><template #default="{ row }">¥{{ row.baseWage }}</template></el-table-column>
            <el-table-column label="计件提成" width="110"><template #default="{ row }">¥{{ row.commissionAmount }}</template></el-table-column>
            <el-table-column label="实发合计" width="120"><template #default="{ row }"><strong>¥{{ row.totalAmount }}</strong></template></el-table-column>
            <el-table-column prop="remark" label="说明" min-width="220" />
          </el-table>
        </el-tab-pane>
      </el-tabs>
    </div>
  </div>
</template>

<script setup lang="ts">
import { onMounted, ref } from 'vue'
import http from '@/api/http'

const tab = ref('payments')
const payments = ref<any[]>([])
const salaries = ref<any[]>([])

async function load() {
  const [p, s]: any = await Promise.all([
    http.get('/api/v1/tenant/finance/payments'),
    http.get('/api/v1/tenant/finance/salaries')
  ])
  payments.value = p
  salaries.value = s
}

onMounted(load)
</script>
