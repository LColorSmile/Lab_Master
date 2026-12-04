package com.lab.equipment.task;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.lab.equipment.entity.Blacklist;
import com.lab.equipment.entity.BlacklistRules;
import com.lab.equipment.entity.Reservation;
import com.lab.equipment.mapper.BlacklistMapper;
import com.lab.equipment.mapper.BlacklistRulesMapper;
import com.lab.equipment.mapper.ReservationMapper;
import com.lab.equipment.mapper.SysUserMapper;
import com.lab.equipment.service.ReservationService;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Isolation;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;
import java.util.Set;
import java.util.stream.Collectors;

/**
 * 预约履约违约扫描定时任务（v3.8）
 * <p>
 * 规则（窗口与阈值全部取自 blacklist_rules，不写死在代码里）：
 * - 超时未签到：状态仍为 NOT_STARTED，且 now > 开始时间 + checkin_late_minutes → 判违约
 * - 超时未签退：状态仍为 CHECKED_IN，且 now > 结束时间 + checkout_window_minutes → 判违约
 * - 判违约后按用户合并计数，「未签到」与「未签退」计入同一个计数器
 * - 计数超过 violation_limit（即第 limit+1 次起）且开启自动拉黑 → 写入 blacklist，
 *   期限取 auto_blacklist_days（0 = 永久），created_by 留空表示系统自动
 * <p>
 * 幂等设计：违约记录带 violation_counted 标记，只有「未计入过」的违约才会触发拉黑判定。
 * 因此管理员手动移出黑名单后，必须产生新的违约才会再次被拉黑，不会一解除就立刻重新拉黑。
 * <p>
 * v3.8.5 起顺带承担「审批过期」扫描：时段已过但仍是 PENDING / RESCHEDULE_PENDING 的单子
 * 置为 EXPIRED，否则它们会永久占用设备时段（参与冲突检测与热力图）。
 */
@Slf4j
@Component
@RequiredArgsConstructor
public class ViolationScanTask {

    private final ReservationMapper reservationMapper;
    private final BlacklistRulesMapper blacklistRulesMapper;
    private final BlacklistMapper blacklistMapper;
    private final ReservationService reservationService;
    private final SysUserMapper sysUserMapper;

    /** 每 5 分钟扫描一次 */
    @Scheduled(cron = "0 */5 * * * ?")
    @Transactional(isolation = Isolation.READ_COMMITTED)
    public void scanViolations() {
        scanExpired();
        scanViolationOnly();
    }

    /**
     * 审批过期扫描（v3.8.5）。
     * 独立 try/catch：过期扫描失败不应连带中断违约判定（违约会影响拉黑，影响面更大）。
     */
    private void scanExpired() {
        try {
            reservationService.expireOverdueReservations();
        } catch (Exception e) {
            log.error("过期扫描失败: {}", e.getMessage(), e);
        }
    }

    private void scanViolationOnly() {
        BlacklistRules rules = loadRules();
        LocalDateTime now = LocalDateTime.now();

        // 1. 超时未签到
        List<Reservation> missedCheckIn = reservationMapper.selectList(
                new LambdaQueryWrapper<Reservation>()
                        .eq(Reservation::getStatus, "APPROVED")
                        .eq(Reservation::getFulfillStatus, "NOT_STARTED")
                        .isNull(Reservation::getCheckInTime)
                        .lt(Reservation::getStartTime, now.minusMinutes(rules.getCheckinLateMinutes()))
        );

        // 2. 超时未签退
        List<Reservation> missedCheckOut = reservationMapper.selectList(
                new LambdaQueryWrapper<Reservation>()
                        .eq(Reservation::getStatus, "APPROVED")
                        .eq(Reservation::getFulfillStatus, "CHECKED_IN")
                        .isNull(Reservation::getCheckOutTime)
                        .lt(Reservation::getEndTime, now.minusMinutes(rules.getCheckoutWindowMinutes()))
        );

        List<Reservation> violated = new ArrayList<>(missedCheckIn);
        violated.addAll(missedCheckOut);
        if (violated.isEmpty()) {
            return;
        }

        for (Reservation r : violated) {
            r.setFulfillStatus("VIOLATED");
            r.setViolationCounted(false);
            reservationMapper.updateById(r);
        }
        log.info("违约扫描: 超时未签到 {} 条, 超时未签退 {} 条", missedCheckIn.size(), missedCheckOut.size());

        // 3. 按用户合并计数，触发自动拉黑
        if (!Integer.valueOf(1).equals(rules.getEnableAutoBlacklist())) {
            return;
        }
        Set<Long> userIds = violated.stream().map(Reservation::getUserId).collect(Collectors.toSet());
        for (Long uid : userIds.stream().filter(java.util.Objects::nonNull).sorted().toList()) {
            tryAutoBlacklist(uid, rules, now);
        }
    }

