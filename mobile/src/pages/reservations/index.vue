<template>
  <view class="page"><view class="title">{{ allMode ? '预约管理' : '我的实验安排' }}</view><view class="subtitle">{{ allMode ? '查看预约并处理待审批申请' : '按时签到，让每一次预约顺利完成' }}</view>
    <view v-if="isAdmin" class="pill-row"><view class="pill" :class="{selected:!allMode}" @click="scope(false)">我的预约</view><view class="pill" :class="{selected:allMode}" @click="scope(true)">全部预约 / 审批</view></view>
    <button class="small" @click="go('/pages/reservations/calendar')">查看预约日历</button>
    <view class="pill-row"><view v-for="s in statuses" :key="s.value" class="pill" :class="{selected:status===s.value}" @click="filter(s.value)">{{ s.name }}</view></view>
    <view v-for="item in items" :key="item.id" class="card" @click="go('/pages/reservations/'+(item.batchGroupId ? 'group' : 'detail')+'?id='+item.id)">
      <view class="row"><text class="strong grow">{{ item.batchGroupId ? (item.batchTitle || '多设备预约') : item.equipmentName }}</text><text class="tag">{{ item.batchGroupId ? (item.batchItems?.length || 0)+' 台设备' : label(item.status) }}</text></view>
      <view v-if="item.batchGroupId && item.batchItems" class="paragraph">{{ item.batchItems.map(r=>r.equipmentName).join('、') }}</view>
      <view v-if="allMode" class="muted">预约人：{{ item.userName || '用户 #'+item.userId }}</view>
      <view class="details"><view>{{ time(item.startTime) }}</view><view class="muted">{{ item.batchGroupId ? '各设备时段、审批和签到状态见详情' : '至 '+time(item.endTime) }}</view></view>
      <view class="row" style="margin-top:20rpx"><text class="muted">{{ item.batchGroupId ? '同一次预约' : label(item.fulfillStatus || 'NOT_STARTED') }}</text><text class="link">{{ item.batchGroupId ? '查看本次预约 ›' : '查看与办理 ›' }}</text></view>
    </view>
    <ListState :error="error" :loading="loading" :count="items.length" :total="total" empty="当前分类下没有预约" @retry="load(true)" @more="load()" />
  </view>
</template>
<script setup>
import { ref, computed } from 'vue'
import { usePage } from '../../composables/usePage'
import { label, time, go } from '../../services/format'
import { session } from '../../services/session'
import ListState from '../../components/ListState.vue'
const status = ref('')
const allMode=ref(false)
const isAdmin=computed(()=>['ADMIN','SYS_ADMIN'].includes(session.user?.role))
const statuses = [{name:'全部',value:''},{name:'待审批',value:'PENDING'},{name:'已通过',value:'APPROVED'},{name:'改签中',value:'RESCHEDULE_PENDING'},{name:'已过期',value:'EXPIRED'},{name:'已取消',value:'CANCELLED'},{name:'已拒绝',value:'REJECTED'}]
const { items, total, loading, error, load } = usePage(() => allMode.value ? '/reservations' : '/reservations/my/groups', () => ({ status: status.value }))
function filter(value) { status.value = value; load(true) }
function scope(value){allMode.value=value;load(true)}
</script>
