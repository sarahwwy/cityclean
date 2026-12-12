<template>
  <div>
    <div class="page-header">
      <div>
        <h1>角色权限与操作审计</h1>
        <p>细粒度 RBAC 菜单/按钮权限 + 数据范围隔离（全公司 / 本部门 / 本班组 / 仅本人）+ 关键操作留痕</p>
      </div>
      <el-button type="primary" @click="roleDialog = true">新建自定义角色</el-button>
    </div>

    <div class="surface-card">
      <el-tabs v-model="tab">
        <el-tab-pane label="角色与数据范围" name="roles">
          <el-table :data="roles" stripe>
            <el-table-column prop="roleCode" label="角色编码" width="160" />
            <el-table-column prop="roleName" label="角色名称" width="180" />
            <el-table-column label="数据权限范围" width="150">
              <template #default="{ row }">
                <el-tag :type="row.dataScope === 'ALL' ? 'success' : row.dataScope === 'SELF' ? 'info' : 'warning'">
                  {{ row.dataScope }}
                </el-tag>
              </template>
            </el-table-column>
            <el-table-column label="已授权限数" width="120">
              <template #default="{ row }">{{ row.permissionIds?.length || 0 }} 项</template>
            </el-table-column>
            <el-table-column label="类型" width="100">
              <template #default="{ row }">{{ row.isBuiltin ? '系统内置' : '自定义' }}</template>
            </el-table-column>
          </el-table>
        </el-tab-pane>

        <el-tab-pane label="系统登录账号" name="users">
          <el-table :data="users" stripe>
            <el-table-column prop="username" label="登录账号" width="150" />
            <el-table-column prop="realName" label="姓名" width="130" />
            <el-table-column prop="phone" label="手机号" width="140" />
            <el-table-column label="绑定员工档案" width="130">
              <template #default="{ row }">{{ row.employeeId ? `员工 #${row.employeeId}` : '独立管理账号' }}</template>
            </el-table-column>
            <el-table-column label="拥有角色" min-width="200">
              <template #default="{ row }">
                <el-tag v-for="r in row.roles" :key="r.id" size="small" style="margin-right: 6px">{{ r.roleName }}</el-tag>
              </template>
            </el-table-column>
            <el-table-column prop="status" label="状态" width="90" />
          </el-table>
        </el-tab-pane>

        <el-tab-pane label="操作审计日志" name="audit">
          <el-table :data="auditLogs" stripe size="small">
            <el-table-column prop="createdAt" label="时间" width="170" />
            <el-table-column prop="operatorName" label="操作人" width="110" />
            <el-table-column prop="module" label="模块" width="110" />
            <el-table-column prop="action" label="动作" width="160" />
            <el-table-column prop="detail" label="详情" min-width="260" />
          </el-table>
        </el-tab-pane>
      </el-tabs>
    </div>

    <el-dialog v-model="roleDialog" title="新建自定义角色" width="520px">
      <el-form :model="roleForm" label-width="96px">
        <el-form-item label="角色编码"><el-input v-model="roleForm.roleCode" placeholder="如 AREA_LEAD" /></el-form-item>
        <el-form-item label="角色名称"><el-input v-model="roleForm.roleName" placeholder="如 片区调度长" /></el-form-item>
        <el-form-item label="数据权限范围">
          <el-select v-model="roleForm.dataScope" style="width: 100%">
            <el-option label="全公司数据 (ALL)" value="ALL" />
            <el-option label="本部门数据 (DEPT)" value="DEPT" />
            <el-option label="本班组数据 (TEAM)" value="TEAM" />
            <el-option label="仅本人数据 (SELF)" value="SELF" />
          </el-select>
        </el-form-item>
        <el-form-item label="授权权限">
          <el-checkbox-group v-model="roleForm.permissionIds" style="display: grid; grid-template-columns: 1fr 1fr; gap: 6px">
            <el-checkbox v-for="p in permissions" :key="p.id" :label="p.id">{{ p.permName }}</el-checkbox>
          </el-checkbox-group>
        </el-form-item>
      </el-form>
      <template #footer>
        <el-button @click="roleDialog = false">取消</el-button>
        <el-button type="primary" @click="saveRole">保存角色</el-button>
      </template>
    </el-dialog>
  </div>
</template>

<script setup lang="ts">
import { onMounted, reactive, ref } from 'vue'
import { ElMessage } from 'element-plus'
import http from '@/api/http'

const tab = ref('roles')
const roles = ref<any[]>([])
const users = ref<any[]>([])
const permissions = ref<any[]>([])
const auditLogs = ref<any[]>([])
const roleDialog = ref(false)
const roleForm = reactive<any>({ roleCode: '', roleName: '', dataScope: 'TEAM', permissionIds: [] })

async function load() {
  const [rs, us, ps, logs]: any = await Promise.all([
    http.get('/api/v1/tenant/system/roles'),
    http.get('/api/v1/tenant/system/users'),
    http.get('/api/v1/tenant/system/permissions'),
    http.get('/api/v1/tenant/system/audit-logs')
  ])
  roles.value = rs
  users.value = us
  permissions.value = ps
  auditLogs.value = logs
}

async function saveRole() {
  await http.post('/api/v1/tenant/system/roles', roleForm)
  ElMessage.success('自定义角色创建成功')
  roleDialog.value = false
  load()
}

onMounted(load)
</script>
