// 页面只负责展示；阅读时长、确认及解除资格始终由后端决定。
// generation 防止切页、切文章后，旧请求重新启动计时或覆盖当前文章。
export function createReader({ send, changed, available = () => true, now = () => Date.now(), every = setInterval, cancel = clearInterval }) {
  const state = { task: null, articleId: null, seconds: 0, running: false, busy: false, error: '' }
  let token, heartbeatTimer, displayTimer, syncedAt = 0, generation = 0, disposed = false
  const article = () => state.task?.articles.find(a => a.knowledge_id === state.articleId)
  const emit = () => { if (!disposed) changed({ ...state }) }
  function stop() { state.running = false; cancel(heartbeatTimer); cancel(displayTimer) }
  function sync(data) { state.task = data; syncedAt = now(); state.seconds = article()?.read_seconds || 0 }
  function fail(error) { stop(); state.seconds = article()?.read_seconds || 0; state.error = error.message || '连接中断，请继续阅读' }
  async function pause() {
    const old = { task: state.task?.id, article: state.articleId, token }
    const version = ++generation
    token = null; stop(); state.busy = false; state.seconds = article()?.read_seconds || 0; emit()
    if (!old.token) return
    try { const data = await send(old.task, old.article, { action: 'pause', token: old.token }); if (version === generation && !disposed) { sync(data); emit() } }
    catch { /* 离线或离开页面时，保留最近已确认的服务端进度。 */ }
  }
  async function open(task, id) {
    await pause()
    if (disposed || !available()) return
    const version = ++generation
    state.task = task; state.articleId = id; state.seconds = article()?.read_seconds || 0; state.error = ''; state.busy = true; emit()
    try {
      const data = await send(task.id, id, { action: 'open' })
      if (version !== generation || disposed || !available()) return
      sync(data); token = data.token
      if (!article()?.confirmed_at) {
        state.running = true
        heartbeatTimer = every(heartbeat, 10000)
        displayTimer = every(tick, 1000)
      }
    } catch(e) { if (version === generation) fail(e) }
    finally { if (version === generation) { state.busy = false; emit() } }
  }
  function tick() {
    if (!state.running || !article()) return
    if (!available()) { pause(); return }
    const elapsed = Math.max(0, Math.floor((now()-syncedAt)/1000))
    if (elapsed > 20) { state.error = '进度同步超时，请继续阅读'; pause(); return }
    state.seconds = Math.min(article().required_seconds, article().read_seconds + Math.min(elapsed,15)); emit()
  }
  async function heartbeat() {
    if (!state.running || state.busy) return
    if (!available()) { await pause(); return }
    const version = generation
    state.busy = true
    try { const data = await send(state.task.id, state.articleId, { action: 'heartbeat', token }); if (version === generation && !disposed) sync(data) }
    catch(e) { if (version === generation) fail(e) }
    finally { if (version === generation) { state.busy = false; emit() } }
  }
  async function confirm() {
    if (!state.running || state.busy || !available() || article()?.read_seconds < article()?.required_seconds) return false
    const version = generation
    state.busy = true; emit()
    try {
      const data = await send(state.task.id, state.articleId, { action: 'confirm', token })
      if (version !== generation || disposed) return false
      sync(data); stop(); token = null; return true
    } catch(e) { if (version === generation) fail(e); return false }
    finally { if (version === generation) { state.busy = false; emit() } }
  }
  return {
    open, pause, confirm, tick, heartbeat,
    setTask(task) { generation++; token = null; stop(); state.task = task; state.articleId = null; state.seconds = 0; state.busy = false; state.error = ''; emit() },
    dispose() { disposed = true; return pause() }
  }
}
