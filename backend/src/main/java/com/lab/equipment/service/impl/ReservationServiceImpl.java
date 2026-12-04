package com.lab.equipment.service.impl;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.lab.equipment.common.exception.BusinessException;
import com.lab.equipment.common.util.PermissionUtils;
import com.lab.equipment.entity.Blacklist;
import com.lab.equipment.entity.BlacklistRules;
import com.lab.equipment.entity.Reservation;
import com.lab.equipment.entity.ReservationRules;
import com.lab.equipment.entity.SysUser;
import com.lab.equipment.entity.Equipment;
import com.lab.equipment.mapper.BlacklistMapper;
import com.lab.equipment.mapper.BlacklistRulesMapper;
import com.lab.equipment.mapper.ReservationMapper;
import com.lab.equipment.mapper.ReservationRulesMapper;
import com.lab.equipment.mapper.SysUserMapper;
import com.lab.equipment.mapper.EquipmentMapper;
import com.lab.equipment.security.CurrentUserHolder;
import com.lab.equipment.ai.AiService;
import com.lab.equipment.service.ReservationService;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.annotation.Isolation;
import org.springframework.util.StringUtils;

import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.*;
import java.util.UUID;
import java.util.stream.Collectors;
import java.time.LocalDate;

@Slf4j
@Service
@RequiredArgsConstructor
public class ReservationServiceImpl implements ReservationService {

    private final ReservationMapper reservationMapper;
    private final SysUserMapper sysUserMapper;
    private final AiService aiService;
    private final EquipmentMapper equipmentMapper;
    private final BlacklistMapper blacklistMapper;
    private final ReservationRulesMapper rulesMapper;
    private final BlacklistRulesMapper blacklistRulesMapper;

    /** 计入门禁的状态：只有未结束的预约才占用额度 */
    private static final List<String> ACTIVE_STATUS = List.of("PENDING", "APPROVED", "RESCHEDULE_PENDING");

    // ========== 预约状态（v3.8.5） ==========

    /** 待审批 */
    public static final String STATUS_PENDING = "PENDING";
    /** 已批准 */
    public static final String STATUS_APPROVED = "APPROVED";
    /** 已拒绝 */
    public static final String STATUS_REJECTED = "REJECTED";
    /** 已取消 */
    public static final String STATUS_CANCELLED = "CANCELLED";
    /** 改签待审批 */
    public static final String STATUS_RESCHEDULE_PENDING = "RESCHEDULE_PENDING";
    /**
     * 已过期（系统自动）：时段结束时仍未审批（PENDING）或改签未审（RESCHEDULE_PENDING）。
     * 只有这两种状态会过期——已批准的正常走履约流程（签到/签退），不参与过期判定。
     */
    public static final String STATUS_EXPIRED = "EXPIRED";

    /** 可过期的状态：审批未决、时段已过 */
    private static final List<String> EXPIRABLE_STATUS =
            List.of(STATUS_PENDING, STATUS_RESCHEDULE_PENDING);

    // ========== 履约状态（v3.8） ==========

    /** 待签到 */
    public static final String FULFILL_NOT_STARTED = "NOT_STARTED";
    /** 已签到，待签退 */
    public static final String FULFILL_CHECKED_IN = "CHECKED_IN";
    /** 已完成（已签退） */
    public static final String FULFILL_COMPLETED = "COMPLETED";
    /** 已违约（超时未签到 / 超时未签退） */
    public static final String FULFILL_VIOLATED = "VIOLATED";

    /** 读取预约规则（单例 id=1）；配置为 null 的项表示该规则不生效 */
    private ReservationRules loadRules() {
        return rulesMapper.selectById(1);
    }

    /**
     * 读取黑名单规则（单例 id=1）。
     * 表里没记录、或某个字段为 null 时，用与 DDL 一致的默认值兜底，保证功能始终可用。
     */
    private BlacklistRules loadBlacklistRules() {
        BlacklistRules rules = blacklistRulesMapper.selectById(1);
        if (rules == null) {
            rules = new BlacklistRules();
        }
        if (rules.getCheckinBeforeMinutes() == null) rules.setCheckinBeforeMinutes(15);
        if (rules.getCheckinLateMinutes() == null) rules.setCheckinLateMinutes(15);
        if (rules.getCheckoutWindowMinutes() == null) rules.setCheckoutWindowMinutes(30);
        if (rules.getViolationLimit() == null) rules.setViolationLimit(3);
        if (rules.getViolationWindowDays() == null) rules.setViolationWindowDays(90);
        if (rules.getEnableAutoBlacklist() == null) rules.setEnableAutoBlacklist(1);
        if (rules.getAutoBlacklistDays() == null) rules.setAutoBlacklistDays(7);
        return rules;
    }

    /** 校验单条预约的时长与提前天数限制 */
    private void validateDurationAndAdvance(Reservation r, ReservationRules rules, LocalDateTime now) {
        if (rules == null || r.getStartTime() == null || r.getEndTime() == null) return;

        if (rules.getMaxDurationHours() != null && rules.getMaxDurationHours() > 0) {
            long minutes = java.time.Duration.between(r.getStartTime(), r.getEndTime()).toMinutes();
            if (minutes > rules.getMaxDurationHours() * 60L) {
                throw new BusinessException("单次预约时长不能超过 " + rules.getMaxDurationHours() + " 小时");
            }
        }
        if (rules.getMaxDaysInAdvance() != null && rules.getMaxDaysInAdvance() > 0) {
            LocalDateTime latest = now.plusDays(rules.getMaxDaysInAdvance());
            if (r.getStartTime().isAfter(latest)) {
                throw new BusinessException("最多只能提前 " + rules.getMaxDaysInAdvance() + " 天预约");
            }
        }
    }

    /** 统计某用户在指定日期已有的有效预约数 */
    private long countUserReservationsOnDate(Long userId, LocalDate date) {
        LocalDateTime dayStart = date.atStartOfDay();
        LocalDateTime dayEnd = dayStart.plusDays(1);
        Long count = reservationMapper.selectCount(new LambdaQueryWrapper<Reservation>()
                .eq(Reservation::getUserId, userId)
                .ge(Reservation::getStartTime, dayStart)
                .lt(Reservation::getStartTime, dayEnd)
                .in(Reservation::getStatus, ACTIVE_STATUS));
        return count == null ? 0L : count;
    }

