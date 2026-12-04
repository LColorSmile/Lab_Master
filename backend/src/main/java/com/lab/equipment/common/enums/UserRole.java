package com.lab.equipment.common.enums;

import java.util.Arrays;

/**
 * 用户角色枚举
 */
public enum UserRole {

    SYS_ADMIN("系统管理员"),
    ADMIN("实验室管理员"),
    TEACHER("教师"),
    STUDENT("学生");

    private final String label;

    UserRole(String label) {
        this.label = label;
    }

    public String getLabel() {
        return label;
    }

    /** 按角色代码取中文标签，取不到就返回原值 */
    public static String labelOf(String value) {
        if (value == null || value.isBlank()) return "";
        return Arrays.stream(values())
                .filter(e -> e.name().equalsIgnoreCase(value.trim()))
                .map(UserRole::getLabel)
                .findFirst()
                .orElse(value);
    }
}
