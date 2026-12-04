package com.lab.equipment.common.util;

import com.lab.equipment.security.CurrentUserHolder;
import com.lab.equipment.common.exception.BusinessException;

/**
 * 角色权限判定统一入口
 * <p>
 * 背景：早期代码里 {@code ['ADMIN','SYS_ADMIN']} 成对硬编码散落 13 处，
 * 两个管理员角色权限完全重叠，系统管理员只是「实验室管理员 + 2 个加挂特权菜单」，
 * 不是真正的职能分工。本次重划后按四层模型收敛：
 * <ol>
 *   <li>配置与合规（用户角色、预约规则、黑名单）→ SYS_ADMIN 独占</li>
 *   <li>监督与追溯（审计日志）→ SYS_ADMIN 全量，ADMIN 仅自身</li>
 *   <li>运营执行（设备分类、预约审批、报修派单、数据导出）→ ADMIN 主力 + SYS_ADMIN</li>
 *   <li>日常使用（发起预约、发起报修）→ 全体</li>
 * </ol>
 * 所有角色判断必须走这里，禁止在业务代码里再写角色字符串字面量。
 */
public final class PermissionUtils {

    private PermissionUtils() {}

    /** 当前角色，未登录返回 null */
    public static String currentRole() {
        return CurrentUserHolder.getCurrentUserRole();
    }

    /** 系统管理员 */
    public static boolean isSysAdmin() {
        return "SYS_ADMIN".equals(currentRole());
    }

    /** 实验室管理员（运营执行者） */
    public static boolean isLabAdmin() {
        return "ADMIN".equals(currentRole());
    }

    /** 管理员并集：设备/审批/派单等运营动作 */
    public static boolean isAdmin() {
        return isSysAdmin() || isLabAdmin();
    }

    /** 私有业务记录只允许本人或管理员访问。 */
    public static boolean isOwnerOrAdmin(Long ownerId) {
        Long currentUserId = CurrentUserHolder.getCurrentUserId();
        return currentUserId != null && (isAdmin() || currentUserId.equals(ownerId));
    }

    public static void requireOwnerOrAdmin(Long ownerId) {
        if (!isOwnerOrAdmin(ownerId)) {
            throw BusinessException.forbidden("无权访问此记录");
        }
    }

    public static boolean isTeacher() {
        return "TEACHER".equals(currentRole());
    }

    public static boolean isStudent() {
        return "STUDENT".equals(currentRole());
    }

    /** 预约审批：仅管理员 */
    public static boolean canApproveReservation() {
        return isAdmin();
    }

    /** 批量预约：管理员与教师（学生不可，避免绕过单条预约的时限校验） */
    public static boolean canBatchReserve() {
        return isAdmin() || isTeacher();
    }

    /** 系统配置主权：预约规则、黑名单。改变的是他人权利边界，仅系统管理员 */
    public static boolean canConfigSystem() {
        return isSysAdmin();
    }

    /** 用户管理写操作：建号、改角色、重置密码、启停、删除。仅系统管理员 */
    public static boolean canManageUsers() {
        return isSysAdmin();
    }

    /** 用户列表只读：管理员可见（用于审批时确认申请人身份），系统管理员同享 */
    public static boolean canViewUsers() {
        return isAdmin();
    }

    /** 审计日志可见：管理员起可见 */
    public static boolean canViewAudit() {
        return isAdmin();
    }

    /** 审计日志全量：仅系统管理员；实验室管理员强制收敛到自身操作 */
    public static boolean canViewAllAudit() {
        return isSysAdmin();
    }

    /** 业务数据导出（预约/报修）：管理员全量，其余角色仅本人数据 */
    public static boolean canExportBusiness() {
        return isAdmin();
    }

    /** 统计报表导出：管理员与教师 */
    public static boolean canExportStatistics() {
        return isAdmin() || isTeacher();
    }
}