    /**
     * 该条预约是否满足自动审批条件。
     * 两个条件需同时成立：
     *   1）规则里的「自动审核开关」已开启；
     *   2）本次预约时长不超过「自动审核阈值」（小时）。阈值为 null 或 <=0 时表示不限时长。
     * 任一条不满足则转人工审批（PENDING）。
     */
    private boolean isAutoApprove(ReservationRules rules, Reservation r) {
        if (rules == null || !Integer.valueOf(1).equals(rules.getEnableAutoApprove())) {
            return false;
        }
        Integer threshold = rules.getAutoApproveMaxDuration();
        if (threshold == null || threshold <= 0) {
            return true; // 未设置阈值 → 不限制时长
        }
        if (r.getStartTime() == null || r.getEndTime() == null) {
            return false;
        }
        long minutes = java.time.Duration.between(r.getStartTime(), r.getEndTime()).toMinutes();
        return minutes <= threshold * 60L;
    }

    /** 用户额度与设备时段在同一事务中串行检查；批量按 ID 排序，避免交叉锁定。 */
    private void lockBookingResources(Long userId, Collection<Long> equipmentIds) {
        if (userId == null || sysUserMapper.lockUser(userId) == null) {
            throw BusinessException.notFound("预约用户不存在");
        }
        if (equipmentIds == null || equipmentIds.isEmpty() || equipmentIds.stream().anyMatch(Objects::isNull)) {
            throw new BusinessException("请选择预约设备");
        }
        for (Long equipmentId : new TreeSet<>(equipmentIds)) {
            if (equipmentMapper.lockEquipment(equipmentId) == null) {
                throw BusinessException.notFound("预约设备不存在");
            }
            // 加锁后读取当前状态；单条、批量和改签共用，与前端可选状态保持一致。
            Equipment equipment = equipmentMapper.selectById(equipmentId);
            if (equipment == null) {
                throw BusinessException.notFound("预约设备不存在");
            }
            if (!"IDLE".equals(equipment.getStatus()) && !"WORKING".equals(equipment.getStatus())) {
                throw BusinessException.badRequest("设备 [" + equipmentId + "] 当前不可预约，请选择正常设备");
            }
        }
    }

    private void validateTimeRange(LocalDateTime start, LocalDateTime end, LocalDateTime now) {
        if (start == null || end == null) throw new BusinessException("预约开始和结束时间不能为空");
        if (start.isBefore(now)) throw new BusinessException("预约开始时间不能早于当前时间");
        if (!end.isAfter(start)) throw new BusinessException("预约结束时间必须晚于开始时间");
    }

    @Override
    public Page<Reservation> page(int page, int size, String status, Long userId, Long equipmentId) {
        LambdaQueryWrapper<Reservation> wrapper = new LambdaQueryWrapper<>();
        if (StringUtils.hasText(status)) {
            wrapper.eq(Reservation::getStatus, status);
        }
        if (equipmentId != null) {
            wrapper.eq(Reservation::getEquipmentId, equipmentId);
        }
        // 角色隔离：非管理员强制只看自己的预约
        if (!isAdmin()) {
            wrapper.eq(Reservation::getUserId, CurrentUserHolder.getCurrentUserId());
        } else if (userId != null) {
            wrapper.eq(Reservation::getUserId, userId);
        }
        wrapper.orderByDesc(Reservation::getCreateTime);
        Page<Reservation> result = reservationMapper.selectPage(new Page<>(page, size), wrapper);
        fillNames(result.getRecords());
        fillFulfillment(result.getRecords());
        return result;
    }

    @Override
    public Page<Reservation> myReservations(int page, int size, String status) {
        Long userId = CurrentUserHolder.getCurrentUserId();
        return this.page(page, size, status, userId, null);
    }

    /**
     * 过期扫描（v3.8.5）：时段已结束但仍未审批（PENDING）或改签未审（RESCHEDULE_PENDING）的预约，
     * 置为 EXPIRED 并写 remark 说明。
     * <p>
     * 为什么必须做：这些单子挂在「待审批」会一直参与 {@link #checkConflict} 与日历热力图，
     * 等于永久占用设备时段，而管理员再审批它们也没有任何意义（时段已过）。
     * 置为终态后它们自动退出冲突检测与门禁统计。
     * <p>
     * 注意：已批准（APPROVED）的预约**不参与**过期，它们由履约流程（签到/签退）兜底，
     * 超时未签到由 {@code ViolationScanTask} 判违约，两条路径互不重叠。
     *
     * @return 本次置为过期的条数
     */
    @Override
    @Transactional
    public int expireOverdueReservations() {
        LocalDateTime now = LocalDateTime.now();
        List<Reservation> overdue = reservationMapper.selectList(
                new LambdaQueryWrapper<Reservation>()
                        .in(Reservation::getStatus, EXPIRABLE_STATUS)
                        .lt(Reservation::getEndTime, now));
        if (overdue.isEmpty()) {
            return 0;
        }
        for (Reservation r : overdue) {
            r.setStatus(STATUS_EXPIRED);
            // 不覆盖管理员已填写的审批意见，仅在没有备注时补一句系统说明
            if (r.getRemark() == null || r.getRemark().isBlank()) {
                r.setRemark("预约时段已结束仍未审批，系统自动置为已过期");
            }
            reservationMapper.updateById(r);
        }
        log.info("过期扫描: 时段已过未审批 {} 条 → EXPIRED", overdue.size());
        return overdue.size();
    }

    /**
     * 我的「预约通过」通知列表 —— 供用户登录后弹窗提醒
     * 只返回当前用户自己的、状态为已通过、审批时间在最近 30 天内的预约，按审批时间倒序。
     * 哪些已经弹过窗由前端记录（localStorage），后端保持无状态。
     */
    @Override
    public List<Reservation> myApprovedNotices() {
        Long userId = CurrentUserHolder.getCurrentUserId();
        if (userId == null) {
            return List.of();
        }
        LambdaQueryWrapper<Reservation> wrapper = new LambdaQueryWrapper<>();
        wrapper.eq(Reservation::getUserId, userId)
                .eq(Reservation::getStatus, "APPROVED")
                .isNotNull(Reservation::getApprovedTime)
                .ge(Reservation::getApprovedTime, LocalDateTime.now().minusDays(30))
                .orderByDesc(Reservation::getApprovedTime)
                .last("LIMIT 10");
        List<Reservation> list = reservationMapper.selectList(wrapper);
        fillNames(list);
        return list;
    }

