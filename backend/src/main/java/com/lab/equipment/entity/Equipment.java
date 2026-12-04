package com.lab.equipment.entity;

import com.baomidou.mybatisplus.annotation.TableField;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;
import lombok.EqualsAndHashCode;

import java.time.LocalDate;
import java.util.List;

/**
 * 设备表
 */
@Data
@EqualsAndHashCode(callSuper = true)
@TableName("equipment")
public class Equipment extends BaseEntity {

    /** 设备名称 */
    private String name;

    /** 设备型号 */
    private String model;

    /** 分类 ID */
    private Long categoryId;

    /** 存放位置 */
    private String location;

    /** 购入日期 */
    private LocalDate purchaseDate;

    /** 状态：WORKING / IDLE / FAULT / DISABLED */
    private String status;

    /** 备注 */
    private String remark;

    /** 实际使用时长（已完成签到签退，小时，每日凌晨快照） */
    private Double totalUsageHours;

    /** 累计预约次数（仅 APPROVED 状态，每日凌晨快照） */
    private Integer totalReservations;

    /** 快照生成日期 */
    private java.time.LocalDate usageSnapshotDate;

    /** 同名称设备总数（冗余计数，新增/删除设备时维护） */
    private Integer siblingCount;

    // ========== 关联展示字段（非数据库列，Service 层填充） ==========

    /** 分类名称 */
    @TableField(exist = false)
    private String categoryName;

    /** 已批准预约次数（实时汇总） */
    @TableField(exist = false)
    private Integer reservationCount;

    /** 实际使用时长（已完成签到签退，实时汇总） */
    @TableField(exist = false)
    private Double totalHours;

    /** 最近预约记录（列表页和详情抽屉都用） */
    @TableField(exist = false)
    private List<Reservation> recentReservations;
}
