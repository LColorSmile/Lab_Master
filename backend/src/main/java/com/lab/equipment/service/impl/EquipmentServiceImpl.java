package com.lab.equipment.service.impl;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.core.conditions.query.QueryWrapper;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.lab.equipment.common.exception.BusinessException;
import com.lab.equipment.common.util.PermissionUtils;
import com.lab.equipment.entity.Equipment;
import com.lab.equipment.entity.EquipmentCategory;
import com.lab.equipment.entity.Reservation;
import com.lab.equipment.entity.SysUser;
import com.lab.equipment.mapper.EquipmentCategoryMapper;
import com.lab.equipment.mapper.EquipmentMapper;
import com.lab.equipment.mapper.ReservationMapper;
import com.lab.equipment.mapper.SysUserMapper;
import com.lab.equipment.security.CurrentUserHolder;
import com.lab.equipment.service.EquipmentService;
import com.lab.equipment.service.EquipmentUsageService;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.util.StringUtils;

import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.stream.Collectors;

@Slf4j
@Service
@RequiredArgsConstructor
public class EquipmentServiceImpl implements EquipmentService {

    private final EquipmentMapper equipmentMapper;
    private final EquipmentCategoryMapper categoryMapper;
    private final ReservationMapper reservationMapper;
    private final SysUserMapper userMapper;
    private final EquipmentUsageService equipmentUsageService;

    @Override
    public Page<Equipment> page(int page, int size, String name, Long categoryId, String status) {
        LambdaQueryWrapper<Equipment> wrapper = new LambdaQueryWrapper<>();
        if (StringUtils.hasText(name)) {
            wrapper.like(Equipment::getName, name);
        }
        if (categoryId != null) {
            wrapper.eq(Equipment::getCategoryId, categoryId);
        }
        if (StringUtils.hasText(status)) {
            wrapper.eq(Equipment::getStatus, status);
        }
        wrapper.orderByDesc(Equipment::getCreateTime);
        Page<Equipment> result = equipmentMapper.selectPage(new Page<>(page, size), wrapper);

        // 批量填充分类名称和预约统计
        fillCategoryAndStats(result.getRecords());
        return result;
    }

    @Override
    public List<Equipment> listAvailable() {
        List<Equipment> list = equipmentMapper.selectList(new LambdaQueryWrapper<Equipment>()
                .ne(Equipment::getStatus, "DISABLED")
                .orderByAsc(Equipment::getName));
        fillCategoryAndStats(list);
        return list;
    }

    @Override
    public Equipment getById(Long id) {
        Equipment equipment = equipmentMapper.selectById(id);
        if (equipment == null) {
            throw BusinessException.notFound("设备不存在");
        }

        // 填充分类名称
        if (equipment.getCategoryId() != null) {
            EquipmentCategory cat = categoryMapper.selectById(equipment.getCategoryId());
            if (cat != null) equipment.setCategoryName(cat.getName());
        }

        // 计算预约统计
        equipmentUsageService.fill(List.of(equipment));

        // 非管理员只返回自己的预约，避免通过设备详情绕过预约详情的权限校验。
        Long currentUserId = CurrentUserHolder.getCurrentUserId();
        LambdaQueryWrapper<Reservation> recentQuery = new LambdaQueryWrapper<Reservation>()
                .eq(Reservation::getEquipmentId, id)
                .eq(!PermissionUtils.isAdmin(), Reservation::getUserId, currentUserId)
                .orderByDesc(Reservation::getStartTime)
                .last("LIMIT 5");
        List<Reservation> recent = currentUserId == null ? List.of() : reservationMapper.selectList(recentQuery);
        // 填充预约人名称
        fillUserNames(recent);
        equipment.setRecentReservations(recent);

        return equipment;
    }

    @Override
    @Transactional
    public Equipment create(Equipment equipment) {
        validateModel(equipment.getModel());
        // 型号在表单中可选；数据库 NOT NULL 列使用空字符串表示未填写。
        if (equipment.getModel() == null) {
            equipment.setModel("");
        }
        equipmentMapper.insert(equipment);
        // 新建设备后，同名称所有行的 sibling_count 同步 +1
        refreshSiblingCount(equipment.getName());
        log.info("新增设备: id={}, name={}", equipment.getId(), equipment.getName());
        return equipment;
    }

    @Override
    @Transactional
    public Equipment update(Long id, Equipment equipment) {
        Equipment exist = getByIdRaw(id);
        validateModel(equipment.getModel());
        // 更新时保留 null，让 MyBatis-Plus 跳过此字段；空字符串则明确清空型号。
        equipment.setId(id);
        equipmentMapper.updateById(equipment);
        // 如果改了名称，需要刷新旧名称和新名称两边的 sibling_count
        String oldName = exist.getName();
        String newName = equipment.getName();
        if (oldName != null && !oldName.equals(newName)) {
            refreshSiblingCount(oldName);
            refreshSiblingCount(newName);
        }
        return equipmentMapper.selectById(id);
    }

