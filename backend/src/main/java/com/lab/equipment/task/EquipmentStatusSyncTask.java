package com.lab.equipment.task;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.lab.equipment.entity.Equipment;
import com.lab.equipment.entity.Reservation;
import com.lab.equipment.mapper.EquipmentMapper;
import com.lab.equipment.mapper.ReservationMapper;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

import java.time.LocalDateTime;
import java.util.*;
import java.util.stream.Collectors;

/**
 * 设备状态自动同步定时任务
 * <p>
 * 规则：
 * - 有 APPROVED 状态的预约正在进行中（now 在 startTime ~ endTime 区间）→ 设备设为 WORKING
 * - 当前没有任何进行中的 APPROVED 预约 → 设备设为 IDLE
 * - FAULT / DISABLED 状态由人工操作，定时任务不覆盖
 */
@Slf4j
@Component
@RequiredArgsConstructor
public class EquipmentStatusSyncTask {

    private final EquipmentMapper equipmentMapper;
    private final ReservationMapper reservationMapper;

    /**
     * 每 3 分钟执行一次（同时补上应用启动后的首次执行）
     */
    @Scheduled(cron = "0 */3 * * * ?")
    public void syncEquipmentStatus() {
        LocalDateTime now = LocalDateTime.now();

        // 1. 找出"当前正在使用中"的设备 id（有 APPROVED 预约，且 now 在 [startTime, endTime) 之间）
        List<Reservation> activeReservations = reservationMapper.selectList(
                new LambdaQueryWrapper<Reservation>()
                        .eq(Reservation::getStatus, "APPROVED")
                        .le(Reservation::getStartTime, now)
                        .gt(Reservation::getEndTime, now)
        );
        Set<Long> workingIds = activeReservations.stream()
                .map(Reservation::getEquipmentId)
                .collect(Collectors.toSet());

        // 2. 查出所有非 FAULT / DISABLED 的设备（定时任务只管理 IDLE / WORKING 之间的切换）
        List<Equipment> managed = equipmentMapper.selectList(
                new LambdaQueryWrapper<Equipment>()
                        .in(Equipment::getStatus, "IDLE", "WORKING")
        );

        int toWorking = 0;
        int toIdle = 0;
        for (Equipment eq : managed) {
            boolean shouldWorking = workingIds.contains(eq.getId());

            if (shouldWorking && !"WORKING".equals(eq.getStatus())) {
                eq.setStatus("WORKING");
                equipmentMapper.updateById(eq);
                toWorking++;
            } else if (!shouldWorking && !"IDLE".equals(eq.getStatus())) {
                eq.setStatus("IDLE");
                equipmentMapper.updateById(eq);
                toIdle++;
            }
        }

        if (toWorking > 0 || toIdle > 0) {
            log.info("设备状态同步: WORKING → IDLE {} 台, IDLE → WORKING {} 台, 进行中预约 {} 条",
                    toIdle, toWorking, activeReservations.size());
        }
    }
}
