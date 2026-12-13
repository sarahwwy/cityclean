<template>
  <view class="wb-page">
    <view class="header-card">
      <view class="header-top">
        <view>
          <text class="emp-name">{{ wb.employeeName || '保洁员' }} · 工作中</text>
          <text class="date-line">今日任务 · {{ wb.date }}</text>
        </view>
        <view class="header-actions">
          <text class="link-btn" @click="goNotifications">消息</text>
          <text class="link-btn" @click="goAttendance">考勤</text>
          <text class="link-btn" @click="logout">退出</text>
        </view>
      </view>

      <view class="stat-strip">
        <view class="stat-box">
          <text class="stat-num">{{ wb.todayTotal || 0 }}</text>
          <text class="stat-lbl">今日任务</text>
        </view>
        <view class="stat-box">
          <text class="stat-num">{{ wb.completedCount || 0 }}</text>
          <text class="stat-lbl">已完成/待验</text>
        </view>
        <view class="stat-box">
          <text class="stat-num">{{ wb.inProgressCount || 0 }}</text>
          <text class="stat-lbl">进行中</text>
        </view>
        <view class="stat-box">
          <text class="stat-num">{{ wb.todayWorkHours || 0 }}h</text>
          <text class="stat-lbl">今日工时</text>
        </view>
      </view>
    </view>

    <view class="section">
      <view class="section-head">
        <text class="section-title">今日待执行任务 ({{ wb.todayTasks?.length || 0 }})</text>
        <text class="refresh" @click="load">刷新</text>
      </view>

      <view v-if="!wb.todayTasks?.length" class="empty">今日暂无派发任务，可查看下方全部任务</view>

      <view
        v-for="task in wb.todayTasks"
        :key="task.id"
        class="task-card"
        @click="openTask(task.id)"
      >
        <view class="task-top">
          <text class="source-pill" :class="task.sourceType">
            {{ sourceText(task.sourceType) }}
          </text>
          <text class="status-text">{{ statusText(task.taskStatus) }}</text>
        </view>
        <text class="task-title">{{ task.title }}</text>
        <text class="task-meta">{{ task.scheduledDate }} · {{ task.startTime }} - {{ task.endTime }}</text>
        <text class="task-addr">📍 {{ task.address }}</text>
        <view class="progress-row">
          <text class="prog-lbl">清单进度 {{ task.checklistCompleted }}/{{ task.checklistTotal }}</text>
          <text class="prog-pct">{{ task.progressPercent }}%</text>
        </view>
        <view class="progress-track">
          <view class="progress-fill" :style="{ width: (task.progressPercent || 0) + '%' }"></view>
        </view>
      </view>
    </view>

    <view class="section" v-if="wb.upcomingTasks?.length">
      <view class="section-head">
        <text class="section-title">全部指派任务 ({{ wb.upcomingTasks.length }})</text>
      </view>
      <view
        v-for="task in wb.upcomingTasks"
        :key="'all-' + task.id"
        class="task-card compact"
        @click="openTask(task.id)"
      >
        <view class="task-top">
          <text class="source-pill" :class="task.sourceType">{{ sourceText(task.sourceType) }}</text>
          <text class="status-text">{{ statusText(task.taskStatus) }}</text>
        </view>
        <text class="task-title">{{ task.title }}</text>
        <text class="task-meta">{{ task.scheduledDate }} {{ task.startTime }}-{{ task.endTime }} · {{ task.address }}</text>
      </view>
    </view>
  </view>
</template>

<script setup lang="ts">
import { ref } from 'vue'
import { onShow } from '@dcloudio/uni-app'
import { clearAuth, getToken, request } from '../../utils/request'

const wb = ref<any>({
  date: '',
  employeeName: '',
  todayTotal: 0,
  completedCount: 0,
  inProgressCount: 0,
  todayWorkHours: 0,
  todayTasks: [],
  upcomingTasks: []
})

async function load() {
  if (!getToken()) {
    uni.reLaunch({ url: '/pages/login/login' })
    return
  }
  wb.value = await request({ url: '/api/v1/mp/workbench' })
}

function openTask(id: number) {
  uni.navigateTo({ url: `/pages/task-detail/task-detail?id=${id}` })
}

function goAttendance() {
  uni.navigateTo({ url: '/pages/attendance/attendance' })
}

function goNotifications() {
  uni.navigateTo({ url: '/pages/notifications/notifications' })
}

