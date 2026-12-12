<template>
  <view class="att-page">
    <view v-if="!records.length" class="empty">暂无考勤打卡记录</view>
    <view v-for="r in records" :key="r.id" class="card">
      <view class="row">
        <text class="date">{{ r.attendanceDate }} · 任务 #{{ r.taskId }}</text>
        <text class="status" :class="r.status">{{ r.status }}</text>
      </view>
      <text class="meta">到岗签到：{{ r.checkInTime || '-' }}（距服务点 {{ r.checkInDistanceM }}m）</text>
      <text class="meta">完工签退：{{ r.checkOutTime || '-' }} · 工时 {{ r.workMinutes || 0 }} 分钟</text>
      <text v-if="r.exceptionReason" class="exc">异常说明：{{ r.exceptionReason }}</text>
    </view>
  </view>
</template>

<script setup lang="ts">
import { ref } from 'vue'
import { onShow } from '@dcloudio/uni-app'
import { request } from '../../utils/request'

const records = ref<any[]>([])

onShow(async () => {
  records.value = await request({ url: '/api/v1/mp/attendance' })
})
</script>

<style scoped>
.att-page {
  padding: 24rpx;
}
.empty {
  background: #fff;
  padding: 40rpx;
  text-align: center;
  border-radius: 16rpx;
  color: #94a3b8;
  font-size: 26rpx;
}
.card {
  background: #ffffff;
  border-radius: 18rpx;
  padding: 24rpx;
  margin-bottom: 16rpx;
  box-shadow: 0 4rpx 10rpx rgba(15, 23, 42, 0.05);
}
.row {
  display: flex;
  justify-content: space-between;
  margin-bottom: 10rpx;
}
.date {
  font-size: 28rpx;
  font-weight: 700;
}
.status {
  font-size: 22rpx;
  padding: 4rpx 12rpx;
  border-radius: 8rpx;
  background: #ecfdf5;
  color: #047857;
}
.status.ABNORMAL_PENDING {
  background: #fffbeb;
  color: #b45309;
}
.meta {
  display: block;
  font-size: 24rpx;
  color: #475569;
  margin-top: 6rpx;
}
.exc {
  display: block;
  font-size: 24rpx;
  color: #dc2626;
  margin-top: 8rpx;
}
</style>
