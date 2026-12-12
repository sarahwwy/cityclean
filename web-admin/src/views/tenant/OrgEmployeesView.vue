<template>
  <div>
    <div class="page-header">
      <div>
        <h1>组织架构与员工管理</h1>
        <p>员工档案与系统账号严格解耦：可先建档案参与排班，再按需一键开通登录账号并分配角色</p>
      </div>
    </div>

    <div class="surface-card">
      <el-tabs v-model="tab">
        <el-tab-pane label="员工档案" name="employees">
          <div class="toolbar-row">
            <div class="toolbar-left">
              <el-input v-model="keyword" placeholder="搜索姓名/手机号/工号" clearable style="width: 240px" @change="load" />
              <el-button @click="load">查询</el-button>
            </div>
            <el-button type="primary" @click="empDialog = true">新增员工档案</el-button>
          </div>
          <el-table :data="employees" stripe>
            <el-table-column prop="empNo" label="工号" width="100" />
            <el-table-column prop="fullName" label="姓名" width="130" />
            <el-table-column prop="phone" label="手机号" width="130" />
            <el-table-column prop="jobTitle" label="岗位" width="110" />
            <el-table-column prop="skillsCsv" label="技能标签" min-width="180" />
            <el-table-column label="时薪 / 提成" width="130">
              <template #default="{ row }">¥{{ row.hourlyRate }}/h · {{ row.pieceCommissionRate }}%</template>
            </el-table-column>
            <el-table-column label="系统登录账号" width="130">
              <template #default="{ row }">
                <el-tag v-if="row.userId" type="success">已开通 (#{{ row.userId }})</el-tag>
                <el-tag v-else type="info">未开通</el-tag>
              </template>
            </el-table-column>
            <el-table-column label="操作" width="150" fixed="right">
              <template #default="{ row }">
                <el-button v-if="!row.userId" size="small" type="primary" plain @click="openAccountDialog(row)">
                  开通登录账号
                </el-button>
                <span v-else style="font-size: 12px; color: #64748b">可登录小程序/后台</span>
              </template>
            </el-table-column>
          </el-table>
        </el-tab-pane>

        <el-tab-pane label="部门管理" name="departments">
          <div class="toolbar-row">
            <div />
            <el-button type="primary" @click="deptDialog = true">新建部门</el-button>
          </div>
          <el-table :data="departments" stripe>
            <el-table-column prop="deptCode" label="部门编码" width="150" />
            <el-table-column prop="deptName" label="部门名称" />
            <el-table-column prop="status" label="状态" width="100" />
          </el-table>
        </el-tab-pane>

        <el-tab-pane label="班组管理" name="teams">
          <div class="toolbar-row">
            <div />
            <el-button type="primary" @click="teamDialog = true">新建班组</el-button>
          </div>
          <el-table :data="teams" stripe>
            <el-table-column prop="teamCode" label="班组编码" width="140" />
            <el-table-column prop="teamName" label="班组名称" width="180" />
            <el-table-column prop="serviceArea" label="负责服务区域" />
            <el-table-column prop="status" label="状态" width="100" />
          </el-table>
        </el-tab-pane>
      </el-tabs>
    </div>

    <!-- 新增员工 -->
    <el-dialog v-model="empDialog" title="新增员工档案" width="520px">
      <el-form :model="empForm" label-width="96px">
        <el-form-item label="姓名"><el-input v-model="empForm.fullName" /></el-form-item>
        <el-form-item label="手机号"><el-input v-model="empForm.phone" /></el-form-item>
        <el-form-item label="岗位"><el-input v-model="empForm.jobTitle" placeholder="如 高级保洁员" /></el-form-item>
        <el-form-item label="所属部门">
          <el-select v-model="empForm.deptId" style="width: 100%">
            <el-option v-for="d in departments" :key="d.id" :label="d.deptName" :value="d.id" />
          </el-select>
        </el-form-item>
        <el-form-item label="所属班组">
          <el-select v-model="empForm.teamId" style="width: 100%">
            <el-option v-for="t in teams" :key="t.id" :label="t.teamName" :value="t.id" />
          </el-select>
        </el-form-item>
        <el-form-item label="技能标签"><el-input v-model="empForm.skillsCsv" placeholder="逗号分隔，如 深度保洁,玻璃清洗" /></el-form-item>
        <el-form-item label="时薪(元)"><el-input-number v-model="empForm.hourlyRate" :min="10" /></el-form-item>
        <el-form-item label="提成(%)"><el-input-number v-model="empForm.pieceCommissionRate" :min="0" :max="100" /></el-form-item>
      </el-form>
      <template #footer>
        <el-button @click="empDialog = false">取消</el-button>
        <el-button type="primary" @click="saveEmployee">保存</el-button>
      </template>
    </el-dialog>

    <!-- 一键开通登录账号 -->
    <el-dialog v-model="acctDialog.visible" title="为员工开通系统登录账号" width="440px">
      <el-form label-position="top">
        <el-form-item label="员工"><el-input :model-value="acctDialog.fullName" disabled /></el-form-item>
        <el-form-item label="登录账号（默认手机号）"><el-input v-model="acctDialog.username" /></el-form-item>
        <el-form-item label="初始密码"><el-input v-model="acctDialog.password" type="password" show-password /></el-form-item>
        <el-form-item label="分配角色">
          <el-select v-model="acctDialog.roleIds" multiple style="width: 100%">
            <el-option v-for="r in roles" :key="r.id" :label="`${r.roleName} (${r.dataScope})`" :value="r.id" />
          </el-select>
        </el-form-item>
      </el-form>
      <template #footer>
        <el-button @click="acctDialog.visible = false">取消</el-button>
        <el-button type="primary" @click="confirmProvisionAccount">确认开通</el-button>
      </template>
    </el-dialog>

    <!-- 新建部门 -->
    <el-dialog v-model="deptDialog" title="新建部门" width="400px">
      <el-form :model="deptForm" label-width="80px">
        <el-form-item label="部门名称"><el-input v-model="deptForm.deptName" /></el-form-item>
        <el-form-item label="部门编码"><el-input v-model="deptForm.deptCode" placeholder="选填" /></el-form-item>
      </el-form>
      <template #footer>
        <el-button @click="deptDialog = false">取消</el-button>
        <el-button type="primary" @click="saveDept">保存</el-button>
      </template>
    </el-dialog>

    <!-- 新建班组 -->
    <el-dialog v-model="teamDialog" title="新建班组" width="420px">
      <el-form :model="teamForm" label-width="84px">
        <el-form-item label="班组名称"><el-input v-model="teamForm.teamName" /></el-form-item>
        <el-form-item label="所属部门">
          <el-select v-model="teamForm.deptId" style="width: 100%">
            <el-option v-for="d in departments" :key="d.id" :label="d.deptName" :value="d.id" />
          </el-select>
        </el-form-item>
        <el-form-item label="服务区域"><el-input v-model="teamForm.serviceArea" placeholder="如 浦东新区" /></el-form-item>
      </el-form>
      <template #footer>
        <el-button @click="teamDialog = false">取消</el-button>
        <el-button type="primary" @click="saveTeam">保存</el-button>
      </template>
    </el-dialog>
  </div>
</template>

<script setup lang="ts">
import { onMounted, reactive, ref } from 'vue'
import { ElMessage } from 'element-plus'
import http from '@/api/http'

const tab = ref('employees')
const keyword = ref('')
const employees = ref<any[]>([])
const departments = ref<any[]>([])
const teams = ref<any[]>([])
const roles = ref<any[]>([])

const empDialog = ref(false)
const deptDialog = ref(false)
const teamDialog = ref(false)

const empForm = reactive<any>({ fullName: '', phone: '', jobTitle: '保洁员', deptId: null, teamId: null, skillsCsv: '日常保洁', hourlyRate: 48, pieceCommissionRate: 30 })
const deptForm = reactive({ deptName: '', deptCode: '' })
const teamForm = reactive<any>({ teamName: '', deptId: null, serviceArea: '' })
const acctDialog = reactive<any>({ visible: false, employeeId: 0, fullName: '', username: '', password: 'Admin@123', roleIds: [] })

async function load() {
  const [emps, depts, tms]: any = await Promise.all([
    http.get('/api/v1/tenant/org/employees', { params: { keyword: keyword.value || undefined } }),
    http.get('/api/v1/tenant/org/departments'),
    http.get('/api/v1/tenant/org/teams')
  ])
  employees.value = emps
  departments.value = depts
  teams.value = tms
  try {
    roles.value = await http.get('/api/v1/tenant/system/roles')
  } catch {}
}

async function saveEmployee() {
  await http.post('/api/v1/tenant/org/employees', empForm)
  ElMessage.success('员工档案已创建')
  empDialog.value = false
  load()
}

async function saveDept() {
  await http.post('/api/v1/tenant/org/departments', deptForm)
  ElMessage.success('部门创建成功')
  deptDialog.value = false
  load()
}

async function saveTeam() {
  await http.post('/api/v1/tenant/org/teams', teamForm)
  ElMessage.success('班组创建成功')
  teamDialog.value = false
  load()
}

function openAccountDialog(row: any) {
  acctDialog.employeeId = row.id
  acctDialog.fullName = row.fullName
  acctDialog.username = row.phone
  acctDialog.password = 'Admin@123'
  const cleaner = roles.value.find((r) => r.roleCode === 'CLEANER')
  acctDialog.roleIds = cleaner ? [cleaner.id] : []
  acctDialog.visible = true
}

async function confirmProvisionAccount() {
  await http.post(`/api/v1/tenant/system/employees/${acctDialog.employeeId}/account`, {
    username: acctDialog.username,
    password: acctDialog.password,
    roleIds: acctDialog.roleIds
  })
  ElMessage.success('已成功为员工开通登录账号')
  acctDialog.visible = false
  load()
}

onMounted(load)
</script>
