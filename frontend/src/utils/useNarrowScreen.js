import { ref, onMounted, onBeforeUnmount } from 'vue'

/** 与导航的手机断点保持一致，避免固定操作列占满窄屏表格。 */
export function useNarrowScreen() {
  const media = window.matchMedia('(max-width: 767px)')
  const isNarrow = ref(media.matches)
  const update = event => { isNarrow.value = event.matches }
  onMounted(() => media.addEventListener('change', update))
  onBeforeUnmount(() => media.removeEventListener('change', update))
  return isNarrow
}
