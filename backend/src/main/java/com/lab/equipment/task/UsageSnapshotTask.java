package com.lab.equipment.task;

import com.lab.equipment.entity.Equipment;
import com.lab.equipment.mapper.EquipmentMapper;
import com.lab.equipment.mapper.ReservationMapper.EquipmentUsage;
import com.lab.equipment.service.EquipmentUsageService;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

import java.time.LocalDate;
import java.util.List;
import java.util.Map;

/**
 * 设备累计使用时长每日快照任务
 * <p>
 * 每天 00:00:00 执行一次，把所有设备的累计使用时长和累计预约次数
 * 从预约记录中重新汇总，存入 equipment.total_usage_hours / total_reservations / usage_snapshot_date。
 */
@Slf4j
@Component
@RequiredArgsConstructor
public class UsageSnapshotTask {

    private final EquipmentMapper equipmentMapper;
    private final EquipmentUsageService equipmentUsageService;

    /**
     * 每天 00:00 执行
     */
    @Scheduled(cron = "0 0 0 * * ?")
    public void refreshUsageSnapshot() {
        LocalDate today = LocalDate.now();

        List<Equipment> equipments = equipmentMapper.selectList(null);
        Map<Long, EquipmentUsage> usage = equipmentUsageService.summarize(
                equipments.stream().map(Equipment::getId).toList());

        int updated = 0;
        for (Equipment eq : equipments) {
            EquipmentUsage stats = usage.get(eq.getId());
            int count = stats == null ? 0 : stats.getReservationCount();
            double roundedHours = stats == null ? 0.0 : stats.getTotalHours();
            // 只有变化了才 UPDATE，减少写放大
            boolean changed =
                    eq.getTotalReservations() == null || eq.getTotalReservations() != count
                    || eq.getTotalUsageHours() == null || Math.abs(eq.getTotalUsageHours() - roundedHours) > 0.01
                    || eq.getUsageSnapshotDate() == null || !eq.getUsageSnapshotDate().equals(today);

            if (changed) {
                Equipment snapshot = new Equipment();
                snapshot.setId(eq.getId());
                snapshot.setTotalReservations(count);
                snapshot.setTotalUsageHours(roundedHours);
                snapshot.setUsageSnapshotDate(today);
                equipmentMapper.updateById(snapshot);
                updated++;
            }
        }

        log.info("设备使用快照生成完成: 更新 {} / {} 台设备, 日期 {}", updated, equipments.size(), today);
    }
}
