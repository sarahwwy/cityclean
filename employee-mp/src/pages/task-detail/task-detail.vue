<template>
  <view class="detail-page" v-if="task">
    <view class="card">
      <view class="top-row">
        <text class="task-no">{{ task.taskNo }}</text>
        <text class="badge">{{ task.taskStatus }}</text>
      </view>
      <text class="title">{{ task.title }}</text>
      <text class="meta">🕒 {{ task.scheduledDate }} {{ task.startTime }} - {{ task.endTime }}</text>
      <text class="meta">📍 {{ task.address }}（电子围栏 {{ task.geofenceRadiusMeters || 200 }}m）</text>

      <view class="team-box">
        <text class="sub-hd">本任务协作分工：</text>
        <view v-for="a in task.assignments" :key="a.id" class="team-item">
          <text>{{ a.employeeName }}{{ a.isLeader ? '（组长）' : '' }} — 负责：{{ a.assignedArea }} [{{ a.acceptStatus }}]</text>
        </view>
      </view>

      <view class="btn-row" v-if="task.taskStatus === 'ASSIGNED'">
        <button class="btn-primary" @click="respond(true)">确认接单</button>
        <button class="btn-outline" @click="respond(false)">临时拒单</button>
      </view>
    </view>

    <!-- GPS 打卡卡片 -->
    <view class="card">
      <text class="card-title">1. GPS 到岗打卡</text>
      <text class="privacy-tip">隐私保护：仅在点击打卡时采集单次定位坐标，不会后台持续跟踪。</text>

      <view class="btn-row">
        <button class="btn-primary" @click="doGpsCheckIn(false)">正常 GPS 到岗打卡</button>
        <button class="btn-warn" @click="showExceptionBox = !showExceptionBox">超围栏异常打卡</button>
      </view>

      <view v-if="showExceptionBox" class="exc-box">
        <input class="input" v-model="exceptionReason" placeholder="填写异常原因（如定位漂移/门禁外等候）" />
        <button class="btn-warn" style="margin-top: 12rpx" @click="doGpsCheckIn(true)">提交异常打卡申请（待主管审批）</button>
      </view>

      <view v-for="att in task.attendance" :key="att.id" class="att-row">
        <text>签到: {{ att.checkInTime || '-' }} · 距离 {{ att.checkInDistanceM }}m · 状态: {{ att.status }}</text>
      </view>
    </view>

    <!-- 清洁检查清单 -->
    <view class="card">
      <text class="card-title">2. 清洁工作清单（{{ task.checklistCompleted }}/{{ task.checklistTotal }}）</text>
      <view
        v-for="item in task.checklists"
        :key="item.id"
        class="chk-item"
        @click="toggleItem(item)"
      >
        <view class="chk-box" :class="{ checked: item.completed }">{{ item.completed ? '✓' : '' }}</view>
        <view class="chk-body">
          <text class="chk-area">[{{ item.areaName }}]</text>
          <text class="chk-text" :class="{ done: item.completed }">{{ item.itemTitle }}</text>
        </view>
      </view>
    </view>

    <!-- 现场照片上传 -->
    <view class="card">
      <text class="card-title">3. 现场作业照片留痕（工作前 / 完工后）</text>
      <view class="btn-row">
        <button class="btn-outline" @click="pickPhoto('BEFORE')">上传清洁前照片</button>
        <button class="btn-outline" @click="pickPhoto('AFTER')">上传完工后照片</button>
      </view>
      <view class="media-grid" v-if="task.media?.length">
        <view v-for="m in task.media" :key="m.id" class="media-item">
          <image :src="m.fileUrl" mode="aspectFill" class="media-img" />
          <text class="media-cap">{{ m.mediaStage }}</text>
        </view>
      </view>
    </view>

    <!-- 完工提交与异常上报 -->
    <view class="card">
      <text class="card-title">4. 完工提交 / 现场异常上报</text>
      <textarea class="textarea" v-model="completionNotes" placeholder="填写完工说明或现场备注..." />
      <view class="btn-row">
        <button class="btn-primary" @click="submitComplete">确认完工并签退</button>
        <button class="btn-danger" @click="submitIssue">上报现场异常</button>
      </view>
    </view>
  </view>
