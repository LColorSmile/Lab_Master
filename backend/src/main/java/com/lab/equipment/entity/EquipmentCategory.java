package com.lab.equipment.entity;

import com.baomidou.mybatisplus.annotation.TableField;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;
import lombok.EqualsAndHashCode;

/**
 * 设备分类表
 */
@Data
@EqualsAndHashCode(callSuper = true)
@TableName("equipment_category")
public class EquipmentCategory extends BaseEntity {

    /** 分类名称（唯一） */
    private String name;

    /** 分类描述 */
    private String description;

    /** 排序权重 */
    private Integer sortOrder;

    /** 该分类下的设备数量（非数据库字段，运行时填充） */
    @TableField(exist = false)
    private Long equipmentCount;
}
