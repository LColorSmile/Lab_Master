<template>
  <view class="page"><view class="row" style="margin-bottom:28rpx"><text class="title">{{ allMode ? '报修工单' : '我的报修' }}</text><button class="small primary" @click="go('/pages/repairs/form')">发起报修</button></view>
    <view v-if="isAdmin" class="pill-row"><view class="pill" :class="{selected:!allMode}" @click="scope(false)">我的报修</view><view class="pill" :class="{selected:allMode}" @click="scope(true)">全部工单 / 处理</view></view>
    <view v-if="allMode" class="pill-row"><view v-for="s in statuses" :key="s.value" class="pill" :class="{selected:status===s.value}" @click="filter(s.value)">{{ s.name }}</view></view>
    <view v-if="allMode" class="field"><text class="label">优先级</text><picker :range="priorities" range-key="name" :value="priorityIndex" @change="setPriority"><view class="picker">{{ priorities[priorityIndex].name }} ⌄</view></picker></view>
    <view v-for="item in items" :key="item.id" class="card" @click="go('/pages/repairs/detail?id='+item.id)"><view class="row"><text class="strong grow">{{ item.title }}</text><text class="tag">{{ repairLabel(item.status) }}</text></view><view class="muted" style="margin-top:16rpx">{{ item.equipmentName }} · {{ label(item.priority) }}</view><view v-if="allMode" class="muted">报修人：{{ item.reporterName || '用户 #'+item.reporterId }}</view><view class="details row"><text class="muted">{{ time(item.createTime) }}</text><text class="link">查看进度 ›</text></view></view>
    <ListState :error="error" :loading="loading" :count="items.length" :total="total" empty="暂时没有报修记录" @retry="load(true)" @more="load()" />
  </view>
</template>
<script setup>
import { ref, computed } from 'vue'
import { usePage } from '../../composables/usePage'
import { time, repairLabel, label, go } from '../../services/format'
import { session } from '../../services/session'
import ListState from '../../components/ListState.vue'
const isAdmin=computed(()=>['ADMIN','SYS_ADMIN'].includes(session.user?.role))
const allMode=ref(false),status=ref(''),priorityIndex=ref(0)
const statuses=[{name:'全部',value:''},{name:'待接单',value:'PENDING'},{name:'维修中',value:'PROCESSING'},{name:'已完成',value:'DONE'},{name:'已关闭',value:'CLOSED'}]
const priorities=[{name:'全部优先级',value:''},{name:'高',value:'HIGH'},{name:'中',value:'MEDIUM'},{name:'低',value:'LOW'}]
const { items, total, loading, error, load } = usePage(() => allMode.value ? '/repairs' : '/repairs/my', () => allMode.value ? {status:status.value,priority:priorities[priorityIndex.value].value} : {})
function scope(value){allMode.value=value;load(true)}
function filter(value){status.value=value;load(true)}
function setPriority(e){priorityIndex.value=Number(e.detail.value);load(true)}
</script>
