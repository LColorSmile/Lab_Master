import { ref } from 'vue'
import { onShow, onPullDownRefresh, onReachBottom, onUnload } from '@dcloudio/uni-app'
import { get } from '../services/api'
import { requireLogin } from '../services/session'

export function usePage(endpoint, params = () => ({})) {
  const items = ref([]), total = ref(0), loading = ref(false), error = ref('')
  let page = 0, version = 0
  async function load(reset = false) {
    if (!requireLogin() || (!reset && (loading.value || items.value.length >= total.value))) return
    const current = ++version
    loading.value = true; error.value = ''
    if (reset) { items.value = []; total.value = 0; page = 0 }
    const next = page + 1
    try {
      const data = await get(typeof endpoint === 'function' ? endpoint() : endpoint, { page: next, size: 12, ...params() })
      if (current !== version) return
      items.value = reset ? data.records : [...items.value, ...data.records]
      total.value = data.total; page = next
    } catch (e) { if (current === version) error.value = e.message }
    finally { if (current === version) { loading.value = false; uni.stopPullDownRefresh() } }
  }
  onShow(() => load(true))
  onPullDownRefresh(() => load(true))
  onReachBottom(() => load())
  onUnload(() => { version++ })
  return { items, total, loading, error, load }
}
