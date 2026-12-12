<template>
  <div>
    <div class="page-header">
      <div>
        <h1>客户管理（CRM）</h1>
        <p>同时管理家庭客户与企业客户，支持「一客多址」（多套房屋 / 多个办公地点）与经纬度电子围栏配置</p>
      </div>
      <el-button type="primary" @click="custDialog = true">新增客户</el-button>
    </div>

    <div class="surface-card">
      <div class="toolbar-row">
        <div class="toolbar-left">
          <el-radio-group v-model="typeFilter" @change="load">
            <el-radio-button label="">全部客户</el-radio-button>
            <el-radio-button label="HOME">家庭客户</el-radio-button>
            <el-radio-button label="ENTERPRISE">企业客户</el-radio-button>
          </el-radio-group>
          <el-input v-model="keyword" placeholder="搜索姓名/企业名/电话" clearable style="width: 240px" @change="load" />
        </div>
      </div>

      <el-table :data="customers" stripe>
        <el-table-column prop="customerCode" label="编号" width="130" />
        <el-table-column label="类型" width="100">
          <template #default="{ row }">
            <el-tag :type="row.customerType === 'ENTERPRISE' ? 'primary' : 'success'">
              {{ row.customerType === 'ENTERPRISE' ? '企业客户' : '家庭客户' }}
            </el-tag>
          </template>
        </el-table-column>
        <el-table-column prop="customerName" label="客户/企业名称" min-width="180" />
        <el-table-column prop="contactName" label="联系人" width="120" />
        <el-table-column prop="phone" label="联系电话" width="140" />
        <el-table-column prop="levelTag" label="等级" width="110" />
        <el-table-column prop="sourceChannel" label="来源渠道" width="120" />
        <el-table-column label="操作" width="150" fixed="right">
          <template #default="{ row }">
            <el-button size="small" type="primary" plain @click="openLocations(row)">管理服务地址</el-button>
          </template>
        </el-table-column>
      </el-table>
    </div>

    <!-- 新增客户 -->
    <el-dialog v-model="custDialog" title="新增客户" width="480px">
      <el-form :model="custForm" label-width="92px">
        <el-form-item label="客户类型">
          <el-radio-group v-model="custForm.customerType">
            <el-radio label="HOME">家庭客户</el-radio>
            <el-radio label="ENTERPRISE">企业客户</el-radio>
          </el-radio-group>
        </el-form-item>
        <el-form-item label="客户名称"><el-input v-model="custForm.customerName" /></el-form-item>
        <el-form-item label="联系人"><el-input v-model="custForm.contactName" /></el-form-item>
        <el-form-item label="手机号"><el-input v-model="custForm.phone" /></el-form-item>
        <el-form-item label="客户等级">
          <el-select v-model="custForm.levelTag" style="width: 100%">
            <el-option label="普通客户" value="NORMAL" />
            <el-option label="VIP 客户" value="VIP" />
            <el-option label="大客户" value="KEY_ACCOUNT" />
          </el-select>
        </el-form-item>
        <el-form-item label="来源渠道"><el-input v-model="custForm.sourceChannel" placeholder="如 微信小程序/老客转介绍" /></el-form-item>
      </el-form>
      <template #footer>
        <el-button @click="custDialog = false">取消</el-button>
        <el-button type="primary" @click="saveCustomer">保存</el-button>
      </template>
    </el-dialog>

    <!-- 多服务地址抽屉 -->
    <el-drawer v-model="locDrawer.visible" :title="`${locDrawer.customerName} — 服务地址列表`" size="560px">
      <div style="margin-bottom: 16px">
        <el-button type="primary" size="small" @click="locDialog = true">新增服务地址</el-button>
      </div>
      <el-table :data="locations" stripe size="small">
        <el-table-column prop="label" label="标签" width="110" />
        <el-table-column prop="address" label="详细地址" min-width="180" />
        <el-table-column label="面积" width="80">
          <template #default="{ row }">{{ row.areaSqm || '-' }}㎡</template>
        </el-table-column>
        <el-table-column label="GPS 坐标" width="150">
          <template #default="{ row }">{{ row.latitude }}, {{ row.longitude }}</template>
        </el-table-column>
      </el-table>
    </el-drawer>

    <el-dialog v-model="locDialog" title="新增服务地址" width="460px">
      <el-form :model="locForm" label-width="92px">
        <el-form-item label="地址标签"><el-input v-model="locForm.label" placeholder="如 浦东新居 / 总部A座" /></el-form-item>
        <el-form-item label="详细地址"><el-input v-model="locForm.address" /></el-form-item>
        <el-form-item label="行政区"><el-input v-model="locForm.district" placeholder="如 浦东新区" /></el-form-item>
        <el-form-item label="面积(㎡)"><el-input-number v-model="locForm.areaSqm" :min="10" /></el-form-item>
        <el-form-item label="纬度(Lat)"><el-input-number v-model="locForm.latitude" :precision="6" :step="0.001" /></el-form-item>
        <el-form-item label="经度(Lng)"><el-input-number v-model="locForm.longitude" :precision="6" :step="0.001" /></el-form-item>
      </el-form>
      <template #footer>
        <el-button @click="locDialog = false">取消</el-button>
        <el-button type="primary" @click="saveLocation">保存地址</el-button>
      </template>
    </el-dialog>
  </div>
</template>

<script setup lang="ts">
import { onMounted, reactive, ref } from 'vue'
import { ElMessage } from 'element-plus'
import http from '@/api/http'

const typeFilter = ref('')
const keyword = ref('')
const customers = ref<any[]>([])
const locations = ref<any[]>([])
const custDialog = ref(false)
const locDialog = ref(false)
const locDrawer = reactive({ visible: false, customerId: 0, customerName: '' })

const custForm = reactive({ customerType: 'HOME', customerName: '', contactName: '', phone: '', levelTag: 'NORMAL', sourceChannel: '电话咨询' })
const locForm = reactive({ label: '', address: '', district: '浦东新区', areaSqm: 100, latitude: 31.2335, longitude: 121.5012, isDefault: 1 })

async function load() {
  customers.value = await http.get('/api/v1/tenant/customers', {
    params: { type: typeFilter.value || undefined, keyword: keyword.value || undefined }
  })
}

async function saveCustomer() {
  await http.post('/api/v1/tenant/customers', custForm)
  ElMessage.success('客户创建成功')
  custDialog.value = false
  load()
}

async function openLocations(row: any) {
  locDrawer.customerId = row.id
  locDrawer.customerName = row.customerName
  locDrawer.visible = true
  locations.value = await http.get(`/api/v1/tenant/customers/${row.id}/locations`)
}

async function saveLocation() {
  await http.post(`/api/v1/tenant/customers/${locDrawer.customerId}/locations`, locForm)
  ElMessage.success('服务地址已添加')
  locDialog.value = false
  locations.value = await http.get(`/api/v1/tenant/customers/${locDrawer.customerId}/locations`)
}

onMounted(load)
</script>
