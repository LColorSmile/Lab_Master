<template>
  <view class="page">
    <view class="hero"><view class="title">{{ session.user?.nickname || session.user?.username }}</view><view class="muted">{{ label(session.user?.role) }} · {{ session.user?.username }}</view></view>
    <view v-if="error" class="error">{{ error }}<button class="ghost small" @click="load">重试</button></view>
    <view class="card"><view class="menu row" @click="go('/pages/repairs/index')"><text>我的报修</text><text class="muted">查看维修进度 ›</text></view><view class="menu row" @click="go('/pages/learning/index')"><text>学习解除限制</text><text class="muted">安全知识学习 ›</text></view><view class="menu row" @click="go('/pages/assistant/index')"><text>实验室助手</text><text class="muted">问题咨询 ›</text></view></view>
    <view class="section-title">个人资料</view><view class="card"><view class="field"><text class="label">昵称</text><input v-model="nickname" maxlength="20" placeholder="请输入昵称" /></view><view class="field"><text class="label">邮箱</text><input v-model="email" maxlength="100" placeholder="请输入邮箱（可选）" /></view><view class="muted">绑定手机号：{{ session.user?.phone || '未绑定' }}</view><button class="small" style="margin-top:22rpx" :disabled="busy || !loaded" :loading="busy" @click="save">保存资料</button></view>
    <view v-if="['ADMIN','SYS_ADMIN'].includes(session.user?.role)" class="hint">管理员可在“预约”中切换至全部预约审批，在“我的报修”中切换至全部工单处理。系统规则等高级设置仍在网页版。</view>
    <button class="danger" :disabled="busy" @click="logout">退出登录</button>
  </view>
</template>
<script setup>
import { ref } from 'vue'
import { onShow } from '@dcloudio/uni-app'
import { get, put, post } from '../../services/api'
import { session, updateUser, clearSession, requireLogin } from '../../services/session'
import { label, go, toast, confirmAction } from '../../services/format'
const nickname = ref(''), email = ref(''), error = ref(''), busy = ref(false), loaded = ref(false)
async function load() { if (!requireLogin()) return; error.value=''; loaded.value=false; try { const user=await get('/auth/profile'); updateUser(user); nickname.value=user.nickname || ''; email.value=user.email || ''; loaded.value=true } catch(e) { error.value=e.message } }
onShow(load)
async function save() { if (busy.value) return; if (nickname.value.trim().length<2) { error.value='昵称至少 2 个字符'; return } if (email.value && !/^[^\s@]+@[^\s@]+\.[^\s@]+$/.test(email.value)) { error.value='邮箱格式不正确'; return } busy.value=true; error.value=''; try { await put('/auth/profile',{nickname:nickname.value.trim(),email:email.value.trim()}); await load(); toast('资料已更新') } catch(e) { error.value=e.message } finally { busy.value=false } }
async function logout() {
  if (busy.value || !await confirmAction('确定退出当前账号吗？')) return
  busy.value=true
  try { await post('/auth/logout') } catch { /* 本地退出始终生效。 */ }
  finally { clearSession(); busy.value=false; uni.reLaunch({url:'/pages/login/index'}) }
}
</script>
<style scoped>.menu{padding:26rpx 0;border-bottom:1rpx solid #eef1f7}.menu:last-child{border:0}</style>
