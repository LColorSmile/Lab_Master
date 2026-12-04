package com.lab.equipment.service;

import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.lab.equipment.entity.Equipment;
import com.lab.equipment.entity.EquipmentCategory;

import java.util.List;

public interface EquipmentService {

    /** 分页查询设备 */
    Page<Equipment> page(int page, int size, String name, Long categoryId, String status);

    /** 获取全部非停用设备 */
    List<Equipment> listAvailable();

    /** 获取设备详情 */
    Equipment getById(Long id);

    /** 新增设备 */
    Equipment create(Equipment equipment);

    /** 更新设备 */
    Equipment update(Long id, Equipment equipment);

    /** 删除设备（软删除） */
    void delete(Long id);

    // ========== 分类 ==========

    /** 全部分类 */
    List<EquipmentCategory> listCategories();

    /** 分类 CRUD */
    EquipmentCategory createCategory(EquipmentCategory category);
    EquipmentCategory updateCategory(Long id, EquipmentCategory category);
    void deleteCategory(Long id);
}
