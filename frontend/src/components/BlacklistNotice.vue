<template>
  <Teleport to="body">
    <div v-if="visible" class="bl-mask">
      <div class="bl-dialog" role="alertdialog" aria-modal="true" aria-labelledby="bl-title">
        <div class="bl-head">
          <span class="bl-icon">!</span>
          <h3 id="bl-title" class="bl-title">您已被列入黑名单</h3>
        </div>

        <div class="bl-scroll">
          <div v-for="item in records" :key="item.id" class="bl-block">
            <div class="bl-reason-row">
              <span class="bl-label">列入原因</span>
              <p class="bl-reason">{{ item.reason || '（管理员未填写原因）' }}</p>
            </div>
            <div class="bl-meta">
              <div class="bl-meta-item">
                <span class="bl-meta-label">生效期限</span>
                <span class="bl-meta-value" :class="{ 'is-permanent': !item.expireTime }">
                  {{ expireText(item.expireTime) }}
                </span>
              </div>
              <div class="bl-meta-item">
                <span class="bl-meta-label">列入时间</span>
                <span class="bl-meta-value">{{ fmt(item.createTime) }}</span>
              </div>
              <div class="bl-meta-item">
                <span class="bl-meta-label">操作人</span>
                <span class="bl-meta-value">{{ item.createdByName || '系统管理员' }}</span>
              </div>
            </div>
          </div>

          <p class="bl-tip">
            黑名单生效期间，您<b>无法预约任何设备</b>。
            <template v-if="hasPermanent">永久生效的限制需由系统管理员手动解除；</template>
            <template v-else>设有限期的记录到期后将自动失效；</template>
            如有疑问请联系系统管理员。
          </p>
        </div>

        <div class="bl-foot">
          <button v-if="records.some(r => r.expireTime)" type="button" class="bl-btn" @click="emit('learn')">学习并申请解除</button>
          <button type="button" class="bl-btn" @click="close">我知道了</button>
        </div>
      </div>
    </div>
  </Teleport>
</template>

<script setup>
import { computed, watch, onBeforeUnmount } from 'vue'

const props = defineProps({
  /** 当前用户生效中的黑名单记录数组 */
  records: { type: Array, default: () => [] }
})

const emit = defineEmits(['close', 'learn'])

const visible = computed(() => props.records.length > 0)
const hasPermanent = computed(() => props.records.some(r => !r.expireTime))

/** 后端返回 "yyyy-MM-dd HH:mm:ss" 或 "yyyy-MM-ddTHH:mm:ss"，统一裁到分钟 */
function fmt(value) {
  if (!value) return '—'
  return String(value).replace('T', ' ').slice(0, 16)
}

function expireText(expireTime) {
  return expireTime ? `至 ${fmt(expireTime)}` : '永久生效'
}

/** 弹窗打开时锁定页面滚动，关闭后恢复 */
let prevOverflow = ''
watch(visible, (open) => {
  if (open) {
    prevOverflow = document.body.style.overflow
    document.body.style.overflow = 'hidden'
  } else {
    document.body.style.overflow = prevOverflow
  }
}, { immediate: true })

onBeforeUnmount(() => {
  document.body.style.overflow = prevOverflow
})

function close() {
  emit('close')
}
</script>

<style scoped>
/* 遮罩铺满全屏，拦截一切点击：只能点「我知道了」关闭 */
.bl-mask {
  position: fixed;
  inset: 0;
  z-index: 4000;
  background: rgba(0, 0, 0, 0.5);
  display: flex;
  align-items: center;
  justify-content: center;
  padding: 24px;
}

.bl-dialog {
  width: 560px;
  max-width: 100%;
  max-height: 86vh;
  display: flex;
  flex-direction: column;
  background: #fff;
  border-radius: 12px;
  box-shadow: 0 16px 48px rgba(0, 0, 0, 0.24);
  overflow: hidden;
}

.bl-head {
  display: flex;
  align-items: center;
  gap: 12px;
  padding: 20px 24px 0;
}

.bl-icon {
  flex: none;
  width: 28px;
  height: 28px;
  border-radius: 50%;
  background: #e24b4a;
  color: #fff;
  font-size: 18px;
  font-weight: 700;
  line-height: 28px;
  text-align: center;
}

.bl-title {
  margin: 0;
  font-size: 18px;
  font-weight: 600;
  color: #c0302c;
}

.bl-scroll {
  padding: 16px 24px 8px;
  overflow-y: auto;
}

.bl-block + .bl-block {
  margin-top: 16px;
  padding-top: 16px;
  border-top: 1px dashed #e4e7ed;
}

.bl-reason-row {
  display: flex;
  gap: 10px;
  align-items: flex-start;
}

.bl-label {
  flex: none;
  margin-top: 3px;
  padding: 1px 8px;
  border-radius: 4px;
  background: #fcebeb;
  color: #a32d2d;
  font-size: 12px;
  line-height: 18px;
}

.bl-reason {
  margin: 0;
  font-size: 15px;
  line-height: 1.7;
  color: #303133;
  word-break: break-word;
}

.bl-meta {
  display: flex;
  flex-wrap: wrap;
  gap: 8px 28px;
  margin-top: 14px;
}

.bl-meta-item {
  display: flex;
  align-items: baseline;
  gap: 6px;
}

.bl-meta-label {
  font-size: 13px;
  color: #909399;
}

.bl-meta-value {
  font-size: 13px;
  color: #303133;
}

.bl-meta-value.is-permanent {
  color: #c0302c;
  font-weight: 600;
}

.bl-tip {
  margin: 18px 0 4px;
  padding: 10px 12px;
  border-radius: 6px;
  background: #f7f8fa;
  font-size: 13px;
  line-height: 1.7;
  color: #606266;
}

.bl-foot {
  display: flex;
  justify-content: flex-end;
  padding: 14px 24px 20px;
}

.bl-btn {
  min-width: 108px;
  height: 36px;
  padding: 0 20px;
  border: none;
  border-radius: 6px;
  background: #e24b4a;
  color: #fff;
  font-size: 14px;
  cursor: pointer;
  transition: background 0.15s;
}

.bl-btn:hover {
  background: #c93b3a;
}
</style>