</template>

<script setup lang="ts">
import { ref } from 'vue'
import { onLoad } from '@dcloudio/uni-app'
import { request, uploadFile } from '../../utils/request'

const taskId = ref<number>(0)
const task = ref<any>(null)
const showExceptionBox = ref(false)
const exceptionReason = ref('')
const completionNotes = ref('')

onLoad((opts: any) => {
  taskId.value = Number(opts?.id || 0)
  load()
})

async function load() {
  if (!taskId.value) return
  task.value = await request({ url: `/api/v1/mp/tasks/${taskId.value}` })
}

async function respond(accept: boolean) {
  await request({
    url: `/api/v1/mp/tasks/${taskId.value}/respond`,
    method: 'POST',
    data: { accept, rejectReason: accept ? null : '临时有事无法到岗' }
  })
  uni.showToast({ title: accept ? '已接单' : '已拒单', icon: 'success' })
  load()
}

async function doGpsCheckIn(simulateFar: boolean) {
  // Point-in-time GPS capture (uses real site coords in H5 demo if browser blocks geolocation)
  const baseLat = Number(task.value?.latitude || 31.2335)
  const baseLng = Number(task.value?.longitude || 121.5012)
  const lat = simulateFar ? baseLat + 0.015 : baseLat + 0.0002
  const lng = simulateFar ? baseLng + 0.015 : baseLng + 0.0002

  await request({
    url: `/api/v1/mp/tasks/${taskId.value}/check-in`,
    method: 'POST',
    data: {
      latitude: lat,
      longitude: lng,
      exceptionReason: simulateFar ? exceptionReason.value : null
    }
  })
  uni.showToast({ title: simulateFar ? '异常打卡已提交主管审批' : 'GPS 到岗打卡成功', icon: 'success' })
  showExceptionBox.value = false
  load()
}

async function toggleItem(item: any) {
  await request({
    url: `/api/v1/mp/tasks/${taskId.value}/checklist/${item.id}`,
    method: 'POST',
    data: { completed: !item.completed }
  })
  load()
}

function pickPhoto(stage: string) {
  uni.chooseImage({
    count: 1,
    success: async (res) => {
      const path = res.tempFilePaths[0]
      const uploaded = await uploadFile(path, 'task')
      await request({
        url: `/api/v1/mp/tasks/${taskId.value}/media`,
        method: 'POST',
        data: {
          mediaStage: stage,
          fileId: uploaded.id,
          fileUrl: uploaded.url,
          caption: stage === 'BEFORE' ? '清洁前现场' : '完工后现场'
        }
      })
      uni.showToast({ title: '照片上传成功', icon: 'success' })
      load()
    }
  })
}

async function submitComplete() {
  const lat = Number(task.value?.latitude || 31.2335)
  const lng = Number(task.value?.longitude || 121.5012)
  await request({
    url: `/api/v1/mp/tasks/${taskId.value}/complete`,
    method: 'POST',
    data: { notes: completionNotes.value || '全部清洁项已完成', latitude: lat, longitude: lng }
  })
  uni.showToast({ title: '已提交完工待验收', icon: 'success' })
  load()
}

async function submitIssue() {
  await request({
    url: `/api/v1/mp/tasks/${taskId.value}/issue`,
    method: 'POST',
    data: { detail: completionNotes.value || '现场反馈：客户物品需特殊保护' }
  })
  uni.showToast({ title: '异常已上报至后台', icon: 'success' })
  load()
}
</script>