    @Override
    @Transactional
    public void delete(Long id) {
        Equipment exist = getByIdRaw(id);
        String name = exist.getName();
        equipmentMapper.deleteById(id);
        // 删除设备后，同名称剩余行的 sibling_count 同步 -1
        refreshSiblingCount(name);
        log.info("删除设备: id={}", id);
    }

    private void validateModel(String model) {
        if (model != null && model.length() > 100) {
            throw BusinessException.paramError("设备型号不能超过100个字符");
        }
    }

    /**
     * 重新计算指定名称设备的 sibling_count
     * 所有同名称设备的 sibling_count = 实际 count(*)
     */
    private void refreshSiblingCount(String name) {
        if (name == null || name.isEmpty()) return;
        Long total = equipmentMapper.selectCount(new LambdaQueryWrapper<Equipment>()
                .eq(Equipment::getName, name));
        Equipment update = new Equipment();
        update.setSiblingCount(total.intValue());
        equipmentMapper.update(update, new LambdaQueryWrapper<Equipment>()
                .eq(Equipment::getName, name));
    }

    // ========== 分类 ==========

    @Override
    public List<EquipmentCategory> listCategories() {
        List<EquipmentCategory> list = categoryMapper.selectList(new LambdaQueryWrapper<EquipmentCategory>()
                .orderByAsc(EquipmentCategory::getSortOrder));
        // 一次汇总所有分类，避免每个分类再发一次查询。
        Map<Long, Long> counts = new HashMap<>();
        equipmentMapper.selectMaps(new QueryWrapper<Equipment>()
                .select("category_id", "COUNT(*) AS equipment_count")
                .groupBy("category_id")).forEach(row -> {
                    if (row.get("category_id") instanceof Number categoryId) {
                        counts.put(categoryId.longValue(), ((Number) row.get("equipment_count")).longValue());
                    }
                });
        for (EquipmentCategory cat : list) {
            cat.setEquipmentCount(counts.getOrDefault(cat.getId(), 0L));
        }
        return list;
    }

    @Override
    @Transactional
    public EquipmentCategory createCategory(EquipmentCategory category) {
        categoryMapper.insert(category);
        return category;
    }

    @Override
    @Transactional
    public EquipmentCategory updateCategory(Long id, EquipmentCategory category) {
        category.setId(id);
        categoryMapper.updateById(category);
        return categoryMapper.selectById(id);
    }

    @Override
    @Transactional
    public void deleteCategory(Long id) {
        // 检查是否有设备关联
        Long count = equipmentMapper.selectCount(new LambdaQueryWrapper<Equipment>()
                .eq(Equipment::getCategoryId, id));
        if (count > 0) {
            throw BusinessException.conflict("该分类下还有设备，无法删除");
        }
        categoryMapper.deleteById(id);
    }

    // ========== 私有工具 ==========

    private Equipment getByIdRaw(Long id) {
        Equipment e = equipmentMapper.selectById(id);
        if (e == null) throw BusinessException.notFound("设备不存在");
        return e;
    }

    /**
     * 批量填充：分类名称 + 预约次数 + 累计使用时长
     */
    private void fillCategoryAndStats(List<Equipment> equipments) {
        if (equipments == null || equipments.isEmpty()) return;

        // 1. 分类名称
        Set<Long> catIds = equipments.stream()
                .map(Equipment::getCategoryId).filter(id -> id != null).collect(Collectors.toSet());
        Map<Long, String> catNameMap = catIds.isEmpty() ? Map.of()
                : categoryMapper.selectBatchIds(catIds).stream()
                        .collect(Collectors.toMap(EquipmentCategory::getId, EquipmentCategory::getName));

        for (Equipment equipment : equipments) {
            equipment.setCategoryName(catNameMap.get(equipment.getCategoryId()));
        }
        equipmentUsageService.fill(equipments);
    }

    /**
     * 为预约列表填充 userName
     */
    private void fillUserNames(List<Reservation> reservations) {
        if (reservations == null || reservations.isEmpty()) return;
        Set<Long> userIds = reservations.stream()
                .map(Reservation::getUserId).filter(id -> id != null).collect(Collectors.toSet());
        Map<Long, String> userNameMap = userIds.isEmpty() ? Map.of()
                : userMapper.selectBatchIds(userIds).stream()
                        .collect(Collectors.toMap(SysUser::getId, u -> u.getNickname() != null ? u.getNickname() : u.getUsername()));
        for (Reservation r : reservations) {
            r.setUserName(userNameMap.get(r.getUserId()));
        }
    }
}
