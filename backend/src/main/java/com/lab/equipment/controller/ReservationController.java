package com.lab.equipment.controller;

import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.lab.equipment.common.exception.BusinessException;
import com.lab.equipment.common.result.Result;
import com.lab.equipment.entity.Reservation;
import com.lab.equipment.entity.SysUser;
import com.lab.equipment.mapper.SysUserMapper;
import com.lab.equipment.security.CurrentUserHolder;
import com.lab.equipment.service.ReservationService;
import lombok.RequiredArgsConstructor;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Map;

/**
 * 预约管理控制器
 */
@RestController
@RequestMapping("/api/reservations")
@RequiredArgsConstructor
public class ReservationController {

    private final ReservationService reservationService;
    private final SysUserMapper sysUserMapper;
    private final ObjectMapper objectMapper;

    /** 分页查询（管理员看全部） */
    @GetMapping
    public Result<Page<Reservation>> page(
            @RequestParam(defaultValue = "1") int page,
            @RequestParam(defaultValue = "10") int size,
            @RequestParam(required = false) String status,
            @RequestParam(required = false) Long userId,
            @RequestParam(required = false) Long equipmentId) {
        return Result.success(reservationService.page(page, size, status, userId, equipmentId));
    }

    /** 我的预约 */
    @GetMapping("/my/groups")
    public Result<Page<Reservation>> myGroups(
            @RequestParam(defaultValue = "1") int page,
            @RequestParam(defaultValue = "10") int size,
            @RequestParam(required = false) String status) {
        return Result.success(reservationService.myReservationGroups(page,size,status));
    }

    @GetMapping("/{id}/group")
    public Result<List<Reservation>> group(@PathVariable Long id) {
        return Result.success(reservationService.getGroup(id));
    }

    @PostMapping("/{id}/group/check-in")
    public Result<List<Reservation>> groupCheckIn(@PathVariable Long id) {
        return Result.success("本次预约签到完成", reservationService.checkInGroup(id));
    }

    @PostMapping("/{id}/group/reschedule")
    public Result<List<Reservation>> groupReschedule(@PathVariable Long id, @RequestBody Map<String, Object> body) {
        LocalDateTime newStart = parseDateTime(body.get("newStartTime"), "新的开始时间");
        LocalDateTime newEnd = parseDateTime(body.get("newEndTime"), "新的结束时间");
        return Result.success("本次预约改签申请已提交", reservationService.rescheduleGroup(id, newStart, newEnd, (String) body.get("reason")));
    }

    /** 我的预约 */
    @GetMapping("/my")
    public Result<Page<Reservation>> my(
            @RequestParam(defaultValue = "1") int page,
            @RequestParam(defaultValue = "10") int size,
            @RequestParam(required = false) String status) {
        return Result.success(reservationService.myReservations(page, size, status));
    }

    /**
     * 我的预约通过通知
     * 用户登录进入系统后调用，前端据此弹出「预约已通过」提示
     */
    @GetMapping("/my/notices")
    public Result<List<Reservation>> myNotices() {
        return Result.success(reservationService.myApprovedNotices());
    }

    /** 日历视图 */
    @GetMapping("/calendar")
    public Result<List<Reservation>> calendar(
            @RequestParam(required = false) Long equipmentId,
            @RequestParam @DateTimeFormat(pattern = "yyyy-MM-dd HH:mm:ss") LocalDateTime start,
            @RequestParam @DateTimeFormat(pattern = "yyyy-MM-dd HH:mm:ss") LocalDateTime end) {
        return Result.success(reservationService.calendar(equipmentId, start, end));
    }

    /** 冲突检测 */
    @GetMapping("/check-conflict")
    public Result<Map<String, Object>> checkConflict(
            @RequestParam Long equipmentId,
            @RequestParam @DateTimeFormat(pattern = "yyyy-MM-dd HH:mm:ss") LocalDateTime start,
            @RequestParam @DateTimeFormat(pattern = "yyyy-MM-dd HH:mm:ss") LocalDateTime end,
            @RequestParam(required = false) Long excludeId) {
        boolean conflict = reservationService.checkConflict(equipmentId, start, end, excludeId);
        return Result.success(Map.of("conflict", conflict));
    }

    /** 创建预约 */
    @PostMapping
    public Result<Reservation> create(@RequestBody Reservation reservation) {
        Reservation created = reservationService.create(reservation);
        // 命中自动审核规则时直接通过，提示语要跟实际状态一致
        String message = "APPROVED".equals(created.getStatus())
                ? "预约已自动通过"
                : "预约提交成功，等待审批";
        return Result.success(message, created);
    }

