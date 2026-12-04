package com.lab.equipment.entity;

import com.baomidou.mybatisplus.annotation.TableField;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;
import lombok.EqualsAndHashCode;

import java.time.LocalDateTime;

/**
 * 预约表
 */
@Data
@EqualsAndHashCode(callSuper = true)
@TableName("reservation")
public class Reservation extends BaseEntity {

    /** 批量预约分组 ID */
    private String batchGroupId;

    /** 批量预约标题 */
    private String batchTitle;

    /** 预约的设备 */
    private Long equipmentId;

    /** 预约人 */
    private Long userId;

    /** 预约开始时间 */
    private LocalDateTime startTime;

    /** 预约结束时间 */
    private LocalDateTime endTime;

    /** 预约用途 */
    private String purpose;

    /** 改签前原始开始时间 */
    private LocalDateTime originalStartTime;

    /** 改签前原始结束时间 */
    private LocalDateTime originalEndTime;

    /** 改签原因 */
    private String rescheduleReason;

    /** 状态：PENDING / APPROVED / REJECTED / CANCELLED / RESCHEDULE_PENDING */
    private String status;

    /** 审批备注 */
    private String remark;

    /** 审批人 ID */
    private Long approvedBy;

    /** 审批时间 */
    private LocalDateTime approvedTime;

    // ========== 履约信息（v3.8） ==========

    /** 签到时间 */
    private LocalDateTime checkInTime;

    /** 签退时间 */
    private LocalDateTime checkOutTime;

    /**
     * 履约状态：
     * NOT_STARTED 待签到 / CHECKED_IN 已签到待签退 / COMPLETED 已完成 / VIOLATED 已违约（超时未签到或超时未签退）
     */
    private String fulfillStatus;

    /** 该违约是否已计入过自动拉黑（避免管理员解除后被立刻重新拉黑） */
    private Boolean violationCounted;

    // ========== 关联展示字段（非数据库列，Service 层填充） ==========

    /** 设备名称 */
    @TableField(exist = false)
    private String equipmentName;

    /** 预约人昵称 */
    @TableField(exist = false)
    private String userName;

    /**
     * 是否显示「签到」按钮（非表字段，由 Service 回填）。
     * 只看权限与履约状态，不含时间窗：预约一经批准就显示按钮，
     * 避免学生在开始前看不到任何入口、错过签到窗口。
     * 能否点击由 checkInHint 决定——为 null 表示此刻可点，非空为置灰原因。
     */
    @TableField(exist = false)
    private Boolean canCheckIn;

    /** 是否显示「签退」按钮（同上，配合 checkOutHint 使用） */
    @TableField(exist = false)
    private Boolean canCheckOut;

    /**
     * 签到按钮不可点击时的原因（非表字段）。
     * null = 此刻可以签到；非空 = 置灰并作为 tooltip 提示，如「12:45 起可签到」。
     */
    @TableField(exist = false)
    private String checkInHint;

    /** 签退按钮不可点击时的原因（null = 此刻可以签退） */
    @TableField(exist = false)
    private String checkOutHint;

    /** 移动端按批次分页时的完整设备明细；单条详情不填充。 */
    @TableField(exist = false)
    private java.util.List<Reservation> batchItems;
}