    @Override
    public List<Reservation> calendar(Long equipmentId, LocalDateTime start, LocalDateTime end) {
        LambdaQueryWrapper<Reservation> wrapper = new LambdaQueryWrapper<>();
        if (equipmentId != null) {
            wrapper.eq(Reservation::getEquipmentId, equipmentId);
        }
        wrapper.in(Reservation::getStatus, "PENDING", "APPROVED", "RESCHEDULE_PENDING");
        wrapper.ge(Reservation::getStartTime, start);
        wrapper.le(Reservation::getEndTime, end);
        wrapper.orderByAsc(Reservation::getStartTime);
        List<Reservation> list = reservationMapper.selectList(wrapper).stream()
                .map(reservation -> {
                    if (PermissionUtils.isOwnerOrAdmin(reservation.getUserId())) return reservation;
                    // 仅公开预约所需的占用信息；使用新对象，避免以后新增字段时遗漏脱敏。
                    Reservation occupied = new Reservation();
                    occupied.setEquipmentId(reservation.getEquipmentId());
                    occupied.setStartTime(reservation.getStartTime());
                    occupied.setEndTime(reservation.getEndTime());
                    occupied.setStatus(reservation.getStatus());
                    occupied.setPurpose("时段已占用");
                    return occupied;
                }).toList();
        fillNames(list);
        list.stream().filter(reservation -> reservation.getUserId() == null)
                .forEach(reservation -> reservation.setUserName("其他用户"));
        return list;
    }

    @Override
    public boolean checkConflict(Long equipmentId, LocalDateTime start, LocalDateTime end, Long excludeId) {
        LambdaQueryWrapper<Reservation> wrapper = new LambdaQueryWrapper<>();
        wrapper.eq(Reservation::getEquipmentId, equipmentId);
        wrapper.in(Reservation::getStatus, "PENDING", "APPROVED", "RESCHEDULE_PENDING");
        // 时间段重叠：新开始 < 旧结束 && 新结束 > 旧开始
        wrapper.lt(Reservation::getStartTime, end);
        wrapper.gt(Reservation::getEndTime, start);
        if (excludeId != null) {
            wrapper.ne(Reservation::getId, excludeId);
        }
        return reservationMapper.selectCount(wrapper) > 0;
    }

    /**
     * 检查用户是否可预约：
     * 1) 账号被禁用（用户管理）禁止预约；
     * 2) 在生效中的用户黑名单（blacklist 表 type=USER 且未过期）禁止预约。
     */
    private void checkBlacklist(Long userId) {
        SysUser u = sysUserMapper.selectById(userId);
        if (u != null && "DISABLED".equals(u.getStatus())) {
            throw new BusinessException("您的账号已被管理员禁用，无法进行预约操作，请联系管理员");
        }
        Long banned = blacklistMapper.selectCount(new LambdaQueryWrapper<Blacklist>()
                .eq(Blacklist::getType, "USER")
                .eq(Blacklist::getUserId, userId)
                .and(w -> w.isNull(Blacklist::getExpireTime).or().gt(Blacklist::getExpireTime, LocalDateTime.now())));
        if (banned != null && banned > 0) {
            throw new BusinessException("您已被列入黑名单，无法预约设备，如有疑问请联系系统管理员");
        }
    }

    /** 检查设备是否被拉黑（生效中的 EQUIPMENT 黑名单禁止预约） */
    private void checkEquipmentBlacklist(Long equipmentId) {
        if (equipmentId == null) return;
        Long banned = blacklistMapper.selectCount(new LambdaQueryWrapper<Blacklist>()
                .eq(Blacklist::getType, "EQUIPMENT")
                .eq(Blacklist::getEquipmentId, equipmentId)
                .and(w -> w.isNull(Blacklist::getExpireTime).or().gt(Blacklist::getExpireTime, LocalDateTime.now())));
        if (banned != null && banned > 0) {
            throw new BusinessException("该设备已被列入黑名单，暂停预约，如有疑问请联系系统管理员");
        }
    }

    @Override
    @Transactional(isolation = Isolation.READ_COMMITTED)
    public Reservation create(Reservation reservation) {
        Long userId = CurrentUserHolder.getCurrentUserId();
        lockBookingResources(userId, Collections.singletonList(reservation.getEquipmentId()));
        reservation.setUserId(userId);

        // 0. 黑名单检查：用户被拉黑禁止预约；设备被拉黑禁止预约
        checkBlacklist(userId);
        checkEquipmentBlacklist(reservation.getEquipmentId());

        // 1. 时间合法性校验：开始时间不能早于当前时间
        LocalDateTime now = LocalDateTime.now();
        validateTimeRange(reservation.getStartTime(), reservation.getEndTime(), now);

        // 1.1 预约规则校验：单次时长 / 提前天数 / 每人每天上限
        ReservationRules rules = loadRules();
        validateDurationAndAdvance(reservation, rules, now);
        if (rules != null && rules.getMaxDailyPerUser() != null && rules.getMaxDailyPerUser() > 0
                && reservation.getStartTime() != null) {
            LocalDate date = reservation.getStartTime().toLocalDate();
            long used = countUserReservationsOnDate(userId, date);
            if (used >= rules.getMaxDailyPerUser()) {
                throw new BusinessException("您在 " + date + " 的预约数已达上限（每天最多 "
                        + rules.getMaxDailyPerUser() + " 个）");
            }
        }

        // 2. 冲突检测
        if (checkConflict(reservation.getEquipmentId(), reservation.getStartTime(), reservation.getEndTime(), null)) {
            throw BusinessException.conflict("该时间段设备已被预约，请选择其他时间");
        }

        // 3. 按规则决定是否自动审批（开关开启 且 时长不超过阈值）
        if (isAutoApprove(rules, reservation)) {
            reservation.setStatus("APPROVED");
            reservation.setApprovedBy(userId);
            reservation.setApprovedTime(LocalDateTime.now());
        } else {
            reservation.setStatus("PENDING");
        }
        reservationMapper.insert(reservation);

        log.info("创建预约: id={}, userId={}, equipmentId={}", reservation.getId(), userId, reservation.getEquipmentId());
        return reservation;
    }

