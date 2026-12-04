package com.lab.equipment.entity;

import com.baomidou.mybatisplus.annotation.TableField;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;

import java.time.LocalDateTime;

/**
 * 审计日志表（不支持软删除）
 */
@Data
@TableName("audit_log")
public class AuditLog {

    private Long id;

    /** 操作人 */
    private Long userId;

    /** 操作人昵称（冗余） */
    private String userName;

    /** 操作人角色：SYS_ADMIN / ADMIN / TEACHER / STUDENT（非表字段，查询时回填） */
    @TableField(exist = false)
    private String userRole;

    /**
     * 操作类型枚举：LOGIN / CREATE / UPDATE / DELETE / APPROVE / CANCEL / ASSIGN / OTHER
     * 历史数据里还存在 CREATE_RESERVATION 这类「动作_对象」复合写法
     */
    private String action;

    /** 操作对象类型 */
    private String targetType;

    /** 操作对象 ID */
    private Long targetId;

    /** 操作详情 */
    private String detail;

    /** 操作 IP */
    private String ip;

    private LocalDateTime createTime;
}
