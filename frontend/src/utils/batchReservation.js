export const isBookableEquipment = equipment => ['IDLE', 'WORKING'].includes(equipment?.status)

// 提交前提供逐条提示；设备状态、冲突和额度仍由后端事务最终校验。
export function validateBatchReservation({ title, items, equipment, rules = {}, now = Date.now() }) {
  if (!title.trim()) return '请填写批量预约标题'
  if (!items.length) return '请至少添加一条预约'
  if (rules.enableBatch === 0) return '系统已关闭批量预约功能'
  if (rules.minBatchItems > 1 && items.length < rules.minBatchItems) return `批量预约至少 ${rules.minBatchItems} 条，也可切换到单次预约`
  if (rules.maxBatchItems > 0 && items.length > rules.maxBatchItems) return `批量预约最多 ${rules.maxBatchItems} 条`
  const periods = []
  for (let i = 0; i < items.length; i++) {
    const item = items[i], prefix = `第 ${i + 1} 条预约：`
    if (!item.equipmentId || item.timeRange?.length !== 2 || !item.purpose?.trim()) return prefix + '请完整填写设备、开始结束时间和用途'
    const selected = equipment.find(e => String(e.id) === String(item.equipmentId))
    if (!isBookableEquipment(selected)) return prefix + `设备「${selected?.name || item.equipmentId}」当前不可预约，请重新选择`
    const [start, end] = item.timeRange.map(t => new Date(String(t).replace(' ', 'T')).getTime())
    if (!Number.isFinite(start) || !Number.isFinite(end)) return prefix + '请选择有效的开始和结束时间'
    if (start < now) return prefix + '开始时间不能早于当前时间，请同时确认日期和时分'
    if (end <= start) return prefix + '结束时间必须晚于开始时间'
    if (rules.maxDurationHours > 0 && end - start > rules.maxDurationHours * 3600000) return prefix + `时长不能超过 ${rules.maxDurationHours} 小时`
    if (rules.maxDaysInAdvance > 0 && start > now + rules.maxDaysInAdvance * 86400000) return prefix + `最多只能提前 ${rules.maxDaysInAdvance} 天预约`
    if (periods.some(p => String(p.equipmentId) === String(item.equipmentId) && start < p.end && end > p.start)) return prefix + '与本批次中同一设备的预约时段重叠'
    periods.push({ equipmentId: item.equipmentId, start, end })
  }
  return ''
}