    /** 判定单个用户是否达到自动拉黑条件，是则写入黑名单 */
    private void tryAutoBlacklist(Long userId, BlacklistRules rules, LocalDateTime now) {
        if (userId == null) return;
        // 与管理员工作助手共用用户行锁，防止两条路径同时为同一用户插入生效黑名单。
        if (sysUserMapper.lockUser(userId) == null) return;

        // 只关心「尚未计入过」的违约；已计入过的不再重复触发
        List<Reservation> pending = selectViolations(userId, false, rules, now);
        if (pending.isEmpty()) return;

        long total = selectViolations(userId, null, rules, now).size();
        if (total <= rules.getViolationLimit()) return;

        // 已在黑名单生效期内则跳过，避免重复插入
        if (hasActiveUserBlacklist(userId, now)) return;

        Blacklist blacklist = new Blacklist();
        blacklist.setType("USER");
        blacklist.setUserId(userId);
        blacklist.setReason("累计 " + total + " 次未履行预约（未签到或超时未签退），系统自动列入黑名单");
        blacklist.setExpireTime(rules.getAutoBlacklistDays() != null && rules.getAutoBlacklistDays() > 0
                ? now.plusDays(rules.getAutoBlacklistDays())
                : null);
        blacklist.setCreatedBy(null);   // 留空表示系统自动，前端展示为「系统自动」
        blacklist.setCreateTime(now);
        blacklistMapper.insert(blacklist);

        // 标记这些违约已计入，后续不再重复触发
        for (Reservation r : pending) {
            r.setViolationCounted(true);
            reservationMapper.updateById(r);
        }
        log.info("违约自动拉黑: userId={}, 违约次数={}, 拉黑天数={}",
                userId, total, rules.getAutoBlacklistDays());
    }

    /** 查询某用户的违约记录；counted 为 null 时不限是否已计入 */
    private List<Reservation> selectViolations(Long userId, Boolean counted, BlacklistRules rules, LocalDateTime now) {
        LambdaQueryWrapper<Reservation> wrapper = new LambdaQueryWrapper<Reservation>()
                .eq(Reservation::getUserId, userId)
                .eq(Reservation::getStatus, "APPROVED")
                .eq(Reservation::getFulfillStatus, "VIOLATED");
        if (counted != null) {
            wrapper.eq(Reservation::getViolationCounted, counted ? 1 : 0);
        }
        if (rules.getViolationWindowDays() != null && rules.getViolationWindowDays() > 0) {
            wrapper.ge(Reservation::getEndTime, now.minusDays(rules.getViolationWindowDays()));
        }
        return reservationMapper.selectList(wrapper);
    }

    /** 该用户是否已在生效中的用户黑名单里 */
    private boolean hasActiveUserBlacklist(Long userId, LocalDateTime now) {
        Long count = blacklistMapper.selectCount(new LambdaQueryWrapper<Blacklist>()
                .eq(Blacklist::getType, "USER")
                .eq(Blacklist::getUserId, userId)
                .and(w -> w.isNull(Blacklist::getExpireTime)
                        .or().gt(Blacklist::getExpireTime, now)));
        return count != null && count > 0;
    }

    /** 读取规则，缺失字段用与 DDL 一致的默认值兜底 */
    private BlacklistRules loadRules() {
        BlacklistRules rules = blacklistRulesMapper.selectById(1);
        if (rules == null) {
            rules = new BlacklistRules();
        }
        if (rules.getCheckinLateMinutes() == null) rules.setCheckinLateMinutes(15);
        if (rules.getCheckoutWindowMinutes() == null) rules.setCheckoutWindowMinutes(30);
        if (rules.getViolationLimit() == null) rules.setViolationLimit(3);
        if (rules.getViolationWindowDays() == null) rules.setViolationWindowDays(90);
        if (rules.getEnableAutoBlacklist() == null) rules.setEnableAutoBlacklist(1);
        if (rules.getAutoBlacklistDays() == null) rules.setAutoBlacklistDays(7);
        return rules;
    }
}