function logout() {
  clearAuth()
  uni.reLaunch({ url: '/pages/login/login' })
}

function sourceText(s: string) {
  return ({ HOME_ORDER: '家庭保洁', COMMERCIAL_PLAN: '商业项目', QUALITY_RECTIFICATION: '质量整改' } as any)[s] || s
}

function statusText(s: string) {
  return ({
    ASSIGNED: '待接单', ACCEPTED: '待到岗', IN_PROGRESS: '服务中',
    SUBMITTED: '待验收', COMPLETED: '已完成', REJECTED: '需返工'
  } as any)[s] || s
}

onShow(load)
</script>

<style scoped>
.wb-page {
  padding: 24rpx 24rpx 60rpx;
}
.header-card {
  background: linear-gradient(135deg, #0f766e 0%, #115e59 100%);
  color: #ffffff;
  border-radius: 24rpx;
  padding: 30rpx;
  box-shadow: 0 10rpx 28rpx rgba(15, 118, 110, 0.25);
}
.header-top {
  display: flex;
  justify-content: space-between;
  align-items: flex-start;
}
.emp-name {
  display: block;
  font-size: 34rpx;
  font-weight: 700;
}
.date-line {
  display: block;
  font-size: 24rpx;
  opacity: 0.85;
  margin-top: 6rpx;
}
.header-actions {
  display: flex;
  gap: 16rpx;
}
.link-btn {
  font-size: 24rpx;
  background: rgba(255, 255, 255, 0.16);
  padding: 8rpx 18rpx;
  border-radius: 999rpx;
}
.stat-strip {
  display: grid;
  grid-template-columns: repeat(4, 1fr);
  gap: 12rpx;
  margin-top: 28rpx;
  padding-top: 22rpx;
  border-top: 2rpx solid rgba(255, 255, 255, 0.16);
}
.stat-box {
  text-align: center;
}
.stat-num {
  display: block;
  font-size: 36rpx;
  font-weight: 700;
}
.stat-lbl {
  display: block;
  font-size: 22rpx;
  opacity: 0.85;
  margin-top: 4rpx;
}
.section {
  margin-top: 30rpx;
}
.section-head {
  display: flex;
  justify-content: space-between;
  align-items: center;
  margin-bottom: 16rpx;
}
.section-title {
  font-size: 30rpx;
  font-weight: 700;
  color: #0f172a;
}
.refresh {
  font-size: 26rpx;
  color: #0f766e;
}
.empty {
  background: #ffffff;
  border-radius: 18rpx;
  padding: 40rpx;
  text-align: center;
  font-size: 26rpx;
  color: #94a3b8;
}
.task-card {
  background: #ffffff;
  border-radius: 20rpx;
  padding: 26rpx;
  margin-bottom: 18rpx;
  box-shadow: 0 4rpx 14rpx rgba(15, 23, 42, 0.05);
}
.task-top {
  display: flex;
  justify-content: space-between;
  align-items: center;
  margin-bottom: 12rpx;
}
.source-pill {
  font-size: 22rpx;
  padding: 4rpx 14rpx;
  border-radius: 8rpx;
  font-weight: 600;
}
.source-pill.HOME_ORDER {
  background: #ecfdf5;
  color: #047857;
}
.source-pill.COMMERCIAL_PLAN {
  background: #eff6ff;
  color: #1d4ed8;
}
.source-pill.QUALITY_RECTIFICATION {
  background: #fef2f2;
  color: #dc2626;
}
.status-text {
  font-size: 24rpx;
  font-weight: 600;
  color: #0f766e;
}
.task-title {
  display: block;
  font-size: 32rpx;
  font-weight: 700;
  color: #0f172a;
}
.task-meta {
  display: block;
  font-size: 24rpx;
  color: #475569;
  margin-top: 8rpx;
}
.task-addr {
  display: block;
  font-size: 24rpx;
  color: #64748b;
  margin-top: 6rpx;
}
.progress-row {
  display: flex;
  justify-content: space-between;
  font-size: 22rpx;
  color: #64748b;
  margin-top: 16rpx;
  margin-bottom: 8rpx;
}
.progress-track {
  height: 12rpx;
  background: #e2e8f0;
  border-radius: 999rpx;
  overflow: hidden;
}
.progress-fill {
  height: 100%;
  background: #0f766e;
  border-radius: 999rpx;
}
</style>
