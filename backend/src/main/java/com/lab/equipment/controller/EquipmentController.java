package com.lab.equipment.controller;

import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.lab.equipment.common.result.Result;
import com.lab.equipment.entity.Equipment;
import com.lab.equipment.entity.EquipmentCategory;
import com.lab.equipment.service.EquipmentService;
import lombok.RequiredArgsConstructor;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;

import java.util.List;

/**
 * 设备管理控制器
 */
@RestController
@RequestMapping("/api")
@RequiredArgsConstructor
public class EquipmentController {

    private final EquipmentService equipmentService;

    // ========== 设备 ==========

    /** 分页查询设备 */
    @GetMapping("/equipment")
    public Result<Page<Equipment>> page(
            @RequestParam(defaultValue = "1") int page,
            @RequestParam(defaultValue = "10") int size,
            @RequestParam(required = false) String name,
            @RequestParam(required = false) Long categoryId,
            @RequestParam(required = false) String status) {
        return Result.success(equipmentService.page(page, size, name, categoryId, status));
    }

    /** 获取全部可用设备（下拉选择用） */
    @GetMapping("/equipment/all")
    public Result<List<Equipment>> listAll() {
        return Result.success(equipmentService.listAvailable());
    }

    /** 设备详情 */
    @GetMapping("/equipment/{id}")
    public Result<Equipment> detail(@PathVariable Long id) {
        return Result.success(equipmentService.getById(id));
    }

    /** 新增设备 - 仅管理员 */
    @PostMapping("/equipment")
    @PreAuthorize("hasAnyRole('ADMIN', 'SYS_ADMIN')")
    public Result<Equipment> create(@RequestBody Equipment equipment) {
        return Result.success("新增成功", equipmentService.create(equipment));
    }

    /** 更新设备 */
    @PutMapping("/equipment/{id}")
    @PreAuthorize("hasAnyRole('ADMIN', 'SYS_ADMIN')")
    public Result<Equipment> update(@PathVariable Long id, @RequestBody Equipment equipment) {
        return Result.success("更新成功", equipmentService.update(id, equipment));
    }

    /** 删除设备 */
    @DeleteMapping("/equipment/{id}")
    @PreAuthorize("hasAnyRole('ADMIN', 'SYS_ADMIN')")
    public Result<Void> delete(@PathVariable Long id) {
        equipmentService.delete(id);
        return Result.success("删除成功", null);
    }

    // ========== 分类 ==========

    /** 全部分类 */
    @GetMapping("/equipment/categories")
    public Result<List<EquipmentCategory>> listCategories() {
        return Result.success(equipmentService.listCategories());
    }

    /** 新增分类 */
    @PostMapping("/equipment/categories")
    @PreAuthorize("hasAnyRole('ADMIN', 'SYS_ADMIN')")
    public Result<EquipmentCategory> createCategory(@RequestBody EquipmentCategory category) {
        return Result.success("新增成功", equipmentService.createCategory(category));
    }

    /** 更新分类 */
    @PutMapping("/equipment/categories/{id}")
    @PreAuthorize("hasAnyRole('ADMIN', 'SYS_ADMIN')")
    public Result<EquipmentCategory> updateCategory(@PathVariable Long id, @RequestBody EquipmentCategory category) {
        return Result.success("更新成功", equipmentService.updateCategory(id, category));
    }

    /** 删除分类 */
    @DeleteMapping("/equipment/categories/{id}")
    @PreAuthorize("hasAnyRole('ADMIN', 'SYS_ADMIN')")
    public Result<Void> deleteCategory(@PathVariable Long id) {
        equipmentService.deleteCategory(id);
        return Result.success("删除成功", null);
    }
}
