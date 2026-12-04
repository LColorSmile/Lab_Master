package com.lab.equipment.entity;

import com.baomidou.mybatisplus.annotation.TableField;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;

import java.time.LocalDateTime;

/**
 * 黑名单表（不继承 BaseEntity —— 没有 deleted 字段）
 */
@Data
@TableName("blacklist")
public class Blacklist {

    private Long id;

    /** 类型：USER / EQUIPMENT */
    private String type;

    /** 被限制的用户（USER 类型必填） */
    private Long userId;

    /** 被限制的设备（EQUIPMENT 类型必填） */
    private Long equipmentId;

    /** 加入黑名单的原因 */
    private String reason;

    /** 过期时间，NULL = 永久 */
    private LocalDateTime expireTime;

    private LocalDateTime createTime;

    /** 操作人 */
    private Long createdBy;

    // ========== 非表字段（查询时回填） ==========

    /** 被拉黑对象名称（用户昵称/账号 或 设备名称） */
    @TableField(exist = false)
    private String targetName;

    /** 生效状态：ACTIVE 生效中 / EXPIRED 已过期（按 expireTime 计算） */
    @TableField(exist = false)
    private String status;

    /** 操作人名称 */
    @TableField(exist = false)
    private String createdByName;
}
