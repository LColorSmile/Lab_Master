/**
 * 开发阶段账号白名单（后端对接前的前端兜底校验）
 * 后端就绪后此处改为从后端 /api/auth/profile 拉取真实用户信息
 *
 * 4 个合法测试账号，全部密码 123456
 */
export const VALID_ACCOUNTS = {
  admin:    { password: '123456', role: 'SYS_ADMIN', nickname: '系统管理员', id: 1 },
  manager:  { password: '123456', role: 'ADMIN',     nickname: '李管理员',   id: 2 },
  teacher:  { password: '123456', role: 'TEACHER',   nickname: '王老师',     id: 3 },
  zhangsan: { password: '123456', role: 'STUDENT',   nickname: '张三',       id: 4 }
}

export const VALID_ROLES = ['STUDENT', 'TEACHER', 'ADMIN', 'SYS_ADMIN']

/**
 * 校验 userInfo 是否合法
 * 后端已对接：不再校验 username 白名单，只校验基本字段完整性 + role 是否合法
 */
export function isValidUserInfo(userInfo) {
  if (!userInfo || typeof userInfo !== 'object') return false
  if (!userInfo.id || !userInfo.username) return false
  if (!VALID_ROLES.includes(userInfo.role)) return false
  return true
}

/**
 * 根据 username 查表，查到返回完整账号对象，查不到返回 null
 */
export function findAccount(username) {
  const key = String(username || '').toLowerCase()
  return VALID_ACCOUNTS[key] || null
}
