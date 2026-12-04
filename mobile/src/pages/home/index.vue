<template>
  <view class="page">
    <view class="row"><view><view class="brand">LAB MASTER</view><view class="title">你好，{{ session.user?.nickname || session.user?.username || '同学' }}</view></view><text class="tag">{{ label(session.user?.role) }}</text></view>
    <view class="hero"><view class="title">让实验更有序</view><view class="muted" style="margin:16rpx 0 26rpx">发现设备，安排下一次探索。</view><button class="small" @click="tab('equipment')">查找设备 · 开始预约</button></view>
    <view class="grid">
      <view class="shortcut" @click="tab('reservations')"><view class="symbol">◷</view><view class="strong">我的预约</view><view class="muted">查看安排与签到</view></view>
      <view class="shortcut" @click="go('/pages/repairs/form')"><view class="symbol">＋</view><view class="strong">设备报修</view><view class="muted">反馈设备异常</view></view>
      <view class="shortcut" @click="go('/pages/learning/index')"><view class="symbol">▤</view><view class="strong">安全学习</view><view class="muted">学习解除限期限制</view></view>
      <view class="shortcut" @click="go('/pages/assistant/index')"><view class="symbol">✦</view><view class="strong">实验室助手</view><view class="muted">解答使用与预约问题</view></view>
    </view>
    <view class="row section-title"><text>即将开始</text><text class="link muted" @click="tab('reservations')">全部预约 ›</text></view>
    <view v-if="error" class="error">{{ error }}<button class="ghost small" @click="load">重试</button></view>
    <view v-else-if="loading" class="empty">正在加载…</view>
    <view v-else-if="!upcoming.length" class="card"><view class="strong">暂时没有即将开始的预约</view><view class="muted">开始前 15 分钟内的预约将在这里显示。</view></view>
    <view v-for="item in upcoming" :key="item.id" class="card" @click="go('/pages/reservations/detail?id='+item.id)"><view class="row"><text class="strong">{{ item.equipment_name }}</text><text class="tag good">即将开始</text></view><view class="details">{{ time(item.start_time) }}<view class="muted">{{ item.location || '位置见设备详情' }}</view></view></view>
    <view class="hint">请按时签到、签退。预约临近时，保持小程序打开可收到应用内提醒。</view>
  </view>
</template>
<script setup>
import { ref } from 'vue'
import { onShow, onPullDownRefresh } from '@dcloudio/uni-app'
import { get } from '../../services/api'
import { session, requireLogin } from '../../services/session'
import { label, time, tab, go } from '../../services/format'
const upcoming = ref([]), loading = ref(false), error = ref('')
async function load() {
  if (!requireLogin() || loading.value) { uni.stopPullDownRefresh(); return }
  loading.value = true; error.value = ''; upcoming.value = []
  try { upcoming.value = (await get('/reservation-reminders')).items || [] }
  catch (e) { error.value = e.message } finally { loading.value = false; uni.stopPullDownRefresh() }
}
onShow(load); onPullDownRefresh(load)
</script>
