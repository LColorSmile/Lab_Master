import { computed } from 'vue'
import { useUserStore } from '@/stores/user'

/**
 * 权限判定统一入口
 *
 * 背景：['ADMIN','SYS_ADMIN'] 曾成对硬编码在 6 个页面里，两个管理员角色权限完全重叠，
 * 系统管理员只是「实验室管理员 + 2 个加挂菜单」，不是职能分工。v3.3 重划为四层模型：
 *
 *   1. 配置与合规（改角色、预约规则、黑名单）  → SYS_ADMIN 独占
 *   2. 监督与追溯（审计日志）                  → SYS_ADMIN 全量 / ADMIN 仅自身
 *   3. 运营执行（设备、审批、派单、导出）      → ADMIN 主力 + SYS_ADMIN
 *   4. 日常使用（发起预约、发起报修）          → 全体
 *
 * 这里只负责「按钮显不显」，真正的拦截在后端 @PreAuthorize，前端隐藏不等于安全。
 */
export function usePermission() {
  const userStore = useUserStore()
  const role = computed(() => userStore.userInfo?.role)

  const isSysAdmin = computed(() => role.value === 'SYS_ADMIN')
  const isLabAdmin = computed(() => role.value === 'ADMIN')
  const isTeacher = computed(() => role.value === 'TEACHER')
  const isStudent = computed(() => role.value === 'STUDENT')

  /** 管理员并集：运营执行层 */
  const isAdmin = computed(() => isSysAdmin.value || isLabAdmin.value)

  /** 配置主权：改角色、改预约规则、拉黑。ADMIN 只能看不能改 */
  const canManageUsers = computed(() => isSysAdmin.value)
  const canConfigSystem = computed(() => isSysAdmin.value)

  /** 用户列表只读：ADMIN 审批时要确认申请人身份，因此放行只读 */
  const canViewUsers = computed(() => isAdmin.value)

  /** 审计日志：ADMIN 可进入，但后端强制收敛到自身操作 */
  const canViewAudit = computed(() => isAdmin.value)
  const canViewAllAudit = computed(() => isSysAdmin.value)

  /** 批量预约与资源组合：ADMIN、SYS_ADMIN、TEACHER，学生不可 */
  const canBatchReserve = computed(() => isAdmin.value || isTeacher.value)

  /**
   * 预约日历是否展示全部占用记录：学生明细只看本人，教师可看全部占用。
   * 完整私人明细由后端限制为本人或管理员，教师收到的他人记录已经脱敏。
   */
  const canViewAllReservations = computed(() => isAdmin.value || isTeacher.value)

  /** 数据导出：预约/报修/统计。学生仅本人数据 */
  const canExportBusiness = computed(() => isAdmin.value)

  return {
    role,
    isSysAdmin,
    isLabAdmin,
    isTeacher,
    isStudent,
    isAdmin,
    canManageUsers,
    canConfigSystem,
    canViewUsers,
    canViewAudit,
    canViewAllAudit,
    canBatchReserve,
    canViewAllReservations,
    canExportBusiness
  }
}
