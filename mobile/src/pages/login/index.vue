<template>
  <view class="page login-page">
    <view class="brand">LAB MASTER</view>
    <view class="title"><view>每一次探索，</view><view>从这里开始。</view></view>
    <view class="subtitle">实验室设备与服务，随时触手可及。</view>
    <view class="card login-card">
      <view class="strong">欢迎回来</view>
      <view class="field"><text class="label">账号</text><input v-model="username" placeholder="请输入已有账号" maxlength="64" /></view>
      <view class="field"><text class="label">密码</text><input v-model="password" password placeholder="请输入密码" maxlength="64" @confirm="submit" /></view>
      <view v-if="error" class="error">{{ error }}</view>
      <button class="primary" :loading="busy" :disabled="busy" @click="submit">登录</button>
      <view class="actions"><button class="ghost small" @click="go('/pages/account/index?mode=register')">注册账号</button><button class="ghost small" @click="go('/pages/account/index?mode=reset')">找回密码</button></view>
    </view>
    <view class="muted" style="text-align:center">使用与网页版相同的账号和密码</view>
  </view>
</template>
<script setup>
import { ref } from 'vue'
import { onShow } from '@dcloudio/uni-app'
import { request } from '../../services/api'
import { session, saveSession } from '../../services/session'
import { startReminders } from '../../services/reminders'
import { go, tab } from '../../services/format'
const username = ref(''), password = ref(''), error = ref(''), busy = ref(false)
onShow(() => { if (session.token) tab('home') })
async function submit() {
  if (busy.value) return
  if (!username.value.trim() || !password.value) { error.value = '请输入账号和密码'; return }
  busy.value = true; error.value = ''
  try {
    const data = await request('/auth/login', { method: 'POST', public: true, data: { username: username.value.trim(), password: password.value } })
    saveSession(data); password.value = ''; tab('home'); startReminders()
  } catch (e) { error.value = e.message } finally { busy.value = false }
}
</script>
<style scoped>.login-page{padding-top:100rpx}.login-card{margin-top:70rpx;padding:36rpx}</style>