    /** 批量创建 */
    @PostMapping("/batch")
    @PreAuthorize("hasAnyRole('ADMIN', 'SYS_ADMIN', 'TEACHER', 'STUDENT')")
    public Result<List<Reservation>> batchCreate(@RequestBody Map<String, Object> body) {
        // 同时兼容前端字段名 reservations 和 items
        Object rawList = body.getOrDefault("reservations", body.get("items"));
        if (rawList == null || !(rawList instanceof List) || ((List<?>) rawList).isEmpty()) {
            return Result.error(400, "批量预约列表不能为空");
        }
        // 用 ObjectMapper 把 List<LinkedHashMap> 转为 List<Reservation>
        List<Reservation> reservations = objectMapper.convertValue(
                rawList, new TypeReference<List<Reservation>>() {});
        String batchTitle = (String) body.get("batchTitle");
        return Result.success("批量预约提交成功", reservationService.batchCreate(reservations, batchTitle));
    }

    /** 预约详情 */
    @GetMapping("/{id}")
    public Result<Reservation> detail(@PathVariable Long id) {
        return Result.success(reservationService.getDetail(id));
    }

    /** 审批 */
    @PostMapping("/{id}/approve")
    @PreAuthorize("hasAnyRole('ADMIN', 'SYS_ADMIN')")
    public Result<Reservation> approve(@PathVariable Long id, @RequestBody Map<String, Object> body) {
        boolean approved = (Boolean) body.get("approved");
        String remark = (String) body.get("remark");
        return Result.success(reservationService.approve(id, approved, remark));
    }

    /** 取消预约 */
    @PostMapping("/{id}/cancel")
    public Result<Void> cancel(@PathVariable Long id) {
        reservationService.cancel(id);
        return Result.success("取消成功", null);
    }

    /**
     * 履约签到（v3.8）
     * 允许区间由 blacklist_rules 决定：开始前 checkin_before_minutes 分钟 ~ 开始后 checkin_late_minutes 分钟。
     * 预约人本人或管理员可操作。
     */
    @PostMapping("/{id}/check-in")
    public Result<Reservation> checkIn(@PathVariable Long id) {
        return Result.success("签到成功", reservationService.checkIn(id));
    }

    /**
     * 履约签退（v3.8）
     * 须在结束时间后 checkout_window_minutes 分钟内完成，逾期由定时任务判定为违约。
     */
    @PostMapping("/{id}/check-out")
    public Result<Reservation> checkOut(@PathVariable Long id) {
        return Result.success("签退成功，本次预约已完成", reservationService.checkOut(id));
    }

    /** 改签 */
    @PostMapping("/{id}/reschedule")
    public Result<Reservation> reschedule(@PathVariable Long id, @RequestBody Map<String, Object> body) {
        LocalDateTime newStart = parseDateTime(body.get("newStartTime"), "新的开始时间");
        LocalDateTime newEnd = parseDateTime(body.get("newEndTime"), "新的结束时间");
        String reason = (String) body.get("reason");
        return Result.success("改签申请已提交", reservationService.reschedule(id, newStart, newEnd, reason));
    }

    /**
     * 兼容解析时间参数。
     * <p>
     * 前端 el-date-picker 配置的 value-format 是 {@code YYYY-MM-DD HH:mm}（空格分隔、无秒），
     * 而 {@code LocalDateTime.parse()} 只认 ISO 的 {@code T} 分隔，直接解析会抛
     * DateTimeParseException → 500，导致界面上改签完全点不动。
     * 这里统一兼容「空格 / T 分隔、秒可选」三种写法。
     */
    private static final java.time.format.DateTimeFormatter FLEXIBLE_TIME =
            java.time.format.DateTimeFormatter.ofPattern("yyyy-MM-dd'T'HH:mm[:ss]");

    private LocalDateTime parseDateTime(Object value, String fieldName) {
        if (value == null || String.valueOf(value).trim().isEmpty()) {
            throw new BusinessException(fieldName + "不能为空");
        }
        try {
            // 统一把空格分隔换成 T，秒数可选：兼容 17:42 与 17:42:30
            return LocalDateTime.parse(String.valueOf(value).trim().replace(" ", "T"), FLEXIBLE_TIME);
        } catch (Exception e) {
            throw new BusinessException(fieldName + "格式不正确，应为 yyyy-MM-dd HH:mm 或 yyyy-MM-dd HH:mm:ss");
        }
    }

    // ========== AI 智能预约 ==========

    /**
     * AI 智能推荐（关键词匹配 + 真实设备列表）
     * POST /api/reservations/ai/suggest
     */
    @PostMapping("/ai/suggest")
    public Result<Map<String, Object>> aiSuggest(@RequestBody Map<String, String> body) {
        Long uid = CurrentUserHolder.getCurrentUserId();
        if (uid != null) {
            SysUser u = sysUserMapper.selectById(uid);
            if (u != null && "DISABLED".equals(u.getStatus())) {
                throw new BusinessException("账号已被禁用，无法使用 AI 智能助手功能");
            }
        }
        String requirement = body.getOrDefault("requirement", "");
        return Result.success(reservationService.aiSuggest(requirement));
    }
}
