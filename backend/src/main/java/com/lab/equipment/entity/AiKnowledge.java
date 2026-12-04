package com.lab.equipment.entity;

import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;
import lombok.EqualsAndHashCode;

/**
 * AI 本地知识库。
 * 内容由系统管理员维护，供后续 AI 问答和故障诊断检索使用。
 */
@Data
@EqualsAndHashCode(callSuper = true)
@TableName("ai_knowledge")
public class AiKnowledge extends BaseEntity {

    /** EQUIPMENT_OPERATION / TROUBLESHOOTING / SAFETY_RULE / MAINTENANCE / REAGENT_INFO */
    private String category;

    private String title;

    /** 逗号分隔的检索关键词 */
    private String keywords;

    private String content;

    /** 可选：关联具体设备 */
    private Long equipmentId;

    private String sourceName;

    private String sourceUrl;

    /** 1 启用，0 停用 */
    private Integer enabled;
}
