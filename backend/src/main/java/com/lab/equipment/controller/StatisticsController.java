package com.lab.equipment.controller;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.core.conditions.query.QueryWrapper;
import com.lab.equipment.common.result.Result;
import com.lab.equipment.entity.Equipment;
import com.lab.equipment.entity.Reservation;
import com.lab.equipment.entity.Repair;
import com.lab.equipment.mapper.EquipmentMapper;
import com.lab.equipment.mapper.ReservationMapper;
import com.lab.equipment.mapper.RepairMapper;
import com.lab.equipment.security.CurrentUserHolder;
import lombok.RequiredArgsConstructor;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.LocalTime;
import java.util.*;

/**
 * 数据统计控制器
 */
@RestController
@RequestMapping("/api/statistics")
@RequiredArgsConstructor
public class StatisticsController {

    private final EquipmentMapper equipmentMapper;
    private final ReservationMapper reservationMapper;
    private final RepairMapper repairMapper;

    /**
     * Dashboard 概览
     * GET /api/statistics/overview
     * 学生/教师角色只能看到自己的数据
     */
    @GetMapping("/overview")
    public Result<Map<String, Object>> overview() {
        Map<String, Object> result = new HashMap<>();
        String role = CurrentUserHolder.getCurrentUserRole();
        Long userId = CurrentUserHolder.getCurrentUserId();
        boolean isAdmin = "ADMIN".equals(role) || "SYS_ADMIN".equals(role);

        // 设备总数（所有人都能看到）
        Long totalEquipment = equipmentMapper.selectCount(null);
        result.put("totalEquipment", totalEquipment);

        // 故障设备数
        Long faultEquipment = equipmentMapper.selectCount(new LambdaQueryWrapper<Equipment>()
                .eq(Equipment::getStatus, "FAULT"));
        result.put("faultEquipment", faultEquipment);

        LocalDateTime todayStart = LocalDate.now().atStartOfDay();
        LocalDateTime todayEnd = LocalDate.now().atTime(LocalTime.MAX);

        if (isAdmin) {
            // 管理员：看全部
            Long todayReservations = reservationMapper.selectCount(new LambdaQueryWrapper<Reservation>()
                    .ge(Reservation::getCreateTime, todayStart)
                    .le(Reservation::getCreateTime, todayEnd));
            result.put("todayReservations", todayReservations);

            Long pendingReservations = reservationMapper.selectCount(new LambdaQueryWrapper<Reservation>()
                    .eq(Reservation::getStatus, "PENDING"));
            result.put("pendingReservations", pendingReservations);

            Long openRepairs = repairMapper.selectCount(new LambdaQueryWrapper<Repair>()
                    .in(Repair::getStatus, "PENDING", "PROCESSING"));
            result.put("openRepairs", openRepairs);

            LocalDateTime monthStart = LocalDate.now().withDayOfMonth(1).atStartOfDay();
            Long monthRepairs = repairMapper.selectCount(new LambdaQueryWrapper<Repair>()
                    .ge(Repair::getCreateTime, monthStart));
            result.put("repairMonth", monthRepairs);
        } else {
            // 学生/教师：只看自己的
            Long todayReservations = reservationMapper.selectCount(new LambdaQueryWrapper<Reservation>()
                    .eq(Reservation::getUserId, userId)
                    .ge(Reservation::getCreateTime, todayStart)
                    .le(Reservation::getCreateTime, todayEnd));
            result.put("todayReservations", todayReservations);

            // 非管理员不应该看到"待审批预约"这种管理员专属指标，改成自己的待处理状态数量
            Long myPendingReservations = reservationMapper.selectCount(new LambdaQueryWrapper<Reservation>()
                    .eq(Reservation::getUserId, userId)
                    .in(Reservation::getStatus, "PENDING", "RESCHEDULE_PENDING"));
            result.put("pendingReservations", myPendingReservations);

            Long myOpenRepairs = repairMapper.selectCount(new LambdaQueryWrapper<Repair>()
                    .eq(Repair::getReporterId, userId)
                    .in(Repair::getStatus, "PENDING", "PROCESSING"));
            result.put("openRepairs", myOpenRepairs);
        }

        return Result.success(result);
    }

    /**
     * 预约趋势（近 N 天）
     * GET /api/statistics/reservation-trend?days=30
     */
    /** 全站趋势类统计：管理员与教师可见，与学生看到的「仅本人」概览区分开 */
    @GetMapping("/reservation-trend")
    @PreAuthorize("hasAnyRole('ADMIN', 'SYS_ADMIN', 'TEACHER')")
    public Result<List<Map<String, Object>>> reservationTrend(
            @RequestParam(defaultValue = "30") int days) {
        LocalDateTime start = LocalDate.now().minusDays(days).atStartOfDay();
        List<Reservation> reservations = reservationMapper.selectList(new LambdaQueryWrapper<Reservation>()
                .ge(Reservation::getCreateTime, start)
                .orderByAsc(Reservation::getCreateTime));

        // 按日期分组统计
        Map<LocalDate, Long> dailyCount = new LinkedHashMap<>();
        for (int i = days - 1; i >= 0; i--) {
            dailyCount.put(LocalDate.now().minusDays(i), 0L);
        }
        for (Reservation r : reservations) {
            LocalDate date = r.getCreateTime().toLocalDate();
            dailyCount.merge(date, 1L, Long::sum);
        }

        List<Map<String, Object>> result = new ArrayList<>();
        dailyCount.forEach((date, count) -> {
            Map<String, Object> item = new HashMap<>();
            item.put("date", date.toString());
            item.put("count", count);
            result.add(item);
        });
        return Result.success(result);
    }

