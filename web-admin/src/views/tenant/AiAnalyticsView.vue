<template>
  <div>
    <div class="page-header">
      <div>
        <h1>AI 经营分析中心</h1>
        <p>融合家庭保洁、商业项目、考勤工时、投诉与库存数据的智能经营诊断、营收预测与自然语言问答</p>
      </div>
      <div style="display: flex; gap: 10px">
        <el-button type="success" :loading="generating" @click="generateReport">生成并归档本期诊断报告</el-button>
        <el-button type="primary" @click="load">刷新实时数据</el-button>
      </div>
    </div>

    <!-- 顶部健康指数与四维评分 -->
    <div class="surface-card health-banner" style="margin-bottom: 18px">
      <div class="health-left">
        <el-progress
          type="dashboard"
          :percentage="data.healthScore || 0"
          :width="112"
          :stroke-width="10"
          :color="scoreColor(data.healthScore || 0)"
        >
          <template #default="{ percentage }">
            <div style="font-size: 24px; font-weight: 800; color: #0f172a">{{ percentage }}</div>
            <div style="font-size: 11px; color: #64748b">经营健康分</div>
          </template>
        </el-progress>
        <div>
          <div style="display: flex; align-items: center; gap: 8px; margin-bottom: 6px">
            <h3 style="margin: 0; font-size: 16px">企业经营态势评估</h3>
            <el-tag size="small" type="primary" effect="plain">{{ data.aiEngineMode || 'CITYCLEAN_DOMAIN_AI' }}</el-tag>
          </div>
          <div style="font-size: 13px; color: #475569; line-height: 1.6">
            累计实收 <strong>¥{{ Number(data.kpiSummary?.totalCollectedRevenue || 0).toLocaleString() }}</strong> ·
            商业 MRR <strong>¥{{ Number(data.kpiSummary?.commercialMrr || 0).toLocaleString() }}</strong> ·
            平均毛利率 <strong>{{ data.kpiSummary?.avgGrossMarginPct ?? 0 }}%</strong> ·
            未来 30 天基准预测 <strong style="color: #0f766e">¥{{ Number(data.revenueForecast?.next30dBaseline || 0).toLocaleString() }}</strong>
          </div>
        </div>
      </div>

      <div class="health-dims">
        <div class="dim-item">
          <div class="dim-head"><span>营收与回款</span><strong>{{ data.healthDimensions?.revenueHealth || 0 }}</strong></div>
          <el-progress :percentage="data.healthDimensions?.revenueHealth || 0" :stroke-width="7" :show-text="false" color="#0f766e" />
        </div>
        <div class="dim-item">
          <div class="dim-head"><span>项目毛利</span><strong>{{ data.healthDimensions?.marginHealth || 0 }}</strong></div>
          <el-progress :percentage="data.healthDimensions?.marginHealth || 0" :stroke-width="7" :show-text="false" color="#0284c7" />
        </div>
        <div class="dim-item">
          <div class="dim-head"><span>履约与人效</span><strong>{{ data.healthDimensions?.efficiencyHealth || 0 }}</strong></div>
          <el-progress :percentage="data.healthDimensions?.efficiencyHealth || 0" :stroke-width="7" :show-text="false" color="#7c3aed" />
        </div>
        <div class="dim-item">
          <div class="dim-head"><span>质量与留存</span><strong>{{ data.healthDimensions?.qualityHealth || 0 }}</strong></div>
          <el-progress :percentage="data.healthDimensions?.qualityHealth || 0" :stroke-width="7" :show-text="false" color="#d97706" />
        </div>
      </div>
    </div>

    <!-- AI 经营助手自然语言问答 -->
    <div class="surface-card" style="margin-bottom: 18px">
      <div style="display: flex; justify-content: space-between; align-items: center; margin-bottom: 10px">
        <h3 style="margin: 0; font-size: 15px">AI 经营决策助手（基于本租户实时数据问答）</h3>
        <span style="font-size: 12px; color: #64748b">支持毛利诊断、流失预警、员工人效、营收预测查询</span>
      </div>
      <div style="display: flex; flex-wrap: wrap; gap: 8px; margin-bottom: 10px">
        <el-tag
          v-for="q in presetQuestions"
          :key="q"
          size="small"
          effect="plain"
          style="cursor: pointer"
          @click="askPreset(q)"
        >
          {{ q }}
        </el-tag>
      </div>
      <div style="display: flex; gap: 10px">
        <el-input
          v-model="question"
          placeholder="例如：本月哪个商业项目毛利率偏低？有哪些客户流失风险？"
          clearable
          @keyup.enter="askAi"
        />
        <el-button type="primary" :loading="asking" @click="askAi">向 AI 提问</el-button>
      </div>
      <div v-if="qaResult" class="qa-box">
        <div style="display: flex; justify-content: space-between; align-items: center; margin-bottom: 8px">
          <div style="display: flex; gap: 6px; flex-wrap: wrap">
            <el-tag v-for="h in qaResult.highlights || []" :key="h" size="small" type="success" effect="light">{{ h }}</el-tag>
          </div>
          <span style="font-size: 11px; color: #64748b">引擎：{{ qaResult.engine }}</span>
        </div>
        <pre class="qa-answer">{{ qaResult.answer }}</pre>
      </div>
    </div>

    <!-- 深度分析多页签 -->
    <div class="surface-card">
      <el-tabs v-model="activeTab">
        <el-tab-pane label="AI 诊断与营收预测" name="insights">
          <div style="display: grid; grid-template-columns: 1.35fr 1fr; gap: 18px">
            <div>
              <h4 style="margin: 0 0 12px; font-size: 14px">优先行动建议（AI 自动识别）</h4>
              <div v-for="(ins, idx) in data.aiInsights || []" :key="idx" class="insight-card">
                <div style="display: flex; align-items: center; gap: 8px; margin-bottom: 6px">
                  <el-tag size="small" :type="ins.level === 'CRITICAL' ? 'danger' : ins.level === 'WARNING' ? 'warning' : 'success'">
                    {{ ins.level === 'CRITICAL' ? '高危' : ins.level === 'WARNING' ? '预警' : '增长机会' }}
                  </el-tag>
                  <el-tag size="small" effect="plain">{{ ins.category }}</el-tag>
                  <strong style="font-size: 13px; color: #0f172a">{{ ins.title }}</strong>
                </div>
                <div style="font-size: 12px; color: #64748b; margin-bottom: 4px">数据依据：{{ ins.metricEvidence }}</div>
                <div style="font-size: 12px; color: #1e293b; margin-bottom: 4px">建议动作：{{ ins.recommendation }}</div>
                <div style="font-size: 12px; color: #0f766e">预期收益：{{ ins.expectedImpact }}</div>
              </div>
            </div>

            <div>
              <h4 style="margin: 0 0 12px; font-size: 14px">未来 30 天营收预测区间（置信度 {{ data.revenueForecast?.confidencePct || 80 }}%）</h4>
              <div class="forecast-box">
                <div v-for="s in data.revenueForecast?.series || []" :key="s.label" class="bar-row">
                  <div style="display: flex; justify-content: space-between; font-size: 12px; margin-bottom: 4px">
                    <span>{{ s.label }}</span>
                    <strong>¥{{ Number(s.amount || 0).toLocaleString() }}</strong>
                  </div>
                  <div class="bar-track">
                    <div
                      class="bar-fill"
                      :class="s.type.toLowerCase()"
                      :style="{ width: barWidth(Number(s.amount || 0)) }"
                    ></div>
                  </div>
                </div>
                <div style="margin-top: 14px; padding-top: 10px; border-top: 1px dashed #cbd5e1; font-size: 12px; color: #475569; line-height: 1.7">
                  <div>保守区间：<strong>¥{{ Number(data.revenueForecast?.next30dConservative || 0).toLocaleString() }}</strong></div>
                  <div>基准预测：<strong style="color: #0f766e">¥{{ Number(data.revenueForecast?.next30dBaseline || 0).toLocaleString() }}</strong>（预计环比 +{{ data.revenueForecast?.projectedGrowthPct || 0 }}%）</div>
                  <div>乐观区间：<strong style="color: #0284c7">¥{{ Number(data.revenueForecast?.next30dOptimistic || 0).toLocaleString() }}</strong></div>
                </div>
              </div>
            </div>
          </div>
        </el-tab-pane>

        <el-tab-pane label="项目毛利诊断" name="projects">
          <el-table :data="data.projectProfitability || []" stripe size="small" empty-text="暂无商业保洁项目数据">
            <el-table-column prop="projectName" label="商业项目" min-width="165" show-overflow-tooltip />
            <el-table-column label="月收入" width="95">
              <template #default="{ row }">¥{{ Number(row.monthlyRevenue).toLocaleString() }}</template>
            </el-table-column>
            <el-table-column label="人工 / 耗材" width="130">
              <template #default="{ row }">¥{{ Number(row.laborCost).toLocaleString() }} / ¥{{ Number(row.materialCost).toLocaleString() }}</template>
            </el-table-column>
            <el-table-column label="毛利率" width="120">
              <template #default="{ row }">
                <div style="font-size: 12px; font-weight: 600">{{ row.grossMarginPct }}%</div>
                <el-progress
                  :percentage="Math.max(0, Math.min(100, row.grossMarginPct))"
                  :stroke-width="6"
                  :show-text="false"
                  :status="row.grossMarginPct < 20 ? 'exception' : row.grossMarginPct < 32 ? 'warning' : 'success'"
                />
              </template>
            </el-table-column>
            <el-table-column label="巡检 / 风险" width="105">
              <template #default="{ row }">
                <span>{{ row.avgQualityScore }}分 </span>
                <el-tag size="small" :type="row.riskLevel === 'RISK' ? 'danger' : row.riskLevel === 'WATCH' ? 'warning' : 'success'">
                  {{ row.riskLevel === 'RISK' ? '风险' : row.riskLevel === 'WATCH' ? '关注' : '健康' }}
                </el-tag>
              </template>
            </el-table-column>
            <el-table-column prop="aiAdvice" label="AI 优化建议" min-width="210" show-overflow-tooltip />
          </el-table>
        </el-tab-pane>

        <el-tab-pane label="员工人效与口碑榜" name="employees">
          <el-table :data="data.employeeEfficiency || []" stripe size="small">
            <el-table-column label="员工" width="130">
              <template #default="{ row }">
                <div style="font-weight: 600">{{ row.fullName }}</div>
                <div style="font-size: 11px; color: #64748b">{{ row.jobTitle }}</div>
              </template>
            </el-table-column>
            <el-table-column prop="skillsCsv" label="技能标签" min-width="150" show-overflow-tooltip />
            <el-table-column label="完成 / 总任务" width="110">
              <template #default="{ row }">{{ row.completedTasks }} / {{ row.totalAssignedTasks }} ({{ row.completionRate }}%)</template>
            </el-table-column>
            <el-table-column label="考勤工时" width="85">
              <template #default="{ row }">{{ row.workHours }} h</template>
            </el-table-column>
            <el-table-column prop="complaintCount" label="责任投诉" width="80" />
            <el-table-column label="人效评分" width="110">
              <template #default="{ row }">
                <el-progress
                  :percentage="row.efficiencyScore"
                  :stroke-width="7"
                  :status="row.efficiencyScore >= 85 ? 'success' : row.efficiencyScore < 60 ? 'exception' : ''"
                />
              </template>
            </el-table-column>
            <el-table-column label="AI 标签" width="95">
              <template #default="{ row }">
                <el-tag size="small" :type="row.aiTag === '金牌标杆' ? 'success' : row.aiTag === '重点辅导' ? 'danger' : row.aiTag === '产能待激活' ? 'warning' : 'primary'">
                  {{ row.aiTag }}
                </el-tag>
              </template>
            </el-table-column>
          </el-table>
        </el-tab-pane>

        <el-tab-pane label="流失预警与报告归档" name="risks">
          <h4 style="margin: 0 0 10px; font-size: 14px">客户与合同流失预警雷达</h4>
          <el-table :data="data.churnRisks || []" stripe size="small" style="margin-bottom: 20px" empty-text="当前无高风险客户或临期合同预警">
            <el-table-column label="风险级别" width="90">
              <template #default="{ row }">
                <el-tag size="small" :type="row.riskLevel === 'HIGH' ? 'danger' : 'warning'">{{ row.riskLevel }}</el-tag>
              </template>
            </el-table-column>
            <el-table-column prop="targetName" label="客户 / 合同对象" width="200" show-overflow-tooltip />
            <el-table-column prop="reason" label="风险原因" min-width="200" show-overflow-tooltip />
            <el-table-column prop="suggestedAction" label="AI 挽留建议" min-width="220" show-overflow-tooltip />
          </el-table>

          <h4 style="margin: 0 0 10px; font-size: 14px">历史 AI 经营诊断报告归档</h4>
          <el-table :data="reports" stripe size="small" empty-text="尚未归档报告，可点击右上角「生成并归档本期诊断报告」">
            <el-table-column prop="reportPeriod" label="报告周期" width="100" />
            <el-table-column label="健康分" width="85">
              <template #default="{ row }"><el-tag size="small" type="success">{{ row.healthScore }} 分</el-tag></template>
            </el-table-column>
            <el-table-column prop="summaryText" label="AI 诊断摘要" min-width="340" show-overflow-tooltip />
            <el-table-column prop="operatorName" label="生成人" width="95" />
            <el-table-column prop="createdAt" label="生成时间" width="160" />
          </el-table>
        </el-tab-pane>
      </el-tabs>
    </div>
  </div>
