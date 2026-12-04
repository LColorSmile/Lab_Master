<template>
  <Teleport to="body">
    <div v-if="items.length" class="approval-notice-layer">
      <TransitionGroup name="notice">
        <div
          v-for="item in items"
          :key="item.id"
          class="approval-notice-card"
        >
          <!-- 关闭按钮：用户可主动关闭 -->
          <button
            class="notice-close"
            type="button"
            aria-label="关闭"
            @click="dismiss(item.id)"
          >×</button>

          <div class="notice-body">
            <span class="notice-icon">✓</span>
            <p class="notice-text">{{ item.text }}</p>
          </div>

          <!-- 3 秒倒计时进度条 -->
          <div
            class="notice-progress"
            :style="{ animationDuration: item.life + 'ms' }"
          ></div>
        </div>
      </TransitionGroup>
    </div>
  </Teleport>
</template>

<script setup>
import { ref, watch, onBeforeUnmount } from 'vue'

const props = defineProps({
  /** [{ id, text }] 待展示的通知 */
  notices: { type: Array, default: () => [] },
  /** 单条通知展示时长（毫秒），默认 3 秒 */
  duration: { type: Number, default: 3000 },
  /** 多条通知之间的错开间隔（毫秒） */
  gap: { type: Number, default: 250 }
})

const emit = defineEmits(['close'])

const items = ref([])
const timers = new Map()

watch(
  () => props.notices,
  (list) => {
    if (!list || !list.length) return
    list.forEach((notice, idx) => {
      if (items.value.some(i => i.id === notice.id)) return
      const life = props.duration + idx * props.gap
      items.value.push({ ...notice, life })
      timers.set(
        notice.id,
        setTimeout(() => dismiss(notice.id), life)
      )
    })
  },
  { immediate: true, deep: true }
)

function dismiss(id) {
  const timer = timers.get(id)
  if (timer) {
    clearTimeout(timer)
    timers.delete(id)
  }
  items.value = items.value.filter(i => i.id !== id)
  emit('close', id)
}

onBeforeUnmount(() => {
  timers.forEach(timer => clearTimeout(timer))
  timers.clear()
})
</script>

<style scoped>
/* 文字不可被选取 */
.approval-notice-layer {
  position: fixed;
  top: 0;
  left: 0;
  width: 100%;
  height: 100%;
  z-index: 3000;
  display: flex;
  flex-direction: column;
  align-items: center;
  justify-content: center;
  gap: 14px;
  pointer-events: none; /* 不遮挡页面操作 */
  user-select: none;
  -webkit-user-select: none;
  -moz-user-select: none;
  -ms-user-select: none;
}

.approval-notice-card {
  position: relative;
  width: 520px;
  max-width: calc(100vw - 48px);
  max-height: 70vh; /* 合并的时间段很多时不会撑出屏幕 */
  overflow-y: auto;
  padding: 20px 44px 20px 22px;
  background: #ffffff;
  border-radius: 10px;
  border-left: 4px solid #67c23a;
  box-shadow: 0 8px 28px rgba(0, 0, 0, 0.16);
  pointer-events: auto; /* 卡片本身可点击关闭 */
  user-select: none;
  -webkit-user-select: none;
  -moz-user-select: none;
  -ms-user-select: none;
}

.notice-body {
  display: flex;
  align-items: flex-start;
  gap: 12px;
}

.notice-icon {
  flex: none;
  width: 26px;
  height: 26px;
  margin-top: 1px;
  border-radius: 50%;
  background: #67c23a;
  color: #fff;
  font-size: 16px;
  font-weight: 700;
  line-height: 26px;
  text-align: center;
}

.notice-text {
  margin: 0;
  font-size: 15px;
  line-height: 1.7;
  color: #303133;
  word-break: break-all;
}

.notice-close {
  position: absolute;
  top: 8px;
  right: 10px;
  width: 24px;
  height: 24px;
  padding: 0;
  border: none;
  border-radius: 50%;
  background: transparent;
  color: #909399;
  font-size: 18px;
  line-height: 1;
  cursor: pointer;
  transition: background 0.15s, color 0.15s;
}
.notice-close:hover {
  background: #f2f3f5;
  color: #303133;
}

/* 倒计时进度条（宽度 100% → 0） */
.notice-progress {
  position: absolute;
  left: 0;
  bottom: 0;
  height: 3px;
  width: 100%;
  background: #67c23a;
  animation-name: notice-countdown;
  animation-timing-function: linear;
  animation-fill-mode: forwards;
}
@keyframes notice-countdown {
  from { width: 100%; }
  to { width: 0; }
}

/* 进出场动画 */
.notice-enter-active {
  transition: opacity 0.25s ease, transform 0.25s ease;
}
.notice-leave-active {
  transition: opacity 0.25s ease, transform 0.25s ease;
  position: absolute;
}
.notice-enter-from {
  opacity: 0;
  transform: translateY(-14px) scale(0.96);
}
.notice-leave-to {
  opacity: 0;
  transform: translateY(-10px) scale(0.96);
}
</style>