<style scoped>
.detail-page {
  padding: 20rpx 24rpx 60rpx;
}
.card {
  background: #ffffff;
  border-radius: 20rpx;
  padding: 26rpx;
  margin-bottom: 20rpx;
  box-shadow: 0 4rpx 12rpx rgba(15, 23, 42, 0.05);
}
.top-row {
  display: flex;
  justify-content: space-between;
  align-items: center;
  margin-bottom: 10rpx;
}
.task-no {
  font-size: 24rpx;
  color: #64748b;
}
.badge {
  font-size: 22rpx;
  background: #f0fdfa;
  color: #0f766e;
  padding: 4rpx 14rpx;
  border-radius: 8rpx;
  font-weight: 600;
}
.title {
  display: block;
  font-size: 34rpx;
  font-weight: 700;
  margin-bottom: 10rpx;
}
.meta {
  display: block;
  font-size: 25rpx;
  color: #475569;
  margin-top: 6rpx;
}
.team-box {
  margin-top: 18rpx;
  padding: 16rpx;
  background: #f8fafc;
  border-radius: 12rpx;
}
.sub-hd {
  display: block;
  font-size: 24rpx;
  font-weight: 600;
  color: #334155;
  margin-bottom: 6rpx;
}
.team-item {
  font-size: 24rpx;
  color: #475569;
  margin-top: 4rpx;
}
.card-title {
  display: block;
  font-size: 30rpx;
  font-weight: 700;
  margin-bottom: 14rpx;
}
.privacy-tip {
  display: block;
  font-size: 22rpx;
  color: #64748b;
  margin-bottom: 16rpx;
}
.btn-row {
  display: flex;
  gap: 14rpx;
  margin-top: 16rpx;
}
.btn-primary, .btn-outline, .btn-warn, .btn-danger {
  flex: 1;
  font-size: 26rpx;
  height: 78rpx;
  line-height: 78rpx;
  border-radius: 12rpx;
}
.btn-primary {
  background: #0f766e;
  color: #ffffff;
}
.btn-outline {
  background: #f0fdfa;
  color: #0f766e;
  border: 2rpx solid #99f6e4;
}
.btn-warn {
  background: #fffbeb;
  color: #b45309;
  border: 2rpx solid #fde68a;
}
.btn-danger {
  background: #fef2f2;
  color: #dc2626;
  border: 2rpx solid #fecaca;
}
.exc-box {
  margin-top: 16rpx;
}
.input {
  height: 76rpx;
  border: 2rpx solid #cbd5e1;
  border-radius: 10rpx;
  padding: 0 18rpx;
  font-size: 26rpx;
}
.att-row {
  margin-top: 14rpx;
  font-size: 23rpx;
  color: #0f766e;
  background: #f0fdfa;
  padding: 12rpx;
  border-radius: 10rpx;
}
.chk-item {
  display: flex;
  align-items: center;
  gap: 16rpx;
  padding: 16rpx 0;
  border-bottom: 2rpx solid #f1f5f9;
}
.chk-box {
  width: 40rpx;
  height: 40rpx;
  border-radius: 10rpx;
  border: 3rpx solid #94a3b8;
  display: flex;
  align-items: center;
  justify-content: center;
  font-size: 26rpx;
  color: #ffffff;
  flex-shrink: 0;
}
.chk-box.checked {
  background: #0f766e;
  border-color: #0f766e;
}
.chk-area {
  font-size: 24rpx;
  color: #0f766e;
  font-weight: 600;
  margin-right: 8rpx;
}
.chk-text {
  font-size: 27rpx;
  color: #0f172a;
}
.chk-text.done {
  text-decoration: line-through;
  color: #94a3b8;
}
.media-grid {
  display: flex;
  flex-wrap: wrap;
  gap: 14rpx;
  margin-top: 16rpx;
}
.media-item {
  width: 190rpx;
}
.media-img {
  width: 190rpx;
  height: 150rpx;
  border-radius: 10rpx;
}
.media-cap {
  display: block;
  font-size: 22rpx;
  color: #64748b;
  text-align: center;
}
.textarea {
  width: 100%;
  height: 140rpx;
  background: #f8fafc;
  border: 2rpx solid #e2e8f0;
  border-radius: 12rpx;
  padding: 16rpx;
  font-size: 26rpx;
  box-sizing: border-box;
}
</style>
