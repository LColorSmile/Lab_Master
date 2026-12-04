/**
 * 预约状态：标签配色 / 中文文案 / 操作口径 —— 全站唯一真源
 *
 * 背景：Dashboard、ReservationList、ReservationCalendar 三个页面原先各自内联一份
 * statusTag / statusText 映射，且都漏了 RESCHEDULE_PENDING 与 EXPIRED，
 * 新增状态时必然漏改某一处。这里统一出口，改状态只需要动这一个文件。
 *
 * 与后端 com.lab.equipment.service.impl.ReservationServiceImpl 的状态常量保持一致。
 */

/** 预约状态枚举 */
export const RESERVATION_STATUS = {
  PENDING: 'PENDING',
  APPROVED: 'APPROVED',
  REJECTED: 'REJECTED',
  CANCELLED: 'CANCELLED',
  RESCHEDULE_PENDING: 'RESCHEDULE_PENDING',
  /** 已过期（系统自动）：时段结束时仍未审批 */
  EXPIRED: 'EXPIRED'
}

const TAG_MAP = {
  [RESERVATION_STATUS.PENDING]: 'warning',
  [RESERVATION_STATUS.APPROVED]: 'success',
  [RESERVATION_STATUS.REJECTED]: 'danger',
  [RESERVATION_STATUS.CANCELLED]: 'info',
  [RESERVATION_STATUS.RESCHEDULE_PENDING]: 'warning',
  [RESERVATION_STATUS.EXPIRED]: 'info'
}

const TEXT_MAP = {
  [RESERVATION_STATUS.PENDING]: '待审批',
  [RESERVATION_STATUS.APPROVED]: '已批准',
  [RESERVATION_STATUS.REJECTED]: '已拒绝',
  [RESERVATION_STATUS.CANCELLED]: '已取消',
  [RESERVATION_STATUS.RESCHEDULE_PENDING]: '改签待批',
  [RESERVATION_STATUS.EXPIRED]: '已过期'
}

/** el-tag 配色 */
export function statusTag(s) {
  return TAG_MAP[s] || 'info'
}

/** 中文文案 */
export function statusText(s) {
  return TEXT_MAP[s] || s || '未知'
}

/** 筛选下拉选项（含全部状态） */
export const RESERVATION_STATUS_OPTIONS = [
  { label: '待审批', value: RESERVATION_STATUS.PENDING },
  { label: '已批准', value: RESERVATION_STATUS.APPROVED },
  { label: '改签待批', value: RESERVATION_STATUS.RESCHEDULE_PENDING },
  { label: '已拒绝', value: RESERVATION_STATUS.REJECTED },
  { label: '已取消', value: RESERVATION_STATUS.CANCELLED },
  { label: '已过期', value: RESERVATION_STATUS.EXPIRED }
]

// ========== 履约状态 ==========

export function fulfillTag(s) {
  const map = { NOT_STARTED: 'info', CHECKED_IN: 'warning', COMPLETED: 'success', VIOLATED: 'danger' }
  return map[s] || 'info'
}

export function fulfillText(s) {
  const map = { NOT_STARTED: '待签到', CHECKED_IN: '待签退', COMPLETED: '已完成', VIOLATED: '已违约' }
  return map[s] || s || '待签到'
}

// ========== 操作口径 ==========

/**
 * 预约时段是否已开始（开始时间 <= 当前时间）。
 * 兼容后端两种返回格式："2026-08-18 16:00:00" 与 ISO 串。
 */
export function hasStarted(row) {
  if (!row?.startTime) return false
  const ts = new Date(String(row.startTime).replace(' ', 'T')).getTime()
  if (isNaN(ts)) return false
  return ts <= Date.now()
}

/** 可改签的状态（终态已取消 / 已拒绝不可改签，见后端 reschedule()） */
const RESCHEDULABLE = [
  RESERVATION_STATUS.PENDING,
  RESERVATION_STATUS.APPROVED,
  RESERVATION_STATUS.RESCHEDULE_PENDING
]

/** 可取消的状态 */
const CANCELLABLE = [...RESCHEDULABLE]

/**
 * 归属判断：当前用户有没有资格动这条预约。
 *
 * v3.8.6：后端 `ReservationServiceImpl.reschedule()` 已放开管理员
 * （设备检修、排课冲突需要管理员整批挪期），与 `cancel()` 的「本人或管理员」口径一致。
 * 非管理员仍然只能改自己的。
 *
 * 拿不到任一边的 id（未登录、接口没返回 userId）时返回 true，
 * 保持「不擅自隐藏」的旧行为，避免误伤。
 */
function isOwner(row, currentUserId, isAdmin) {
  if (isAdmin) return true
  if (currentUserId == null || row.userId == null) return true
  return String(row.userId) === String(currentUserId)
}

/**
 * 是否显示「改签」。
 * 归属：管理员可代用户改约（v3.8.6 后端已放开）；其他角色只能改自己的，
 * 非本人的行不渲染按钮，避免点了被后端 403 驳回。
 * EXPIRED 例外（v3.8.5）：过期单的原时段必然已过去，
 * 但后端已为其豁免「已开始不允许改签」与取消时限校验，
 * 这里同样放行，让用户能把过期单重新改到一个有效时段再提交审批。
 *
 * @param {Object} row 预约行（需带 userId、status、startTime）
 * @param {number|string} [currentUserId] 当前登录用户 id，传了才做归属校验
 * @param {boolean} [isAdmin] 管理员免归属校验
 */
export function canReschedule(row, currentUserId, isAdmin) {
  if (!row) return false
  if (!isOwner(row, currentUserId, isAdmin)) return false
  if (row.status === RESERVATION_STATUS.EXPIRED) return true
  if (hasStarted(row)) return false
  return RESCHEDULABLE.includes(row.status)
}

/**
 * 是否显示「取消」。过期单同样保留该出口（后端 cancel() 已豁免时限校验）。
 */
export function canCancel(row) {
  if (!row) return false
  if (row.status === RESERVATION_STATUS.EXPIRED) return true
  if (hasStarted(row)) return false
  return CANCELLABLE.includes(row.status)
}

/**
 * 是否显示管理员的「通过 / 拒绝」。
 * 只有 PENDING（含改签提交的 RESCHEDULE_PENDING）可审批；
 * 过期单后端 approve() 会直接拒绝「预约时段已结束，无法再审批」。
 */
export function canApprove(row) {
  if (!row) return false
  return row.status === RESERVATION_STATUS.PENDING
    || row.status === RESERVATION_STATUS.RESCHEDULE_PENDING
}
