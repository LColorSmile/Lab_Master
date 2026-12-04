package com.lab.equipment.entity;

import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;

import java.time.LocalDateTime;

/**
 * 预约规则配置表（单例，固定 id=1）
 */
@Data
@TableName("reservation_rules")
public class ReservationRules {

    @TableId
    private Integer id;

    /** 每用户每天最多预约数 */
    private Integer maxDailyPerUser;

    /** 单次预约最长时长（小时） */
    private Integer maxDurationHours;

    /** 最早可提前多少天预约 */
    private Integer maxDaysInAdvance;

    /** 距离开始不足 N 小时不能取消 */
    private Integer minCancelHours;

    /** 是否开启自动审批 */
    private Integer enableAutoApprove;

    /** 自动审核时长阈值（小时）：单次预约时长不超过该值才自动通过；<=0 表示不限时长 */
    private Integer autoApproveMaxDuration;

    /** 是否允许批量预约 */
    private Integer enableBatch;

    /** 单次批量预约最少条数 */
    private Integer minBatchItems;

    /** 单次批量预约上限 */
    private Integer maxBatchItems;

    /** 是否启用 AI 润色 */
    private Integer enablePurposePolish;

    private LocalDateTime updateTime;

    /** 最后修改人 */
    private Long updateBy;
}
