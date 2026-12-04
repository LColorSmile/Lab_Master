package com.lab.equipment.common.enums;

import java.util.Arrays;

/**
 * 审计日志 - 操作对象类型（对应 audit_log.target_type）
 * <p>
 * 说明：库中存在历史遗留值 RULE，与 RESERVATION_RULE 同义，标签保持一致。
 */
public enum AuditTargetType {

    RESERVATION("预约"),
    EQUIPMENT("设备"),
    REPAIR("报修"),
    USER("用户"),
    BLACKLIST("黑名单"),
    RESERVATION_RULE("预约规则"),
    EQUIPMENT_CATEGORY("设备分类"),
    AI_KNOWLEDGE("AI知识"),
    /** 历史遗留写法，等价于 RESERVATION_RULE */
    RULE("预约规则");

    private final String label;

    AuditTargetType(String label) {
        this.label = label;
    }

    public String getLabel() {
        return label;
    }

    /** 按库里的值取中文标签，取不到就返回原值 / 空串按空处理 */
    public static String labelOf(String value) {
        if (value == null || value.isBlank()) return "";
        return Arrays.stream(values())
                .filter(e -> e.name().equalsIgnoreCase(value.trim()))
                .map(AuditTargetType::getLabel)
                .findFirst()
                .orElse(value);
    }
}
