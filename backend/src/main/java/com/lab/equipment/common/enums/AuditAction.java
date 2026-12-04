package com.lab.equipment.common.enums;

import java.util.Arrays;

/**
 * 审计日志 - 操作动作（对应 audit_log.action）
 * <p>
 * 现存两类写法，均需在界面上正确展示：
 * <ul>
 *   <li>切面 {@code AuditLogAspect} 写入的动作：CREATE / UPDATE / DELETE / APPROVE / ASSIGN / CANCEL / LOGIN / OTHER</li>
 *   <li>早期版本写入的「动作_对象」复合值：CREATE_RESERVATION / APPROVE_RESERVATION ...</li>
 * </ul>
 */
public enum AuditAction {

    LOGIN("登录"),
    CREATE("创建"),
    UPDATE("修改"),
    DELETE("删除"),
    APPROVE("审批"),
    REJECT("驳回"),
    CANCEL("取消"),
    ASSIGN("分配"),
    RESCHEDULE("改期"),
    OTHER("其他"),

    // —— 早期复合写法，保留兼容 ——
    CREATE_RESERVATION("创建预约"),
    APPROVE_RESERVATION("审批预约"),
    CANCEL_RESERVATION("取消预约"),
    CREATE_USER("新增用户"),
    UPDATE_RULES("修改规则"),
    ASSIGN_REPAIR("分配报修");

    private final String label;

    AuditAction(String label) {
        this.label = label;
    }

    public String getLabel() {
        return label;
    }

    /** 按库里的值取中文标签，取不到就返回原值 */
    public static String labelOf(String value) {
        if (value == null || value.isBlank()) return "";
        return Arrays.stream(values())
                .filter(e -> e.name().equalsIgnoreCase(value.trim()))
                .map(AuditAction::getLabel)
                .findFirst()
                .orElse(value);
    }
}
