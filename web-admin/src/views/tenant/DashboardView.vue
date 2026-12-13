<template>
  <div>
    <div class="page-header">
      <div>
        <h1>经营工作台</h1>
        <p>{{ auth.tenant?.companyName }} · 实时汇总家庭保洁、商业项目、任务履约与收款经营数据</p>
      </div>
      <div style="display: flex; gap: 10px">
        <el-button v-if="auth.hasFeature('ANALYTICS_ADVANCED')" type="success" @click="$router.push('/ai-analytics')">AI 经营分析</el-button>
        <el-button type="primary" @click="$router.push('/home-orders')">新建家庭预约单</el-button>
        <el-button v-if="auth.hasFeature('COMMERCIAL_CLEANING')" @click="$router.push('/commercial')">商业项目与巡检</el-button>
        <el-button @click="load">刷新</el-button>
      </div>
    </div>

    <div class="kpi-grid">
      <div class="kpi-card">
        <div class="kpi-label">家庭保洁总订单 / 今日</div>
        <div class="kpi-value">{{ stats.totalHomeOrders }} <span style="font-size: 15px; color: #0f766e">/ {{ stats.todayHomeOrders }}</span></div>
        <div class="kpi-sub">待派单：{{ stats.pendingDispatchOrders }} 单</div>
      </div>
      <div class="kpi-card" v-if="auth.hasFeature('COMMERCIAL_CLEANING')">
        <div class="kpi-label">在履约商业项目</div>
        <div class="kpi-value">{{ stats.activeCommercialProjects }}</div>
        <div class="kpi-sub">质量平均分：{{ stats.avgQualityScore }} 分 · 待整改 {{ stats.openRectifications }}</div>
      </div>
      <div class="kpi-card">
        <div class="kpi-label">统一任务中心（今日 / 总计）</div>
        <div class="kpi-value">{{ stats.todayTasks }} <span style="font-size: 15px; color: #64748b">/ {{ stats.totalTasks }}</span></div>
        <div class="kpi-sub">任务完成率：{{ stats.taskCompletionRate }}%</div>
      </div>
      <div class="kpi-card">
        <div class="kpi-label">累计实收款项</div>
        <div class="kpi-value">¥{{ Number(stats.totalCollectedRevenue || 0).toLocaleString() }}</div>
        <div class="kpi-sub">客户总数 {{ stats.totalCustomers }} · 员工 {{ stats.totalEmployees }} 人</div>
      </div>
      <div class="kpi-card">
        <div class="kpi-label">待审批打卡 / 投诉 / 低库存</div>
        <div class="kpi-value" :style="{ color: (stats.abnormalAttendanceCount + stats.openComplaints + stats.lowStockItems) > 0 ? '#dc2626' : '#0f766e' }">
          {{ stats.abnormalAttendanceCount }} / {{ stats.openComplaints || 0 }} / {{ stats.lowStockItems || 0 }}
        </div>
        <div class="kpi-sub">异常打卡 · 未闭环投诉 · 耗材预警</div>
      </div>
    </div>

    <div style="display: grid; grid-template-columns: 1fr 1fr; gap: 18px">
      <div class="surface-card">
        <h3 style="margin: 0 0 14px; font-size: 15px">家庭订单状态分布（10 态生命周期）</h3>
        <div v-if="Object.keys(stats.orderStatusDistribution || {}).length === 0" style="color: #94a3b8; font-size: 13px">暂无订单数据</div>
        <div v-for="(cnt, key) in stats.orderStatusDistribution" :key="key" class="dist-row">
          <span>{{ orderLabel(String(key)) }}</span>
          <div class="dist-bar-wrap">
            <div class="dist-bar" :style="{ width: Math.min(100, (Number(cnt) / Math.max(1, stats.totalHomeOrders)) * 100) + '%' }"></div>
          </div>
          <strong>{{ cnt }}</strong>
        </div>
      </div>

      <div class="surface-card">
        <h3 style="margin: 0 0 14px; font-size: 15px">统一任务来源构成</h3>
        <div v-if="Object.keys(stats.taskSourceDistribution || {}).length === 0" style="color: #94a3b8; font-size: 13px">暂无任务数据</div>
        <div v-for="(cnt, key) in stats.taskSourceDistribution" :key="key" class="dist-row">
          <span>{{ sourceLabel(String(key)) }}</span>
          <div class="dist-bar-wrap">
            <div class="dist-bar alt" :style="{ width: Math.min(100, (Number(cnt) / Math.max(1, stats.totalTasks)) * 100) + '%' }"></div>
          </div>
          <strong>{{ cnt }}</strong>
        </div>
      </div>
    </div>
  </div>
</template>

<script setup lang="ts">
import { onMounted, ref } from 'vue'
import http from '@/api/http'
import { useAuthStore } from '@/stores/auth'

const auth = useAuthStore()
const stats = ref<any>({
  totalCustomers: 0,
  totalEmployees: 0,
  totalHomeOrders: 0,
  todayHomeOrders: 0,
  pendingDispatchOrders: 0,
  activeCommercialProjects: 0,
  totalTasks: 0,
  todayTasks: 0,
  taskCompletionRate: 0,
  totalCollectedRevenue: 0,
  abnormalAttendanceCount: 0,
  openRectifications: 0,
  avgQualityScore: 100,
  orderStatusDistribution: {},
  taskSourceDistribution: {}
})

async function load() {
  stats.value = await http.get('/api/v1/tenant/dashboard/overview')
}

function orderLabel(k: string) {
  const map: Record<string, string> = {
    PENDING_CONFIRM: '待确认', PENDING_QUOTE: '待报价', PENDING_PAYMENT: '待付款',
    PENDING_DISPATCH: '待派单', DISPATCHED: '已派单', PENDING_SERVICE: '待服务',
    IN_SERVICE: '服务中', PENDING_ACCEPTANCE: '待验收', COMPLETED: '已完成',
    SETTLED: '已结算', CANCELLED: '已取消', REFUNDED: '已退款'
  }
  return map[k] || k
}

function sourceLabel(k: string) {
  const map: Record<string, string> = {
    HOME_ORDER: '家庭保洁订单',
    COMMERCIAL_PLAN: '商业周期计划',
    QUALITY_RECTIFICATION: '质量整改任务',
    EQUIPMENT_MAINTENANCE: '设备维护任务'
  }
  return map[k] || k
}

onMounted(load)
</script>

<style scoped>
.dist-row {
  display: grid;
  grid-template-columns: 120px 1fr 40px;
  align-items: center;
  gap: 12px;
  margin-bottom: 10px;
  font-size: 13px;
}

.dist-bar-wrap {
  height: 10px;
  background: #f1f5f9;
  border-radius: 999px;
  overflow: hidden;
}

.dist-bar {
  height: 100%;
  background: #0f766e;
  border-radius: 999px;
}

.dist-bar.alt {
  background: #0284c7;
}
</style>