    @Override
    @Transactional(isolation = Isolation.READ_COMMITTED)
    public List<Reservation> batchCreate(List<Reservation> reservations, String batchTitle) {
        if (reservations == null || reservations.isEmpty() || reservations.stream().anyMatch(Objects::isNull)) {
            throw new BusinessException("批量预约列表不能为空");
        }
        String batchGroupId = UUID.randomUUID().toString().replace("-", "").substring(0, 16);
        Long userId = CurrentUserHolder.getCurrentUserId();
        lockBookingResources(userId, reservations.stream().map(Reservation::getEquipmentId).toList());

        // 黑名单检查
        checkBlacklist(userId);

        // 预约规则校验：是否允许批量 + 批量条数上下限
        ReservationRules rules = loadRules();
        if (rules != null && Integer.valueOf(0).equals(rules.getEnableBatch())) {
            throw new BusinessException("系统已关闭批量预约功能");
        }
        if (rules != null && rules.getMinBatchItems() != null && rules.getMinBatchItems() > 1
                && reservations.size() < rules.getMinBatchItems()) {
            throw new BusinessException("单次批量预约至少 " + rules.getMinBatchItems() + " 条，当前 "
                    + reservations.size() + " 条");
        }
        if (rules != null && rules.getMaxBatchItems() != null && rules.getMaxBatchItems() > 0
                && reservations.size() > rules.getMaxBatchItems()) {
            throw new BusinessException("单次批量预约最多 " + rules.getMaxBatchItems() + " 条，当前 "
                    + reservations.size() + " 条");
        }

        // 同一批次内的每日占用需要累加，避免一次提交绕过每日上限
        Map<LocalDate, Long> dailyUsed = new HashMap<>();

        for (Reservation r : reservations) {
            r.setUserId(userId);
            r.setBatchGroupId(batchGroupId);
            r.setBatchTitle(batchTitle);

            // 设备黑名单检查
            checkEquipmentBlacklist(r.getEquipmentId());

            // 时间合法性校验
            LocalDateTime now = LocalDateTime.now();
            validateTimeRange(r.getStartTime(), r.getEndTime(), now);

            // 单次时长 / 提前天数
            validateDurationAndAdvance(r, rules, now);

            // 每人每天上限（含本批次内已占用的额度）
            if (rules != null && rules.getMaxDailyPerUser() != null && rules.getMaxDailyPerUser() > 0
                    && r.getStartTime() != null) {
                LocalDate date = r.getStartTime().toLocalDate();
                long used = dailyUsed.computeIfAbsent(date, d -> countUserReservationsOnDate(userId, d));
                if (used >= rules.getMaxDailyPerUser()) {
                    throw new BusinessException("批量预约超出每日上限：您在 " + date + " 最多只能预约 "
                            + rules.getMaxDailyPerUser() + " 个");
                }
                dailyUsed.put(date, used + 1);
            }

            if (checkConflict(r.getEquipmentId(), r.getStartTime(), r.getEndTime(), null)) {
                throw BusinessException.conflict("设备 [" + r.getEquipmentId() + "] 在该时间段已被预约");
            }

            // 逐条判断：开关开启且该条时长不超过阈值才自动通过
            if (isAutoApprove(rules, r)) {
                r.setStatus("APPROVED");
                r.setApprovedBy(userId);
                r.setApprovedTime(LocalDateTime.now());
            } else {
                r.setStatus("PENDING");
            }
            reservationMapper.insert(r);
        }

        log.info("批量预约创建: groupId={}, count={}", batchGroupId, reservations.size());
        return reservations;
    }

    @Override
    public Reservation getById(Long id) {
        Reservation reservation = reservationMapper.selectById(id);
        if (reservation == null) {
            throw BusinessException.notFound("预约不存在");
        }
        PermissionUtils.requireOwnerOrAdmin(reservation.getUserId());
        fillNames(Collections.singletonList(reservation));
        return reservation;
    }

    @Override
    public Reservation getDetail(Long id) {
        Reservation reservation = getById(id);
        fillFulfillment(Collections.singletonList(reservation));
        return reservation;
    }

    @Override
    public Page<Reservation> myReservationGroups(int page, int size, String status) {
        Long user=CurrentUserHolder.getCurrentUserId();
        Page<Reservation> result=reservationMapper.selectMyGroupHeads(new Page<>(Math.max(1,page),Math.min(50,Math.max(1,size))),user,status);
        for(Reservation head:result.getRecords()) {
            List<Reservation> members=groupRecords(head,false);
            fillNames(members); fillFulfillment(members);
            head.setBatchItems(members);
            if(!members.isEmpty())head.setEquipmentName(members.get(0).getEquipmentName());
        }
        return result;
    }

    private List<Reservation> groupRecords(Reservation head,boolean lock) {
        LambdaQueryWrapper<Reservation> query=new LambdaQueryWrapper<Reservation>()
                .eq(Reservation::getUserId,head.getUserId());
        if(StringUtils.hasText(head.getBatchGroupId()))query.eq(Reservation::getBatchGroupId,head.getBatchGroupId());
        else query.eq(Reservation::getId,head.getId());
        query.orderByAsc(Reservation::getId);
        if(lock)query.last("FOR UPDATE");
        return reservationMapper.selectList(query);
    }

    @Override
    public List<Reservation> getGroup(Long id) {
        List<Reservation> members=groupRecords(getById(id),false);
        fillNames(members);fillFulfillment(members);
        return members;
    }

    @Override
    @Transactional(isolation = Isolation.READ_COMMITTED)
    public List<Reservation> checkInGroup(Long id) {
        Reservation head=getById(id); // 先校验归属，不接受客户端传入任意预约 ID 列表。
        List<Reservation> members=groupRecords(head,true);
        if(members.isEmpty())throw BusinessException.notFound("预约不存在");
        BlacklistRules rules=loadBlacklistRules();
        LocalDateTime now=LocalDateTime.now();
        List<Reservation> pending=new ArrayList<>();
        for(Reservation r:members) {
            // 已关闭记录不再需要签到；已签到/完成记录保证重试幂等。
            if(Set.of(STATUS_CANCELLED,STATUS_REJECTED,STATUS_EXPIRED).contains(r.getStatus()))continue;
            if(r.getCheckInTime()!=null || FULFILL_COMPLETED.equals(r.getFulfillStatus()))continue;
            try { validateCheckIn(r,rules,now); }
            catch(BusinessException e) { throw new BusinessException("预约 #"+r.getId()+"："+e.getMessage()+"；本次未新增任何签到"); }
            pending.add(r);
        }
        // 所有设备校验通过后才写入，事务保证任一写入失败时全部回滚。
        for(Reservation r:pending) {
            r.setCheckInTime(now);r.setFulfillStatus(FULFILL_CHECKED_IN);
            if(reservationMapper.updateById(r)!=1)throw new BusinessException("预约状态已变化，请刷新后重试");
        }
        fillNames(members);fillFulfillment(members);
        return members;
    }

