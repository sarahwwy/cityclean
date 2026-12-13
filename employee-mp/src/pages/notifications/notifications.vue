<template>
  <view class="notif-page">
    <view v-if="!items.length" class="empty">暂无派单或消息通知</view>
    <view
      v-for="n in items"
      :key="n.id"
      class="card"
      :class="{ unread: !n.isRead }"
      @click="markRead(n)"
    >
      <view class="row">
        <text class="cat">{{ categoryText(n.category) }}</text>
        <text class="time">{{ n.createdAt }}</text>
      </view>
      <text class="title">{{ n.title }}</text>
      <text class="content">{{ n.content }}</text>
    </view>
  </view>
</template>

<script setup lang="ts">
import { ref } from 'vue'
import { onShow } from '@dcloudio/uni-app'
import { request } from '../../utils/request'

const items = ref<any[]>([])

async function load() {
  items.value = await request({ url: '/api/v1/mp/notifications' })
}

async function markRead(n: any) {
  if (n.isRead) return
  await request({ url: `/api/v1/mp/notifications/${n.id}/read`, method: 'POST' })
  n.isRead = 1
}

function categoryText(c: string) {
  return ({
    TASK_DISPATCH: '新任务派单',
    COMPLAINT: '投诉整改通知',
    ATTENDANCE: '考勤通知',
    SYSTEM: '系统通知'
  } as any)[c] || c
}

onShow(load)
</script>

<style scoped>
.notif-page {
  padding: 24rpx;
}
.empty {
  background: #ffffff;
  border-radius: 16rpx;
  padding: 44rpx;
  text-align: center;
  font-size: 26rpx;
  color: #94a3b8;
}
.card {
  background: #ffffff;
  border-radius: 18rpx;
  padding: 24rpx;
  margin-bottom: 16rpx;
  border: 2rpx solid #e2e8f0;
}
.card.unread {
  background: #f0fdfa;
  border-color: #99f6e4;
}
.row {
  display: flex;
  justify-content: space-between;
  margin-bottom: 8rpx;
}
.cat {
  font-size: 22rpx;
  color: #0f766e;
  font-weight: 600;
}
.time {
  font-size: 22rpx;
  color: #94a3b8;
}
.title {
  display: block;
  font-size: 29rpx;
  font-weight: 700;
  color: #0f172a;
}
.content {
  display: block;
  font-size: 25rpx;
  color: #475569;
  margin-top: 8rpx;
  line-height: 1.5;
}
</style>