</template>

<script setup lang="ts">
import { computed, onMounted, ref } from 'vue'
import { ElMessage } from 'element-plus'
import http from '@/api/http'

const activeTab = ref('insights')
const data = ref<any>({})
const reports = ref<any[]>([])
const question = ref('')
const asking = ref(false)
const generating = ref(false)
const qaResult = ref<any>(null)

const presetQuestions = [
  '商业项目毛利率情况及优化建议？',
  '哪些客户存在流失或续约风险？',
  '员工人效排行与智能排班建议？',
  '未来30天营收预测怎么样？',
  '当前投诉与库存有哪些紧急告警？'
]

const maxSeriesAmount = computed(() => {
  const arr = (data.value.revenueForecast?.series || []).map((s: any) => Number(s.amount || 0))
  return Math.max(1, ...arr)
})

function barWidth(val: number) {
  return Math.max(8, Math.round((val / maxSeriesAmount.value) * 100)) + '%'
}

function scoreColor(score: number) {
  if (score >= 85) return '#16a34a'
  if (score >= 70) return '#0284c7'
  return '#dc2626'
}

async function load() {
  const [ov, reps]: any = await Promise.all([
    http.get('/api/v1/tenant/ai/analytics/overview'),
    http.get('/api/v1/tenant/ai/analytics/reports')
  ])
  data.value = ov
  reports.value = reps
}

