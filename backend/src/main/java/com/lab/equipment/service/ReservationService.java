package com.lab.equipment.service;

import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.lab.equipment.entity.Reservation;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Map;


public interface ReservationService {

    /** 分页查询（管理员看全部，用户看自己） */
    Page<Reservation> page(int page, int size, String status, Long userId, Long equipmentId);

    /** 我的预约 */
    Page<Reservation> myReservations(int page, int size, String status);

    /**
     * 过期扫描：时段已结束但仍未审批（PENDING / RESCHEDULE_PENDING）的预约置为 EXPIRED。
     * 由 {@code ViolationScanTask} 定时调用，返回本次处理条数。
     */
    int expireOverdueReservations();

    /** 我的「预约通过」通知列表（用户登录后弹窗提醒用） */
    List<Reservation> myApprovedNotices();

    /** 日历视图 - 按设备和时间范围查询 */
    List<Reservation> calendar(Long equipmentId, LocalDateTime start, LocalDateTime end);

    /** 设备时间冲突检测 */
    boolean checkConflict(Long equipmentId, LocalDateTime start, LocalDateTime end, Long excludeId);

    /** 创建预约 */
    Reservation create(Reservation reservation);

    /** 批量创建预约（同一批次） */
    List<Reservation> batchCreate(List<Reservation> reservations, String batchTitle);

    /** 预约详情 */
    Reservation getById(Long id);

    /** 预约详情页面，包含实时履约入口及时间窗口提示。 */
    Reservation getDetail(Long id);

    Page<Reservation> myReservationGroups(int page, int size, String status);
    List<Reservation> getGroup(Long id);
    List<Reservation> checkInGroup(Long id);
    List<Reservation> rescheduleGroup(Long id, LocalDateTime newStart, LocalDateTime newEnd, String reason);

    /** 审批通过/拒绝 */
    Reservation approve(Long id, boolean approved, String remark);

    /** 取消预约 */
    void cancel(Long id);

    /** 改签 */
    Reservation reschedule(Long id, LocalDateTime newStart, LocalDateTime newEnd, String reason);

    /**
     * 履约签到（v3.8）
     * 允许区间：[开始时间 - 提前分钟数, 开始时间 + 迟到容忍分钟数]，规则取自 blacklist_rules。
     * 预约人本人或管理员可操作。
     */
    Reservation checkIn(Long id);

    /**
     * 履约签退（v3.8）
     * 必须先签到；允许提前签退，但不得晚于「结束时间 + 签退窗口分钟数」。
     * 预约人本人或管理员可操作。
     */
    Reservation checkOut(Long id);

    /** AI 智能推荐（关键词匹配 + 真实设备列表） */
    Map<String, Object> aiSuggest(String requirement);
}
