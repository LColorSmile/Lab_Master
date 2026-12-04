import { get, post } from './api'
import { session } from './session'
import { time } from './format'

let timer, busy = false, generation = 0
export function stopReminders() { generation++; clearInterval(timer); timer = null }
export function startReminders() {
  stopReminders()
  if (!session.token || !session.visible || !session.online) return
  poll()
  timer = setInterval(poll, 60000)
}
async function poll() {
  if (busy || !session.token || !session.visible || !session.online) return
  busy = true
  const version = generation, token = session.token
  const valid = () => version === generation && token === session.token && session.visible && session.online
  try {
    const data = await get('/reservation-reminders')
    if (!valid()) return
    for (const item of data.items || []) {
      if (!valid()) break
      const claim = await post(`/reservation-reminders/${item.id}/claim`)
      if (!valid()) break
      if (!claim.claimed) continue
      const shown = await new Promise(resolve => uni.showModal({
        title: '预约即将开始', content: `${claim.item.equipment_name}\n${time(claim.item.start_time)}\n请按时到场并完成签到。`,
        confirmText: '查看预约', cancelText: '知道了',
        success: r => resolve(r), fail: () => resolve(null)
      }))
      if (!shown || !valid()) break
      await post(`/reservation-reminders/${item.id}/ack`, { token: claim.token })
      if (shown.confirm && valid()) uni.navigateTo({ url: `/pages/reservations/detail?id=${item.id}` })
      break
    }
  } catch { /* 提醒失败不打断当前操作，下次前台轮询重试。 */ }
  finally { busy = false }
}
