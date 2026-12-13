<template>
  <div>
    <div class="page-header">
      <div>
        <h1>统一任务与调度中心</h1>
        <p>统一承接家庭保洁、商业周期保洁与质量整改任务，支持多人分工调度、进度追踪、照片留痕与主管验收</p>
      </div>
      <el-button @click="load">刷新任务池</el-button>
    </div>

    <div class="surface-card">
      <div class="toolbar-row">
        <div class="toolbar-left">
          <el-select v-model="sourceFilter" clearable placeholder="按任务来源筛选" style="width: 170px" @change="load">
            <el-option label="家庭保洁订单" value="HOME_ORDER" />
            <el-option label="商业周期计划" value="COMMERCIAL_PLAN" />
            <el-option label="质量整改任务" value="QUALITY_RECTIFICATION" />
          </el-select>
          <el-select v-model="statusFilter" clearable placeholder="按状态筛选" style="width: 150px" @change="load">
            <el-option label="待派单" value="PENDING_ASSIGN" />
            <el-option label="已派单" value="ASSIGNED" />
            <el-option label="进行中" value="IN_PROGRESS" />
            <el-option label="待验收" value="SUBMITTED" />
            <el-option label="已完成" value="COMPLETED" />
          </el-select>
        </div>
      </div>

      <el-table :data="tasks" stripe size="small">
        <el-table-column prop="taskNo" label="任务编号" width="142" />
        <el-table-column label="来源" width="88">
          <template #default="{ row }">
            <el-tag size="small" :type="row.sourceType === 'HOME_ORDER' ? 'success' : row.sourceType === 'COMMERCIAL_PLAN' ? 'primary' : 'danger'">
              {{ sourceLabel(row.sourceType) }}
            </el-tag>
          </template>
        </el-table-column>
        <el-table-column label="任务标题与地址" min-width="175" show-overflow-tooltip>
          <template #default="{ row }">
            <div style="font-weight: 600">{{ row.title }}</div>
            <div style="font-size: 12px; color: #64748b">{{ row.address }}</div>
          </template>
        </el-table-column>
        <el-table-column label="时段" width="112">
          <template #default="{ row }">
            <div>{{ row.scheduledDate }}</div>
            <div style="font-size: 12px; color: #64748b">{{ String(row.startTime).slice(0, 5) }}-{{ String(row.endTime).slice(0, 5) }}</div>
          </template>
        </el-table-column>
        <el-table-column label="协作分工" min-width="145">
          <template #default="{ row }">
            <div v-for="a in row.assignments" :key="a.id" style="font-size: 12px; margin-bottom: 2px">
              <strong>{{ a.employeeName }}</strong>
              <span v-if="a.isLeader" style="color: #0f766e"> [组长]</span>
              · {{ a.assignedArea }}
            </div>
            <span v-if="!row.assignments?.length" style="color: #f59e0b; font-size: 12px">未指派</span>
          </template>
        </el-table-column>
        <el-table-column label="清单" width="95">
          <template #default="{ row }">
            <el-progress :percentage="row.progressPercent || 0" :stroke-width="7" />
          </template>
        </el-table-column>
        <el-table-column label="状态" width="82">
          <template #default="{ row }">
            <el-tag size="small" :type="row.taskStatus === 'COMPLETED' ? 'success' : row.taskStatus === 'SUBMITTED' ? 'warning' : 'primary'">
              {{ statusLabel(row.taskStatus) }}
            </el-tag>
          </template>
        </el-table-column>
        <el-table-column label="操作" width="160">
          <template #default="{ row }">
            <el-button size="small" plain @click="openAssign(row)">派单</el-button>
            <el-button v-if="row.taskStatus === 'SUBMITTED'" size="small" type="success" @click="reviewTask(row.id, true)">验收</el-button>
            <el-button size="small" link type="primary" @click="openDetail(row.id)">详情</el-button>
          </template>
        </el-table-column>
      </el-table>
    </div>

    <!-- 派单弹窗（含智能派单推荐） -->
    <el-dialog v-model="assignDialog.visible" title="智能调度派单（五维推荐 + 冲突硬检测）" width="680px">
      <div style="background: #f0fdf4; border: 1px solid #bbf7d0; border-radius: 8px; padding: 10px 12px; margin-bottom: 14px">
        <div style="display: flex; justify-content: space-between; align-items: center; margin-bottom: 8px">
          <div style="font-size: 13px; font-weight: 600; color: #166534">
            智能调度推荐（技能 30% · GPS距离 25% · 负载均衡 20% · 口碑熟客 25%）
          </div>
          <el-button size="small" type="success" :disabled="!assignDialog.rec?.recommendedTeam?.length" @click="applyTaskRecommendation">
            一键采纳推荐方案
          </el-button>
        </div>
        <div v-if="assignDialog.loadingRec" style="font-size: 12px; color: #64748b">正在评估排班冲突、距离与服务口碑...</div>
        <div v-else-if="assignDialog.rec?.candidates?.length" style="display: flex; flex-direction: column; gap: 6px; max-height: 185px; overflow-y: auto">
          <div
            v-for="c in assignDialog.rec.candidates.slice(0, 5)"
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

      <div v-for="(r, idx) in assignDialog.rows" :key="idx" style="display: grid; grid-template-columns: 1.2fr 1.2fr 70px 44px; gap: 8px; margin-bottom: 10px; align-items: center">
        <el-select v-model="r.employeeId" placeholder="选择员工">
          <el-option v-for="e in employees" :key="e.id" :label="`${e.fullName} (${e.jobTitle})`" :value="e.id" />
        </el-select>
        <el-input v-model="r.assignedArea" placeholder="负责区域" />
        <el-checkbox v-model="r.isLeader">组长</el-checkbox>
        <el-button link type="danger" @click="assignDialog.rows.splice(idx, 1)" :disabled="assignDialog.rows.length <= 1">删</el-button>
      </div>
      <el-button size="small" plain @click="assignDialog.rows.push({ employeeId: null, assignedArea: '通用区域', isLeader: false })">+ 添加协作人</el-button>
      <template #footer>
        <el-button @click="assignDialog.visible = false">取消</el-button>
        <el-button type="primary" @click="submitAssign">保存派单</el-button>
      </template>
    </el-dialog>

    <!-- 任务详情抽屉 -->
    <el-drawer v-model="detailDrawer.visible" :title="`任务详情 · ${detailDrawer.data?.taskNo || ''}`" size="580px">
      <div v-if="detailDrawer.data">
        <h4 style="margin-top: 0">清洁检查清单 ({{ detailDrawer.data.checklistCompleted }}/{{ detailDrawer.data.checklistTotal }})</h4>
        <div v-for="c in detailDrawer.data.checklists" :key="c.id" style="padding: 6px 0; border-bottom: 1px solid #f1f5f9; font-size: 13px">
          <el-tag size="small" :type="c.completed ? 'success' : 'info'" style="margin-right: 8px">{{ c.completed ? '已完成' : '待做' }}</el-tag>
          <strong>[{{ c.areaName }}]</strong> {{ c.itemTitle }}
        </div>

        <h4 style="margin-top: 18px">现场照片留痕 ({{ detailDrawer.data.media?.length || 0 }})</h4>
        <div style="display: flex; flex-wrap: wrap; gap: 10px">
          <div v-for="m in detailDrawer.data.media" :key="m.id" style="width: 140px; border: 1px solid #e2e8f0; border-radius: 8px; overflow: hidden">
            <img :src="m.fileUrl" style="width: 100%; height: 96px; object-fit: cover; display: block" />
            <div style="padding: 6px; font-size: 11px; color: #475569">{{ m.mediaStage }} · {{ m.caption }}</div>
          </div>
        </div>

        <h4 style="margin-top: 18px">执行日志</h4>
        <el-timeline>
          <el-timeline-item v-for="lg in detailDrawer.data.logs" :key="lg.id" :timestamp="lg.createdAt">
            <strong>{{ lg.eventType }}</strong> · {{ lg.detail }}（{{ lg.operatorName }}）
          </el-timeline-item>
        </el-timeline>
      </div>
    </el-drawer>
  </div>
