<template>
  <div>
    <div class="page-header">
      <div>
        <h1>排班与 GPS 考勤管理</h1>
        <p>统一管理家庭单与商业班次排班表、GPS 200 米电子围栏打卡记录、异常打卡审批与请假冲突保护</p>
      </div>
      <el-button @click="load">刷新</el-button>
    </div>

    <div class="surface-card">
      <el-tabs v-model="tab">
        <el-tab-pane label="GPS 考勤记录" name="attendance">
          <el-table :data="attendance" stripe>
            <el-table-column prop="attendanceDate" label="日期" width="115" />
            <el-table-column prop="employeeId" label="员工ID" width="85" />
            <el-table-column prop="taskId" label="关联任务#" width="95" />
            <el-table-column prop="checkInTime" label="到岗签到时间" width="170" />
            <el-table-column label="围栏距离" width="105">
              <template #default="{ row }">{{ row.checkInDistanceM != null ? `${row.checkInDistanceM} m` : '-' }}</template>
            </el-table-column>
            <el-table-column prop="workMinutes" label="工时(分)" width="90" />
            <el-table-column label="考勤状态" width="125">
              <template #default="{ row }">
                <el-tag :type="row.status === 'NORMAL' || row.status === 'APPROVED' ? 'success' : row.status === 'ABNORMAL_PENDING' ? 'warning' : 'danger'">
                  {{ row.status }}
                </el-tag>
              </template>
            </el-table-column>
            <el-table-column prop="exceptionReason" label="异常说明" min-width="160" />
            <el-table-column label="主管审批" width="160" fixed="right">
              <template #default="{ row }">
                <el-button v-if="row.status === 'ABNORMAL_PENDING'" size="small" type="success" plain @click="approveAtt(row.id, true)">通过</el-button>
                <el-button v-if="row.status === 'ABNORMAL_PENDING'" size="small" type="danger" plain @click="approveAtt(row.id, false)">驳回</el-button>
              </template>
            </el-table-column>
          </el-table>
        </el-tab-pane>

        <el-tab-pane label="员工排班日历表" name="schedules">
          <el-table :data="schedules" stripe>
            <el-table-column prop="scheduleDate" label="日期" width="120" />
            <el-table-column prop="employeeId" label="员工ID" width="90" />
            <el-table-column label="时段" width="160">
              <template #default="{ row }">{{ row.startTime }} - {{ row.endTime }}</template>
            </el-table-column>
            <el-table-column prop="scheduleType" label="类型" width="140" />
            <el-table-column prop="title" label="任务/请假内容" min-width="220" />
          </el-table>
        </el-tab-pane>

        <el-tab-pane label="请假申请与审批" name="leaves">
          <div class="toolbar-row">
            <div />
            <el-button type="primary" size="small" @click="leaveDialog = true">登记请假</el-button>
          </div>
          <el-table :data="leaves" stripe>
            <el-table-column prop="employeeId" label="员工ID" width="90" />
            <el-table-column prop="leaveDate" label="请假日期" width="120" />
            <el-table-column label="时间段" width="160">
              <template #default="{ row }">{{ row.startTime }} - {{ row.endTime }}</template>
            </el-table-column>
            <el-table-column prop="reason" label="原因" min-width="180" />
            <el-table-column prop="approvalStatus" label="审批状态" width="110" />
            <el-table-column label="操作" width="160">
              <template #default="{ row }">
                <el-button v-if="row.approvalStatus === 'PENDING'" size="small" type="success" plain @click="approveLeave(row.id, true)">批准</el-button>
                <el-button v-if="row.approvalStatus === 'PENDING'" size="small" type="danger" plain @click="approveLeave(row.id, false)">拒绝</el-button>
              </template>
            </el-table-column>
          </el-table>
        </el-tab-pane>
      </el-tabs>
    </div>

    <el-dialog v-model="leaveDialog" title="新增员工请假" width="440px">
      <el-form :model="leaveForm" label-width="86px">
        <el-form-item label="员工">
          <el-select v-model="leaveForm.employeeId" style="width: 100%">
            <el-option v-for="e in employees" :key="e.id" :label="e.fullName" :value="e.id" />
          </el-select>
        </el-form-item>
        <el-form-item label="请假日期"><el-date-picker v-model="leaveForm.leaveDate" type="date" value-format="YYYY-MM-DD" style="width: 100%" /></el-form-item>
        <div style="display: grid; grid-template-columns: 1fr 1fr; gap: 10px">
          <el-form-item label="开始"><el-input v-model="leaveForm.startTime" /></el-form-item>
          <el-form-item label="结束"><el-input v-model="leaveForm.endTime" /></el-form-item>
        </div>
        <el-form-item label="请假原因"><el-input v-model="leaveForm.reason" /></el-form-item>
      </el-form>
      <template #footer>
        <el-button @click="leaveDialog = false">取消</el-button>
        <el-button type="primary" @click="saveLeave">提交请假</el-button>
      </template>
    </el-dialog>
  </div>
</template>

<script setup lang="ts">
import { onMounted, reactive, ref } from 'vue'
import { ElMessage } from 'element-plus'
import http from '@/api/http'

const tab = ref('attendance')
const attendance = ref<any[]>([])
const schedules = ref<any[]>([])
const leaves = ref<any[]>([])
const employees = ref<any[]>([])
const leaveDialog = ref(false)
const leaveForm = reactive<any>({ employeeId: null, leaveType: 'PERSONAL', leaveDate: new Date().toISOString().slice(0, 10), startTime: '09:00:00', endTime: '18:00:00', reason: '' })

async function load() {
  const [att, sch, lvs, emps]: any = await Promise.all([
    http.get('/api/v1/tenant/workforce/attendance'),
    http.get('/api/v1/tenant/workforce/schedules'),
    http.get('/api/v1/tenant/workforce/leaves'),
    http.get('/api/v1/tenant/org/employees')
  ])
  attendance.value = att
  schedules.value = sch
  leaves.value = lvs
  employees.value = emps
}

async function approveAtt(id: number, approved: boolean) {
  await http.post(`/api/v1/tenant/workforce/attendance/${id}/approve`, { approved, comment: approved ? '情况属实，同意打卡' : '位置偏差过大驳回' })
  ElMessage.success(approved ? '异常考勤已批准' : '已驳回')
  load()
}

async function saveLeave() {
  await http.post('/api/v1/tenant/workforce/leaves', leaveForm)
  ElMessage.success('请假已提交')
  leaveDialog.value = false
  load()
}

async function approveLeave(id: number, approved: boolean) {
  await http.post(`/api/v1/tenant/workforce/leaves/${id}/approve`, { approved })
  ElMessage.success(approved ? '请假已批准，已自动占用排班防冲突' : '请假已拒绝')
  load()
}

onMounted(load)
</script>
