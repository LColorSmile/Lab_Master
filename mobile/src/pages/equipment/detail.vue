<template>
  <view class="page">
    <view v-if="error" class="error">{{ error }}<button class="ghost small" @click="load">重新加载</button></view>
    <view v-if="item" class="card">
      <text class="tag">{{ item.categoryName || '实验设备' }}</text><view class="title" style="margin-top:22rpx">{{ item.name }}</view><view class="subtitle">{{ item.model || '型号未填写' }}</view>
      <view class="details"><view class="row"><text class="muted">当前状态</text><text>{{ label(item.status) }}</text></view><view class="row"><text class="muted">存放位置</text><text>{{ item.location || '—' }}</text></view><view class="row"><text class="muted">累计预约</text><text>{{ item.reservationCount || 0 }} 次</text></view></view>
      <view v-if="item.remark" class="paragraph">{{ item.remark }}</view>
      <view class="actions"><button class="primary" :disabled="!['IDLE','WORKING'].includes(item.status)" @click="go('/pages/reservations/form?equipmentId='+id)">预约设备</button><button @click="go('/pages/repairs/form?equipmentId='+id)">设备报修</button></view>
    </view>
    <view v-else-if="!error" class="empty">正在加载…</view>
    <view class="hint">使用前请检查设备状态。具体可预约时间以提交时的校验结果为准。</view>
  </view>
</template>
<script setup>
import { ref } from 'vue'
import { onLoad, onShow } from '@dcloudio/uni-app'
import { get } from '../../services/api'
import { requireLogin } from '../../services/session'
import { label, go } from '../../services/format'
const id = ref(''), item = ref(null), error = ref('')
onLoad(q => { id.value = q.id })
async function load() { if (!requireLogin()) return; item.value = null; error.value = ''; try { item.value = await get('/equipment/'+id.value) } catch(e) { error.value = e.message } }
onShow(load)
</script>
