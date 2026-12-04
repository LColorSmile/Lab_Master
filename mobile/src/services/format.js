export const labels = {
  IDLE: '空闲', WORKING: '使用中', FAULT: '故障', DISABLED: '已停用',
  PENDING: '待审批', APPROVED: '已通过', REJECTED: '已拒绝', CANCELLED: '已取消', RESCHEDULE_PENDING: '改签待审批', EXPIRED: '已过期',
  NOT_STARTED: '未签到', CHECKED_IN: '使用中', COMPLETED: '已完成', VIOLATED: '已违约',
  PROCESSING: '维修中', DONE: '已修复', CLOSED: '已关闭', HIGH: '高', MEDIUM: '中', LOW: '低',
  STUDENT: '学生', TEACHER: '教师', ADMIN: '设备管理员', SYS_ADMIN: '系统管理员'
}
export const label = value => labels[value] || value || '—'
export const repairLabel = value => value === 'PENDING' ? '待接单' : label(value)
export const time = value => value ? String(value).replace('T', ' ').slice(0, 16) : '—'
export const date = (value = new Date()) => `${value.getFullYear()}-${String(value.getMonth()+1).padStart(2,'0')}-${String(value.getDate()).padStart(2,'0')}`
export const toast = title => uni.showToast({ title, icon: 'none' })
export const go = url => uni.navigateTo({ url })
export const tab = name => uni.switchTab({ url: `/pages/${name}/index` })
export const confirmAction = (content, title = '操作确认') => new Promise(resolve => uni.showModal({ title, content, success: r => resolve(r.confirm), fail: () => resolve(false) }))

export function validatePeriod(startDate, startTime, endDate, endTime) {
  // 不依赖手机对带空格日期的解析；日期输入均来自原生 picker。
  const parse = (d,t) => { const [y,m,day] = d.split('-').map(Number); const [h,min] = t.split(':').map(Number); return new Date(y,m-1,day,h,min).getTime() }
  const start = parse(startDate,startTime), end = parse(endDate,endTime)
  if (!Number.isFinite(start) || !Number.isFinite(end)) return '请选择完整的预约时间'
  if (start <= Date.now()) return '开始时间需要晚于当前时间'
  if (end <= start) return '结束时间需要晚于开始时间'
  return ''
}