    /**
     * 报修趋势（近 N 天）
     */
    @GetMapping("/repair-trend")
    @PreAuthorize("hasAnyRole('ADMIN', 'SYS_ADMIN', 'TEACHER')")
    public Result<List<Map<String, Object>>> repairTrend(
            @RequestParam(defaultValue = "30") int days) {
        LocalDateTime start = LocalDate.now().minusDays(days).atStartOfDay();
        List<Repair> repairs = repairMapper.selectList(new LambdaQueryWrapper<Repair>()
                .ge(Repair::getCreateTime, start)
                .orderByAsc(Repair::getCreateTime));

        Map<LocalDate, Long> dailyCount = new LinkedHashMap<>();
        for (int i = days - 1; i >= 0; i--) {
            dailyCount.put(LocalDate.now().minusDays(i), 0L);
        }
        for (Repair r : repairs) {
            LocalDate date = r.getCreateTime().toLocalDate();
            dailyCount.merge(date, 1L, Long::sum);
        }

        List<Map<String, Object>> result = new ArrayList<>();
        dailyCount.forEach((date, count) -> {
            Map<String, Object> item = new HashMap<>();
            item.put("date", date.toString());
            item.put("count", count);
            result.add(item);
        });
        return Result.success(result);
    }

    /**
     * 设备分类占比
     */
    @GetMapping("/equipment-category")
    @PreAuthorize("hasAnyRole('ADMIN', 'SYS_ADMIN', 'TEACHER')")
    public Result<List<Map<String, Object>>> equipmentCategory() {
        // 简单统计各状态设备数量
        List<Map<String, Object>> result = new ArrayList<>();
        String[] statuses = {"IDLE", "WORKING", "FAULT", "DISABLED"};
        String[] labels = {"闲置", "在用", "故障", "停用"};
        for (int i = 0; i < statuses.length; i++) {
            Map<String, Object> item = new HashMap<>();
            item.put("name", labels[i]);
            item.put("value", equipmentMapper.selectCount(new LambdaQueryWrapper<Equipment>()
                    .eq(Equipment::getStatus, statuses[i])));
            result.add(item);
        }
        return Result.success(result);
    }

    /**
     * 高频预约设备 Top10
     * GET /api/statistics/top-equipment
     * 只统计 APPROVED 状态的预约
     */
    @GetMapping("/top-equipment")
    @PreAuthorize("hasAnyRole('ADMIN', 'SYS_ADMIN', 'TEACHER')")
    public Result<List<Map<String, Object>>> topEquipment(
            @RequestParam(defaultValue = "30") int days) {
        LocalDateTime start = LocalDate.now().minusDays(days).atStartOfDay();

        QueryWrapper<Reservation> qw = new QueryWrapper<>();
        qw.select("equipment_id", "COUNT(*) AS cnt")
          .eq("status", "APPROVED")
          .ge("create_time", start)
          .groupBy("equipment_id")
          .orderByDesc("cnt")
          .last("LIMIT 10");
        List<Map<String, Object>> rows = reservationMapper.selectMaps(qw);

        // 补充设备名称
        List<Long> ids = rows.stream()
                .map(m -> ((Number) m.get("equipment_id")).longValue())
                .toList();
        Map<Long, String> nameMap = new HashMap<>();
        if (!ids.isEmpty()) {
            equipmentMapper.selectBatchIds(ids).forEach(e -> nameMap.put(e.getId(), e.getName()));
        }

        List<Map<String, Object>> result = new ArrayList<>();
        for (Map<String, Object> row : rows) {
            Map<String, Object> item = new HashMap<>();
            Long id = ((Number) row.get("equipment_id")).longValue();
            item.put("id", id);
            item.put("name", nameMap.getOrDefault(id, "未知设备"));
            item.put("count", ((Number) row.get("cnt")).intValue());
            result.add(item);
        }
        return Result.success(result);
    }

    /**
     * 报修状态分布
     */
    @GetMapping("/repair-status")
    @PreAuthorize("hasAnyRole('ADMIN', 'SYS_ADMIN', 'TEACHER')")
    public Result<List<Map<String, Object>>> repairStatus() {
        List<Map<String, Object>> result = new ArrayList<>();
        String[] statuses = {"PENDING", "PROCESSING", "DONE", "CLOSED"};
        String[] labels = {"待处理", "维修中", "已完成", "已关闭"};
        for (int i = 0; i < statuses.length; i++) {
            Map<String, Object> item = new HashMap<>();
            item.put("name", labels[i]);
            item.put("value", repairMapper.selectCount(new LambdaQueryWrapper<Repair>()
                    .eq(Repair::getStatus, statuses[i])));
            result.add(item);
        }
        return Result.success(result);
    }
}
