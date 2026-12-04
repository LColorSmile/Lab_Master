package com.lab.equipment.entity;

import com.baomidou.mybatisplus.annotation.TableField;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;
import lombok.EqualsAndHashCode;

import java.time.LocalDateTime;

/**
 * 报修工单表
 */
@Data
@EqualsAndHashCode(callSuper = true)
@TableName("repair")
public class Repair extends BaseEntity {

    /** 工单标题 */
    private String title;

    /** 详细故障描述 */
    private String description;

    /** 故障设备 */
    private Long equipmentId;

    /** 报修人 */
    private Long reporterId;

    /** 处理人 */
    private Long handlerId;

    /** 接单时间（维修员点接单的时刻，status → PROCESSING 时写入） */
    private LocalDateTime acceptTime;

    /** 维修完成时间（status → DONE 时写入） */
    private LocalDateTime completeTime;

    /** 优先级：HIGH / MEDIUM / LOW */
    private String priority;

    /** 状态：PENDING / PROCESSING / DONE / CLOSED */
    private String status;

    /** 故障图片 URL（多图逗号分隔） */
    private String images;

    /** AI 诊断结果 */
    private String aiDiagnosis;

    /** 维修处理结果 */
    private String repairResult;

    /** 用户评分 1~5 */
    private Integer evaluateScore;

    /** 用户评价内容 */
    private String evaluateComment;

    /** 是否已评价 */
    private Integer evaluated;

    // ========== 关联展示字段（非数据库列，Service 层填充） ==========

    /** 故障设备名称 */
    @TableField(exist = false)
    private String equipmentName;

    /** 报修人昵称 */
    @TableField(exist = false)
    private String reporterName;

    /** 处理人昵称 */
    @TableField(exist = false)
    private String handlerName;
}