    @Override
    @Transactional
    public Reservation approve(Long id, boolean approved, String remark) {
        Reservation reservation = getById(id);

        // 只有待审批或改签待审批的可以审批
        if (!"PENDING".equals(reservation.getStatus()) && !"RESCHEDULE_PENDING".equals(reservation.getStatus())) {
            throw BusinessException.badStatus("当前状态不允许审批");
        }

        // 时段已过则不允许再审批（v3.8.5）：避免管理员给一个已经无法执行的时段盖「通过」，
        // 通过后会立刻被履约流程判违约，等于把审批失误转嫁给预约人。
        if (reservation.getEndTime() != null && reservation.getEndTime().isBefore(LocalDateTime.now())) {
            throw new BusinessException("预约时段已结束，无法再审批，该预约已过期");
        }

        reservation.setStatus(approved ? "APPROVED" : "REJECTED");
        reservation.setRemark(remark);
        reservation.setApprovedBy(CurrentUserHolder.getCurrentUserId());
        reservation.setApprovedTime(LocalDateTime.now());
        reservationMapper.updateById(reservation);

        log.info("审批预约: id={}, approved={}", id, approved);
        return reservation;
    }

    @Override
    @Transactional
    public void cancel(Long id) {
        Reservation reservation = getById(id);
        Long currentUserId = CurrentUserHolder.getCurrentUserId();

        // 只有本人或管理员可以取消
        if (!reservation.getUserId().equals(currentUserId) && !isAdmin()) {
            throw BusinessException.forbidden("无权取消此预约");
        }

        if ("CANCELLED".equals(reservation.getStatus())) {
            throw BusinessException.badStatus("预约已取消");
        }

        // 取消时限：距离开始不足 N 小时不允许取消（管理员豁免，便于处理突发情况）
        // EXPIRED 豁免（v3.8.5）：过期单的原时段必然已过去，时限校验必挂。
        // 审批拖延导致过期不该算在预约人头上，取消只是一次「结案归档」，不构成爽约。
        ReservationRules rules = loadRules();
        boolean exemptionForExpired = STATUS_EXPIRED.equals(reservation.getStatus());
        if (rules != null && rules.getMinCancelHours() != null && rules.getMinCancelHours() > 0
                && reservation.getStartTime() != null && !isAdmin() && !exemptionForExpired) {
            LocalDateTime deadline = reservation.getStartTime().minusHours(rules.getMinCancelHours());
            if (LocalDateTime.now().isAfter(deadline)) {
                throw new BusinessException("距离预约开始不足 " + rules.getMinCancelHours()
                        + " 小时，无法取消，请联系管理员");
            }
        }

        reservation.setStatus("CANCELLED");
        reservationMapper.updateById(reservation);
        log.info("取消预约: id={}", id);
    }

    @Override
    @Transactional(isolation = Isolation.READ_COMMITTED)
    public Reservation reschedule(Long id, LocalDateTime newStart, LocalDateTime newEnd, String reason) {
        Reservation reservation = getById(id);
        lockBookingResources(reservation.getUserId(), Collections.singletonList(reservation.getEquipmentId()));
        // 等锁期间记录可能已被改签，重新读取已提交状态。
        reservation = getById(id);
        Long currentUserId = CurrentUserHolder.getCurrentUserId();

        // 归属（v3.8.6）：本人或管理员可改签。
        // 放开管理员的原因：设备临时检修、排课冲突这类场景需要管理员整批挪期，
        // 逐个联系预约人自己改不现实。与 cancel() 的「本人或管理员」口径保持一致。
        if (!reservation.getUserId().equals(currentUserId) && !isAdmin()) {
            throw BusinessException.forbidden("无权改签此预约");
        }
        // EXPIRED 也允许改签（v3.8.5）：审批拖延导致过期不是预约人的责任，
        // 给他一个「换到新时段」的自救出口，比只留「取消」更合理。
        // 终态里只有已取消/已拒绝不可改签。
        if (STATUS_CANCELLED.equals(reservation.getStatus()) || STATUS_REJECTED.equals(reservation.getStatus())) {
            throw BusinessException.badStatus("当前状态不允许改签");
        }
        // 预约时段已开始（含进行中、已结束）就不再允许改签：
        // 时间到了还去改约等于追认一次爽约，且设备可能已被他人占用。
        // 放在后端做，避免绕过前端按钮直接调接口。
        // EXPIRED 豁免（v3.8.5）：过期单的 endTime 必然已过去，这道闸对它是天然拦截，
        // 会让「保留过期单改签」变成空话。因此对过期单只校验「新时段」是否合法。
        boolean alreadyStarted = reservation.getStartTime() != null
                && !LocalDateTime.now().isBefore(reservation.getStartTime());
        if (alreadyStarted && !STATUS_EXPIRED.equals(reservation.getStatus())) {
            throw new BusinessException("预约时段已开始，无法改签");
        }

        // 新时段同样受预约规则约束：单次时长 + 提前天数
        ReservationRules rules = loadRules();
        Reservation pending = new Reservation();
        pending.setStartTime(newStart);
        pending.setEndTime(newEnd);
        LocalDateTime now = LocalDateTime.now();
        validateTimeRange(newStart, newEnd, now);
        validateDurationAndAdvance(pending, rules, now);
        if (rules != null && rules.getMaxDailyPerUser() != null && rules.getMaxDailyPerUser() > 0) {
            long used = countUserReservationsOnDate(reservation.getUserId(), newStart.toLocalDate());
            if (ACTIVE_STATUS.contains(reservation.getStatus())
                    && reservation.getStartTime().toLocalDate().equals(newStart.toLocalDate())) used--;
            if (used >= rules.getMaxDailyPerUser()) throw new BusinessException("新的预约日期已达到每日预约上限");
        }

        // 冲突检测（排除自身）
        if (checkConflict(reservation.getEquipmentId(), newStart, newEnd, id)) {
            throw BusinessException.conflict("新时间段设备已被预约");
        }

        // 保存原始时间
        reservation.setOriginalStartTime(reservation.getStartTime());
        reservation.setOriginalEndTime(reservation.getEndTime());
        reservation.setStartTime(newStart);
        reservation.setEndTime(newEnd);
        reservation.setRescheduleReason(reason);
        reservation.setStatus("RESCHEDULE_PENDING");
        reservationMapper.updateById(reservation);

        log.info("改签预约: id={}", id);
        return reservation;
    }

