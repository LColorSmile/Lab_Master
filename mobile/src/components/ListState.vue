<template>
  <view v-if="error" class="error">{{ error }}<button class="small ghost" @click="$emit('retry')">重新加载</button></view>
  <view v-else-if="loading" class="empty">正在加载…</view>
  <view v-else-if="!count" class="empty">{{ empty }}</view>
  <button v-else-if="count < total" class="ghost" @click="$emit('more')">加载更多</button>
  <view v-else class="muted" style="text-align:center;padding:20rpx">已显示全部 {{ count }} 条</view>
</template>
<script setup>
defineProps({ error: String, loading: Boolean, count: Number, total: Number, empty: { type: String, default: '暂时没有记录' } })
defineEmits(['retry', 'more'])
</script>