async function askPreset(q: string) {
  question.value = q
  await askAi()
}

async function askAi() {
  asking.value = true
  try {
    qaResult.value = await http.post('/api/v1/tenant/ai/analytics/ask', { question: question.value })
  } finally {
    asking.value = false
  }
}

async function generateReport() {
  generating.value = true
  try {
    await http.post('/api/v1/tenant/ai/analytics/reports/generate')
    ElMessage.success('AI 经营诊断报告已归档保存')
    reports.value = await http.get('/api/v1/tenant/ai/analytics/reports')
    activeTab.value = 'risks'
  } finally {
    generating.value = false
  }
}

onMounted(load)
</script>

<style scoped>
.health-banner {
  display: grid;
  grid-template-columns: 1.35fr 1fr;
  gap: 20px;
  align-items: center;
}
.health-left {
  display: flex;
  align-items: center;
  gap: 18px;
}
.health-dims {
  display: grid;
  grid-template-columns: 1fr 1fr;
  gap: 12px 18px;
}
.dim-head {
  display: flex;
  justify-content: space-between;
  font-size: 12px;
  color: #475569;
  margin-bottom: 4px;
}
.qa-box {
  margin-top: 12px;
  background: #f8fafc;
  border: 1px solid #cbd5e1;
  border-radius: 10px;
  padding: 12px 14px;
}
.qa-answer {
  margin: 0;
  white-space: pre-wrap;
  font-family: inherit;
  font-size: 13px;
  line-height: 1.65;
  color: #0f172a;
}
.insight-card {
  border: 1px solid #e2e8f0;
  border-radius: 10px;
  padding: 12px 14px;
  margin-bottom: 10px;
  background: #fff;
}
.forecast-box {
  border: 1px solid #e2e8f0;
  border-radius: 10px;
  padding: 14px;
  background: #f8fafc;
}
.bar-row {
  margin-bottom: 12px;
}
.bar-track {
  height: 10px;
  background: #e2e8f0;
  border-radius: 999px;
  overflow: hidden;
}
.bar-fill {
  height: 100%;
  border-radius: 999px;
  background: #64748b;
}
.bar-fill.actual {
  background: #0f766e;
}
.bar-fill.forecast {
  background: #0284c7;
}
.bar-fill.optimistic {
  background: #7c3aed;
}
</style>
