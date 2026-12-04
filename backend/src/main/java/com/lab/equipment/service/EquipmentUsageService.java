package com.lab.equipment.service;

import com.lab.equipment.entity.Equipment;
import com.lab.equipment.mapper.ReservationMapper;
import com.lab.equipment.mapper.ReservationMapper.EquipmentUsage;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;

import java.util.Collection;
import java.util.List;
import java.util.Map;
import java.util.function.Function;
import java.util.stream.Collectors;

/** 统一设备使用统计，由数据库汇总，避免加载历史预约明细。 */
@Service
@RequiredArgsConstructor
public class EquipmentUsageService {
    private final ReservationMapper reservationMapper;

    public Map<Long, EquipmentUsage> summarize(Collection<Long> equipmentIds) {
        if (equipmentIds.isEmpty()) return Map.of();
        return reservationMapper.summarizeEquipmentUsage(equipmentIds).stream()
                .collect(Collectors.toMap(EquipmentUsage::getEquipmentId, Function.identity()));
    }

    public void fill(List<Equipment> equipments) {
        Map<Long, EquipmentUsage> usage = summarize(equipments.stream().map(Equipment::getId).toList());
        for (Equipment equipment : equipments) {
            EquipmentUsage stats = usage.get(equipment.getId());
            equipment.setReservationCount(stats == null ? 0 : stats.getReservationCount());
            equipment.setTotalHours(stats == null ? 0.0 : stats.getTotalHours());
        }
    }
}