    @Override
    @Transactional(isolation = Isolation.READ_COMMITTED)
    public List<Reservation> rescheduleGroup(Long id, LocalDateTime newStart, LocalDateTime newEnd, String reason) {
        Reservation head = getById(id);
        List<Reservation> snapshot = groupRecords(head, false);
        if (snapshot.isEmpty()) throw BusinessException.notFound("预约不存在");
        lockBookingResources(head.getUserId(), snapshot.stream().map(Reservation::getEquipmentId).toList());
        List<Reservation> members = groupRecords(head, true);
        if (members.size() != snapshot.size()) throw new BusinessException("预约批次已变化，请刷新后重试");

        LocalDateTime now = LocalDateTime.now();
        ReservationRules rules = loadRules();
        validateTimeRange(newStart, newEnd, now);
        Reservation period = new Reservation();
        period.setStartTime(newStart);
        period.setEndTime(newEnd);
        validateDurationAndAdvance(period, rules, now);

        int oldOnNewDate = 0;
        for (Reservation r : members) {
            if (STATUS_CANCELLED.equals(r.getStatus()) || STATUS_REJECTED.equals(r.getStatus())) {
                throw BusinessException.badStatus("预约 #" + r.getId() + " 已关闭，本次预约不能统一改签");
            }
            if (r.getCheckInTime() != null || !FULFILL_NOT_STARTED.equals(r.getFulfillStatus())) {
                throw BusinessException.badStatus("预约 #" + r.getId() + " 已开始履约，本次预约不能统一改签");
            }
            if (!STATUS_EXPIRED.equals(r.getStatus()) && r.getStartTime() != null && !now.isBefore(r.getStartTime())) {
                throw new BusinessException("预约 #" + r.getId() + " 时段已开始，本次预约不能统一改签");
            }
            if (ACTIVE_STATUS.contains(r.getStatus()) && r.getStartTime().toLocalDate().equals(newStart.toLocalDate())) oldOnNewDate++;
            if (checkConflict(r.getEquipmentId(), newStart, newEnd, r.getId())) {
                throw BusinessException.conflict("设备 [" + r.getEquipmentId() + "] 在新时间段已被预约；本次未改签任何设备");
            }
        }
        if (rules != null && rules.getMaxDailyPerUser() != null && rules.getMaxDailyPerUser() > 0) {
            long used = countUserReservationsOnDate(head.getUserId(), newStart.toLocalDate());
            if (used - oldOnNewDate + members.size() > rules.getMaxDailyPerUser()) {
                throw new BusinessException("新的预约日期已达到每日预约上限；本次未改签任何设备");
            }
        }
        for (Reservation r : members) {
            r.setOriginalStartTime(r.getStartTime());
            r.setOriginalEndTime(r.getEndTime());
            r.setStartTime(newStart);
            r.setEndTime(newEnd);
            r.setRescheduleReason(reason);
            r.setStatus(STATUS_RESCHEDULE_PENDING);
            if (reservationMapper.updateById(r) != 1) throw new BusinessException("预约状态已变化，请刷新后重试");
        }
        fillNames(members);
        fillFulfillment(members);
        return members;
    }

    // ========== 履约：签到 / 签退（v3.8） ==========

    @Override
    @Transactional
    public Reservation checkIn(Long id) {
        if(reservationMapper.lockReservation(id)==null)throw BusinessException.notFound("预约不存在");
        Reservation r = getById(id);
        BlacklistRules rules = loadBlacklistRules();
        LocalDateTime now = LocalDateTime.now();
        validateCheckIn(r,rules,now);
        r.setCheckInTime(now);
        r.setFulfillStatus(FULFILL_CHECKED_IN);
        reservationMapper.updateById(r);
        log.info("预约签到: id={}, userId={}, time={}", id, r.getUserId(), now);
        return r;
    }

    private void validateCheckIn(Reservation r, BlacklistRules rules, LocalDateTime now) {
        assertCanFulfill(r, "签到");
        if(r.getCheckInTime()!=null)throw new BusinessException("该预约已签到，请勿重复操作");
        if(r.getStartTime()==null)throw new BusinessException("预约开始时间缺失");
        LocalDateTime earliest = r.getStartTime().minusMinutes(rules.getCheckinBeforeMinutes());
        LocalDateTime latest = r.getStartTime().plusMinutes(rules.getCheckinLateMinutes());

        if (now.isBefore(earliest)) {
            throw new BusinessException("尚未到签到时间，最早可在开始前 "
                    + rules.getCheckinBeforeMinutes() + " 分钟（" + fmt(earliest) + "）签到");
        }
        if (now.isAfter(latest)) {
            throw new BusinessException("已超过签到截止时间（" + fmt(latest)
                    + "），本次预约将被记为违约");
        }

    }

    @Override
    @Transactional
    public Reservation checkOut(Long id) {
        Reservation r = getById(id);
        assertCanFulfill(r, "签退");

        if (r.getCheckInTime() == null) {
            throw new BusinessException("该预约尚未签到，无法签退");
        }
        if (r.getCheckOutTime() != null) {
            throw new BusinessException("该预约已签退，请勿重复操作");
        }

        BlacklistRules rules = loadBlacklistRules();
        LocalDateTime now = LocalDateTime.now();
        // 允许提前签退（用完提前走），但不能晚于结束后 checkout_window_minutes 分钟
        LocalDateTime deadline = r.getEndTime().plusMinutes(rules.getCheckoutWindowMinutes());
        if (now.isAfter(deadline)) {
            throw new BusinessException("已超过签退截止时间（" + fmt(deadline)
                    + "），本次预约将被记为违约");
        }

        r.setCheckOutTime(now);
        r.setFulfillStatus(FULFILL_COMPLETED);
        reservationMapper.updateById(r);
        log.info("预约签退: id={}, userId={}, time={}", id, r.getUserId(), now);
        return r;
    }

    /**
     * 履约操作前置校验：预约必须已批准且未违约，操作人须是预约人本人或管理员。
     * 管理员代签用于处理「人来了但忘点」的情况，操作会进入审计日志。
     */
    private void assertCanFulfill(Reservation r, String action) {
        Long currentUserId = CurrentUserHolder.getCurrentUserId();
        boolean owner = currentUserId != null && currentUserId.equals(r.getUserId());
        if (!owner && !isAdmin()) {
            throw BusinessException.forbidden("无权对该预约" + action);
        }
        if (!"APPROVED".equals(r.getStatus())) {
            throw new BusinessException("只有「已批准」的预约才能" + action);
        }
        if (FULFILL_VIOLATED.equals(r.getFulfillStatus())) {
            throw new BusinessException("该预约已被判定为违约，无法" + action);
        }
        if (FULFILL_COMPLETED.equals(r.getFulfillStatus())) {
            throw new BusinessException("该预约已完成履约，无需再次" + action);
        }
    }