</template>

<script setup lang="ts">
import { onMounted, reactive, ref } from 'vue'
import { ElMessage } from 'element-plus'
import http from '@/api/http'

const sourceFilter = ref('')
const statusFilter = ref('')
const tasks = ref<any[]>([])
const employees = ref<any[]>([])
const assignDialog = reactive<any>({ visible: false, taskId: 0, rows: [], rec: null, loadingRec: false })
const detailDrawer = reactive<any>({ visible: false, data: null })

function sourceLabel(s: string) {
  return ({ HOME_ORDER: '家庭订单', COMMERCIAL_PLAN: '商业计划', QUALITY_RECTIFICATION: '质量整改' } as any)[s] || s
}

function statusLabel(s: string) {
  return ({
    PENDING_ASSIGN: '待派单', ASSIGNED: '已派单', ACCEPTED: '已接单',
    IN_PROGRESS: '进行中', SUBMITTED: '待验收', COMPLETED: '已完成', REJECTED: '需返工'
  } as any)[s] || s
}

async function load() {
  const [ts, emps]: any = await Promise.all([
    http.get('/api/v1/tenant/tasks', { params: { sourceType: sourceFilter.value || undefined, status: statusFilter.value || undefined } }),
    http.get('/api/v1/tenant/org/employees')
  ])
  tasks.value = ts
  employees.value = emps
}

async function openAssign(row: any) {
  assignDialog.taskId = row.id
  assignDialog.rows = row.assignments?.length
    ? row.assignments.map((a: any) => ({ employeeId: a.employeeId, assignedArea: a.assignedArea, isLeader: Boolean(a.isLeader) }))
    : [{ employeeId: employees.value[0]?.id || null, assignedArea: '全区域', isLeader: true }]
  assignDialog.rec = null
  assignDialog.loadingRec = true
  assignDialog.visible = true
  try {
    assignDialog.rec = await http.get(`/api/v1/tenant/dispatch/recommend/task/${row.id}`)
  } finally {
    assignDialog.loadingRec = false
  }
}

function applyTaskRecommendation() {
  const team = assignDialog.rec?.recommendedTeam || []
  if (!team.length) return
  assignDialog.rows = team.map((m: any) => ({
    employeeId: m.employeeId,
    assignedArea: m.assignedArea || '全区域',
    isLeader: Boolean(m.isLeader)
  }))
  ElMessage.success(`已采纳智能调度推荐（${team.length} 人组合）`)
}

async function submitAssign() {
  await http.post(`/api/v1/tenant/tasks/${assignDialog.taskId}/assign`, assignDialog.rows)
  ElMessage.success('调度派单成功')
  assignDialog.visible = false
  load()
}

async function reviewTask(id: number, approved: boolean) {
  await http.post(`/api/v1/tenant/tasks/${id}/review`, { approved, comment: approved ? '主管现场验收合格' : '请返工' })
  ElMessage.success(approved ? '任务验收通过' : '已退回返工')
  load()
}

async function openDetail(id: number) {
  detailDrawer.data = await http.get(`/api/v1/tenant/tasks/${id}`)
  detailDrawer.visible = true
}

onMounted(load)
</script>
