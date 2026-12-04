package com.lab.equipment.security;

import org.springframework.stereotype.Component;

/**
 * 当前登录用户持有者（从 SecurityContext 获取）
 * 提供便捷的静态方法获取当前 userId 和 role
 */
@Component
public class CurrentUserHolder {

    /** 获取当前登录用户 ID */
    public static Long getCurrentUserId() {
        var authentication = org.springframework.security.core.context.SecurityContextHolder
                .getContext().getAuthentication();
        if (authentication == null) return null;
        Object principal = authentication.getPrincipal();
        if (principal instanceof Long) {
            return (Long) principal;
        }
        return null;
    }

    /** 获取当前登录用户的角色 */
    public static String getCurrentUserRole() {
        var authentication = org.springframework.security.core.context.SecurityContextHolder
                .getContext().getAuthentication();
        if (authentication == null) return null;
        var authorities = authentication.getAuthorities();
        if (authorities != null && !authorities.isEmpty()) {
            // authority 格式为 "ROLE_ADMIN"
            return authorities.iterator().next().getAuthority().replace("ROLE_", "");
        }
        return null;
    }

    /** 是否已登录 */
    public static boolean isAuthenticated() {
        return org.springframework.security.core.context.SecurityContextHolder
                .getContext().getAuthentication() != null
                && org.springframework.security.core.context.SecurityContextHolder
                .getContext().getAuthentication().isAuthenticated();
    }
}