    /** 统一的时间展示格式，异常提示里避免出现 "T" 分隔符 */
    private String fmt(LocalDateTime time) {
        return time == null ? "" : time.format(DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm"));
    }

    /** 管理员判定统一走 PermissionUtils，避免角色字面量散落业务代码 */
    private boolean isAdmin() {
        return PermissionUtils.isAdmin();
    }

    /**
     * AI 智能推荐 —— LLM 优先，本地关键词规则兜底
     * 先调用 aiService.suggestEquipment()（内部会注入真实设备清单并对返回的 ID 做校验）；
     * 模型不可用或解析失败时，降级到本地 11 条关键词正则规则 + 真实设备列表匹配。
     */
    @Override
    public Map<String, Object> aiSuggest(String requirement) {

        List<Equipment> allEquipments = equipmentMapper.selectList(null);
        // 先试 LLM（已返回统一格式：equipmentSuggestions[{id,name,reason}], timeSuggestions[{start,end,label}]）
        Map<String, Object> llmResult = aiService.suggestEquipment(requirement);
        if (llmResult != null && llmResult.containsKey("equipmentSuggestions")) {
            // 设备 id 已在 AiService.validateSuggestionIds() 里校验过了，直接透传
            return llmResult;
        }

        // ========== LLM 不可用 → 本地正则匹配 ==========
        String req = requirement == null ? "" : requirement.toLowerCase();

        record KeywordRule(String label, java.util.regex.Pattern pattern) {}
        List<KeywordRule> rules = List.of(
                new KeywordRule("离心/分离", java.util.regex.Pattern.compile("离心|分离|提取|沉降|蛋白|亚细胞")),
                new KeywordRule("PCR/扩增", java.util.regex.Pattern.compile("pcr|扩增|基因|核酸|定量|荧光")),
                new KeywordRule("显微镜观察", java.util.regex.Pattern.compile("显微|镜")),
                new KeywordRule("细胞观察", java.util.regex.Pattern.compile("观察|细胞|形态")),
                new KeywordRule("细胞培养", java.util.regex.Pattern.compile("培养|孵箱|恒温|co2")),
                new KeywordRule("电泳检测", java.util.regex.Pattern.compile("电泳|凝胶|dna|rna|琼脂糖|sds")),
                new KeywordRule("光谱分析", java.util.regex.Pattern.compile("光谱|分光|吸收|紫外|酶标")),
                new KeywordRule("色谱分析", java.util.regex.Pattern.compile("色谱|液相|hplc")),
                new KeywordRule("无菌操作", java.util.regex.Pattern.compile("超净|无菌|生物安全|操作台")),
                new KeywordRule("冷冻/低温", java.util.regex.Pattern.compile("冻干|冷冻|低温")),
                new KeywordRule("超声粉碎", java.util.regex.Pattern.compile("超声|粉碎|破碎"))
        );

        Set<Integer> reqMatchedRules = new LinkedHashSet<>();
        for (int i = 0; i < rules.size(); i++) {
            if (rules.get(i).pattern.matcher(req).find()) {
                reqMatchedRules.add(i);
            }
        }

        List<Map<String, Object>> equipmentSuggestions = new ArrayList<>();
        for (int ruleIdx : reqMatchedRules) {
            KeywordRule rule = rules.get(ruleIdx);
            for (Equipment eq : allEquipments) {
                if ("DISABLED".equals(eq.getStatus()) || "FAULT".equals(eq.getStatus())) continue;
                String searchText = (eq.getName() + " " + eq.getModel()).toLowerCase();
                if (rule.pattern.matcher(searchText).find()) {
                    Map<String, Object> item = new HashMap<>();
                    item.put("id", eq.getId());
                    item.put("name", eq.getName());
                    item.put("reason", "匹配关键词「" + rule.label + "」"
                            + (eq.getModel() != null ? "，型号 " + eq.getModel() : "")
                            + (eq.getLocation() != null ? "，位于 " + eq.getLocation() : ""));
                    equipmentSuggestions.add(item);
                    if (equipmentSuggestions.size() >= 3) break;
                }
            }
            if (equipmentSuggestions.size() >= 3) break;
        }

        if (equipmentSuggestions.isEmpty()) {
            equipmentSuggestions = allEquipments.stream()
                    .filter(e -> !"DISABLED".equals(e.getStatus()) && !"FAULT".equals(e.getStatus()))
                    .limit(3)
                    .map(e -> {
                        Map<String, Object> item = new HashMap<>();
                        item.put("id", e.getId());
                        item.put("name", e.getName());
                        item.put("reason", "推荐常用设备"
                                + (e.getModel() != null ? "（" + e.getModel() + "）" : ""));
                        return item;
                    }).collect(Collectors.toList());
        }

        // 时间建议
        List<Map<String, Object>> timeSuggestions = buildTimeSuggestions(requirement);
        if (timeSuggestions.isEmpty()) {
            LocalDateTime now = LocalDateTime.now();
            LocalDateTime tomorrowMorning = now.toLocalDate().plusDays(1).atTime(9, 0);
            LocalDateTime tomorrowAfternoon = now.toLocalDate().plusDays(1).atTime(14, 0);
            LocalDateTime dayAfterMorning = now.toLocalDate().plusDays(2).atTime(9, 0);

            timeSuggestions = List.of(
                    timeSuggestion(tomorrowMorning, tomorrowMorning.plusHours(2), "明天上午 09:00-11:00"),
                    timeSuggestion(tomorrowAfternoon, tomorrowAfternoon.plusHours(2), "明天下午 14:00-16:00"),
                    timeSuggestion(dayAfterMorning, dayAfterMorning.plusHours(2), "后天上午 09:00-11:00")
            );
        }

        Map<String, Object> result = new HashMap<>();
        result.put("aiPowered", false);
        result.put("summary", "根据你的需求，在现有设备中匹配到 " + equipmentSuggestions.size() + " 台相关设备：");
        result.put("equipmentSuggestions", equipmentSuggestions);
        result.put("timeSuggestions", timeSuggestions);
        return result;
    }

    /**
     * 解析用户自然语言中的时间描述，生成推荐时间段
     */
    private List<Map<String, Object>> buildTimeSuggestions(String requirement) {
        if (requirement == null) return List.of();
        String text = requirement.toLowerCase();
        LocalDateTime baseDay;

        // 识别"明天"、"后天"、"今天"
        if (text.contains("后天")) {
            baseDay = LocalDate.now().plusDays(2).atStartOfDay();
        } else if (text.contains("明天")) {
            baseDay = LocalDate.now().plusDays(1).atStartOfDay();
        } else if (text.contains("今天") || text.contains("现在")) {
            baseDay = LocalDate.now().atStartOfDay();
        } else {
            return List.of(); // 无法识别日期，走默认
        }

        // 识别时间点（中文数字 + "点/时/号"）
        // 匹配 "1点", "2点", "13点", "下午1点", "下午1点到2点", "1:00", "13:00" 等
        List<Map<String, Object>> result = new ArrayList<>();

        // 先尝试找 "X点到Y点" 或 "X-Y点" 模式
        java.util.regex.Pattern rangeP = java.util.regex.Pattern.compile(
                "(上午|下午|晚上|早上|中午)?\\s*(\\d{1,2})\\s*[:点时]\\s*(?:到|至|~|-|—)\\s*(\\d{1,2})");
        java.util.regex.Matcher rangeM = rangeP.matcher(text);
        if (rangeM.find()) {
            String period = rangeM.group(1) != null ? rangeM.group(1) : "";
            int startH = Integer.parseInt(rangeM.group(2));
            int endH = Integer.parseInt(rangeM.group(3));
            // 下午 1 点 → 13 点
            if ((period.equals("下午") || period.equals("晚上")) && startH < 12) startH += 12;
            if ((period.equals("下午") || period.equals("晚上")) && endH < 12) endH += 12;

            LocalDateTime start = baseDay.withHour(startH).withMinute(0);
            LocalDateTime end = baseDay.withHour(endH).withMinute(0);
            result.add(timeSuggestion(start, end, periodLabel(period) + labelTime(startH, endH)));

            // 再加两个备选
            result.add(timeSuggestion(baseDay.withHour(endH).withMinute(0),
                    baseDay.withHour(endH + 2).withMinute(0), "紧接其后 " + labelTime(endH, endH + 2)));
            result.add(timeSuggestion(baseDay.plusDays(1).withHour(9).withMinute(0),
                    baseDay.plusDays(1).withHour(11).withMinute(0), "次日上午 09:00-11:00"));
            return result;
        }

        // 单个时间点 "X点"
        java.util.regex.Pattern singleP = java.util.regex.Pattern.compile("(上午|下午|晚上|早上|中午)?\\s*(\\d{1,2})\\s*[:点时]");
        java.util.regex.Matcher singleM = singleP.matcher(text);
        if (singleM.find()) {
            String period = singleM.group(1) != null ? singleM.group(1) : "";
            int hour = Integer.parseInt(singleM.group(2));
            if ((period.equals("下午") || period.equals("晚上")) && hour < 12) hour += 12;
            LocalDateTime start = baseDay.withHour(hour).withMinute(0);
            LocalDateTime end = start.plusHours(1);
            result.add(timeSuggestion(start, end, periodLabel(period) + labelTime(hour, hour + 1)));
        }

        return result;
    }

    private String periodLabel(String period) {
        if (period.isBlank()) return "";
        return period + " ";
    }

    private String labelTime(int startH, int endH) {
        return String.format("%02d:00-%02d:00", startH, endH);
    }

    private Map<String, Object> timeSuggestion(LocalDateTime start, LocalDateTime end, String label) {
        DateTimeFormatter fmt = DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm");
        Map<String, Object> m = new HashMap<>();
        m.put("start", start.format(fmt));
        m.put("end", end.format(fmt));
        m.put("label", label);
        return m;
    }

    /**
     * 批量填充 Reservation 的 equipmentName / userName 展示字段
     */
    private void fillNames(List<Reservation> records) {
        if (records == null || records.isEmpty()) return;

        Set<Long> equipIds = records.stream()
                .map(Reservation::getEquipmentId).filter(Objects::nonNull).collect(Collectors.toSet());
        Set<Long> userIds = records.stream()
                .map(Reservation::getUserId).filter(Objects::nonNull).collect(Collectors.toSet());

        Map<Long, String> equipNameMap = new HashMap<>();
        if (!equipIds.isEmpty()) {
            equipmentMapper.selectBatchIds(equipIds).forEach(e -> equipNameMap.put(e.getId(), e.getName()));
        }
        Map<Long, String> userNameMap = new HashMap<>();
        if (!userIds.isEmpty()) {
            sysUserMapper.selectBatchIds(userIds).forEach(u -> userNameMap.put(u.getId(), u.getNickname()));
        }

        for (Reservation r : records) {
            r.setEquipmentName(equipNameMap.getOrDefault(r.getEquipmentId(), ""));
            r.setUserName(userNameMap.getOrDefault(r.getUserId(), ""));
        }
    }

    /**
     * 回填「签到 / 签退」按钮的显示与可点状态。
     * <p>
     * 时间窗与权限判定统一放后端，前端只按回填值渲染，避免出现两套规则口径、按钮点了才报错。
     * <p>
     * 设计要点：canCheckIn / canCheckOut 只表示「要不要显示这个按钮」（看权限与履约状态），
     * **不掺时间窗**——预约一经批准学生就能看到入口，否则他根本不知道要签到，
     * 很容易错过开始前 15 分钟那个窗口。能否点击由 checkInHint / checkOutHint 决定：
     * 为 null 即可点，非空则置灰并作为 tooltip 说明原因（如「12:45 起可签到」）。
     */
    private void fillFulfillment(List<Reservation> records) {
        if (records == null || records.isEmpty()) return;

        BlacklistRules rules = loadBlacklistRules();
        Long uid = CurrentUserHolder.getCurrentUserId();
        boolean admin = isAdmin();
        LocalDateTime now = LocalDateTime.now();

        for (Reservation r : records) {
            r.setCanCheckIn(false);
            r.setCanCheckOut(false);
            r.setCheckInHint(null);
            r.setCheckOutHint(null);
            if (!"APPROVED".equals(r.getStatus()) || r.getStartTime() == null || r.getEndTime() == null) {
                continue;
            }
            boolean owner = uid != null && uid.equals(r.getUserId());
            if (!owner && !admin) continue;

            String fs = r.getFulfillStatus() == null ? FULFILL_NOT_STARTED : r.getFulfillStatus();
            if (FULFILL_NOT_STARTED.equals(fs)) {
                r.setCanCheckIn(true);
                LocalDateTime earliest = r.getStartTime().minusMinutes(rules.getCheckinBeforeMinutes());
                LocalDateTime latest = r.getStartTime().plusMinutes(rules.getCheckinLateMinutes());
                if (now.isBefore(earliest)) {
                    r.setCheckInHint("开始前 " + rules.getCheckinBeforeMinutes() + " 分钟（"
                            + fmt(earliest) + "）起可签到");
                } else if (now.isAfter(latest)) {
                    r.setCheckInHint("签到已于 " + fmt(latest) + " 截止");
                }
            } else if (FULFILL_CHECKED_IN.equals(fs)) {
                r.setCanCheckOut(true);
                LocalDateTime deadline = r.getEndTime().plusMinutes(rules.getCheckoutWindowMinutes());
                if (now.isAfter(deadline)) {
                    r.setCheckOutHint("签退已于 " + fmt(deadline) + " 截止");
                }
            }
        }
    }
}
