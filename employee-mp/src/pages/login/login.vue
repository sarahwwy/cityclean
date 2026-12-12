<template>
  <view class="login-page">
    <view class="hero">
      <view class="logo">CC</view>
      <text class="title">CityClean 员工工作台</text>
      <text class="subtitle">一线保洁员与班组主管现场作业端</text>
    </view>

    <view class="card">
      <view class="field">
        <text class="label">企业编码</text>
        <input class="input" v-model="tenantCode" placeholder="例如 hongda-clean" />
      </view>
      <view class="field">
        <text class="label">手机号 / 账号</text>
        <input class="input" v-model="username" placeholder="例如 13800138001" />
      </view>
      <view class="field">
        <text class="label">登录密码</text>
        <input class="input" v-model="password" password placeholder="请输入密码" />
      </view>

      <button class="btn-primary" :loading="loading" @click="doLogin">登录工作台</button>

      <button class="btn-wx" @click="doWxLogin">微信一键授权登录（小程序）</button>

      <view class="demo-section">
        <text class="demo-label">快捷填入演示员工账号：</text>
        <view class="demo-row">
          <view class="chip" @click="fill('hongda-clean', '13800138001')">李阿姨（宏达）</view>
          <view class="chip" @click="fill('hongda-clean', '13800138002')">王师傅（宏达）</view>
          <view class="chip" @click="fill('blue-sky', '13700137001')">周阿姨（蓝天）</view>
        </view>
      </view>
    </view>

    <view class="privacy-note">
      隐私告知：仅在您主动点击「到岗打卡」时采集单次定位以校验 200 米服务地点围栏，绝不在后台持续追踪位置。
    </view>
  </view>
</template>

<script setup lang="ts">
import { ref } from 'vue'
import { request, setAuth } from '../../utils/request'

const tenantCode = ref('hongda-clean')
const username = ref('13800138001')
const password = ref('Admin@123')
const loading = ref(false)

function fill(t: string, u: string) {
  tenantCode.value = t
  username.value = u
  password.value = 'Admin@123'
}

async function doLogin() {
  loading.value = true
  try {
    const data = await request({
      url: '/api/v1/mp/auth/login',
      method: 'POST',
      data: {
        tenantCode: tenantCode.value,
        username: username.value,
        password: password.value
      }
    })
    setAuth(data)
    uni.showToast({ title: '登录成功', icon: 'success' })
    setTimeout(() => {
      uni.reLaunch({ url: '/pages/workbench/workbench' })
    }, 300)
  } finally {
    loading.value = false
  }
}

async function doWxLogin() {
  // #ifdef MP-WEIXIN
  uni.login({
    provider: 'weixin',
    success: async (loginRes) => {
      const data = await request({
        url: '/api/v1/mp/auth/wx-login',
        method: 'POST',
        data: { tenantCode: tenantCode.value, wxCode: loginRes.code, phone: username.value }
      })
      setAuth(data)
      uni.reLaunch({ url: '/pages/workbench/workbench' })
    }
  })
  // #endif
  // #ifndef MP-WEIXIN
  const data = await request({
    url: '/api/v1/mp/auth/wx-login',
    method: 'POST',
    data: { tenantCode: tenantCode.value, wxCode: 'h5_mock_code', phone: username.value }
  })
  setAuth(data)
  uni.showToast({ title: '模拟微信绑定登录成功', icon: 'success' })
  uni.reLaunch({ url: '/pages/workbench/workbench' })
  // #endif
}
</script>

<style scoped>
.login-page {
  min-height: 100vh;
  padding: 40rpx 32rpx;
  background: linear-gradient(180deg, #0f766e 0%, #0f766e 320rpx, #f4f6f9 320rpx);
}
.hero {
  display: flex;
  flex-direction: column;
  align-items: center;
  padding: 36rpx 0 42rpx;
  color: #ffffff;
}
.logo {
  width: 96rpx;
  height: 96rpx;
  border-radius: 24rpx;
  background: rgba(255, 255, 255, 0.18);
  border: 2rpx solid rgba(255, 255, 255, 0.35);
  display: flex;
  align-items: center;
  justify-content: center;
  font-size: 38rpx;
  font-weight: 800;
  margin-bottom: 18rpx;
}
.title {
  font-size: 40rpx;
  font-weight: 700;
}
.subtitle {
  margin-top: 8rpx;
  font-size: 26rpx;
  opacity: 0.9;
}
.card {
  background: #ffffff;
  border-radius: 24rpx;
  padding: 36rpx 30rpx;
  box-shadow: 0 12rpx 36rpx rgba(15, 23, 42, 0.08);
}
.field {
  margin-bottom: 24rpx;
}
.label {
  display: block;
  font-size: 26rpx;
  color: #475569;
  margin-bottom: 10rpx;
  font-weight: 500;
}
.input {
  height: 84rpx;
  background: #f8fafc;
  border: 2rpx solid #e2e8f0;
  border-radius: 14rpx;
  padding: 0 22rpx;
  font-size: 28rpx;
}
.btn-primary {
  background: #0f766e;
  color: #ffffff;
  border-radius: 14rpx;
  height: 88rpx;
  line-height: 88rpx;
  font-size: 30rpx;
  font-weight: 600;
  margin-top: 12rpx;
}
.btn-wx {
  background: #f0fdfa;
  color: #0f766e;
  border: 2rpx solid #99f6e4;
  border-radius: 14rpx;
  height: 84rpx;
  line-height: 84rpx;
  font-size: 28rpx;
  margin-top: 18rpx;
}
.demo-section {
  margin-top: 28rpx;
  padding-top: 22rpx;
  border-top: 2rpx solid #f1f5f9;
}
.demo-label {
  display: block;
  font-size: 24rpx;
  color: #64748b;
  margin-bottom: 12rpx;
}
.demo-row {
  display: flex;
  flex-wrap: wrap;
  gap: 12rpx;
}
.chip {
  font-size: 24rpx;
  color: #0f766e;
  background: #f0fdfa;
  border: 2rpx solid #ccfbf1;
  padding: 10rpx 18rpx;
  border-radius: 999rpx;
}
.privacy-note {
  margin-top: 28rpx;
  font-size: 22rpx;
  line-height: 1.6;
  color: #64748b;
  text-align: center;
  padding: 0 16rpx;
}
</style>
