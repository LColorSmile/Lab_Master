<template>
  <div class="collapsible-text">
    <div class="ct-body">{{ visibleText }}</div>
    <el-button
      v-if="collapsible"
      link
      type="primary"
      size="small"
      class="ct-toggle"
      @click="expanded = !expanded"
    >{{ expanded ? '收起' : `展开全文（共 ${text.length} 字）` }}</el-button>
  </div>
</template>

<script setup>
import { ref, computed, watch } from 'vue'

/**
 * 长文本折叠（默认收起，点击展开）
 *
 * 用途：报修工单描述、AI 诊断结果这类长度不可控的文本。
 * 直接整段塞进 el-descriptions 会把卡片撑得很高，短描述和千字长文混在一个列表里尤其难看。
 *
 * 为什么用「字数阈值」而不是 CSS line-clamp：
 * line-clamp 要判断「是否真的溢出了」就得读 scrollHeight，属于渲染后测量，
 * SSR / 单元测试 / 首帧都拿不到，容易出现「文本没超长却挂了个展开按钮」。
 * 字数阈值是纯 computed，行为确定、可测，代价只是截断位置不按视觉行数对齐。
 */
const props = defineProps({
  /** 原文 */
  text: { type: String, default: '' },
  /** 超过多少字才折叠 */
  threshold: { type: Number, default: 80 }
})

const expanded = ref(false)

// 切换工单时重置展开状态，避免上一条的「已展开」带到下一条
watch(() => props.text, () => { expanded.value = false })

const collapsible = computed(() => (props.text || '').length > props.threshold)
const visibleText = computed(() => {
  const t = props.text || ''
  if (!t) return '-'
  if (expanded.value || !collapsible.value) return t
  return t.slice(0, props.threshold) + '…'
})
</script>

<style scoped>
.collapsible-text {
  /* 文本内部可能带换行（AI 诊断追加的段落用 \n\n 分隔），必须保留 */
  white-space: pre-wrap;
  word-break: break-word;
  line-height: 1.7;
  font-size: 13px;
  color: #606266;
}
.ct-toggle {
  padding: 0;
  margin-top: 2px;
  height: 20px;
  vertical-align: baseline;
}
</style>
