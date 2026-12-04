package com.lab.equipment.service;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.core.conditions.update.UpdateWrapper;
import com.lab.equipment.ai.AdminAssistantAiService;
import com.lab.equipment.ai.AdminAssistantExportCommand;
import com.lab.equipment.common.exception.BusinessException;
import com.lab.equipment.entity.*;
import com.lab.equipment.mapper.*;
import com.lab.equipment.security.CurrentUserHolder;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Isolation;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDateTime;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

@Service
@RequiredArgsConstructor
public class AdminAssistantService {

    private final AdminAssistantAiService ai;
    private final AdminAssistantMapper assistantMapper;
    private final SysUserMapper userMapper;
    private final ReservationMapper reservationMapper;
    private final RepairMapper repairMapper;
    private final EquipmentMapper equipmentMapper;
    private final BlacklistMapper blacklistMapper;
    private final BlacklistRulesMapper rulesMapper;
    private final AuditLogMapper auditLogMapper;

    public Map<String, Object> ask(String question, int days) {
        currentAdmin();
        if (question == null || question.isBlank() || question.length() > 500) {
            throw BusinessException.paramError("请输入 1 至 500 字的问题");
        }
        if (days < 1 || days > 365) throw BusinessException.paramError("统计范围须为 1 至 365 天");
        LocalDateTime now = LocalDateTime.now();
        LocalDateTime since = now.minusDays(days);
        AdminAssistantExportCommand.Command export = AdminAssistantExportCommand.parse(question, days, now);
        if (export != null) {
            Map<String, Object> result = new LinkedHashMap<>();
            result.put("intent", export.shouldDownload() ? "EXPORT_" + export.type().toUpperCase() : "EXPORT_HELP");
            result.put("days", days);
            result.put("asOf", now);
            result.put("source", "数据统计导出");
            result.put("reply", export.reply());
            if (export.shouldDownload()) {
                result.put("export", Map.of("type", export.type(), "label", export.label(), "params", export.params()));
            }
            return result;
        }
        String intent = ai.classify(question.trim());
        Map<String, Object> result = new LinkedHashMap<>();
        result.put("intent", intent);
        result.put("days", days);
        result.put("asOf", now);
        result.put("source", List.of("UNKNOWN", "AI_UNAVAILABLE", "OUT_OF_SCOPE").contains(intent) ? "功能说明" : "数据库实时统计");
        switch (intent) {
            case "VIOLATION" -> {
                long records = reservationMapper.selectCount(new LambdaQueryWrapper<Reservation>()
                        .eq(Reservation::getStatus, "APPROVED")
                        .eq(Reservation::getFulfillStatus, "VIOLATED")
                        .ge(Reservation::getEndTime, since)
                        .le(Reservation::getEndTime, now));
                long users = assistantMapper.countViolationUsers(since, now);
                result.put("reply", "近 " + days + " 天共有 " + users + " 人发生预约违约，违约预约共 " + records
                        + " 条。统计口径：已批准、履约状态为已违约、预约结束时间在所选范围内的记录；人数按用户去重。候选拉黑名单另按当前黑名单规则计算。");
                result.put("metrics", Map.of("users", users, "records", records));
            }
            case "CANDIDATES" -> {
                Map<String, Object> candidates = candidatesInternal(now);
                @SuppressWarnings("unchecked")
                List<AdminAssistantMapper.Candidate> items = (List<AdminAssistantMapper.Candidate>) candidates.get("items");
                StringBuilder reply = new StringBuilder("按当前黑名单规则，");
                if (items.isEmpty()) {
                    reply.append("当前没有符合条件的待处理用户。");
                } else {
                    reply.append(Boolean.TRUE.equals(candidates.get("truncated")) ? "候选人超过 100 名，以下列出前 10 名：\n" : "有 " + items.size() + " 名待处理用户：\n");
                    for (int i = 0; i < Math.min(items.size(), 10); i++) {
                        AdminAssistantMapper.Candidate row = items.get(i);
                        String name = row.getNickname() == null || row.getNickname().isBlank()
                                ? row.getUsername() : row.getNickname();
                        reply.append(i + 1).append(". ").append(name)
                                .append("（账号：").append(row.getUsername()).append("）")
                                .append("，违约 ").append(row.getViolationCount()).append(" 次")
                                .append("，未处理 ").append(row.getNewViolationCount()).append(" 次\n");
                    }
                    if (items.size() > 10 && !Boolean.TRUE.equals(candidates.get("truncated"))) {
                        reply.append("其余 ").append(items.size() - 10).append(" 名请查看下方候选列表。\n");
                    }
                    reply.append("候选人须有尚未处理的新违约，且不在生效中的黑名单。请在下方核对后逐人确认。");
                }
                result.put("reply", reply.toString());
                result.put("candidates", candidates);
            }
            case "BLACKLIST_STATUS" -> {
                long users = assistantMapper.countActiveBlacklistUsers(now);
                result.put("reply", "当前有 " + users + " 名用户处于生效中的黑名单。按用户去重统计，已过期的黑名单记录不计入；待拉黑候选人另按当前规则计算。");
                result.put("metrics", Map.of("activeUsers", users));
            }
            case "BLACKLIST_RULES" -> {
                BlacklistRules rules = rules();
                int window = Math.max(0, rules.getViolationWindowDays());
                int duration = Math.max(0, rules.getAutoBlacklistDays());
                result.put("reply", "当前规则：" + (window == 0 ? "统计全部历史" : "统计近 " + window + " 天")
                        + "的预约违约，超过 " + rules.getViolationLimit() + " 次才符合拉黑条件；"
                        + (duration == 0 ? "黑名单永久生效" : "黑名单期限为 " + duration + " 天")
                        + "。自动拉黑" + (Integer.valueOf(1).equals(rules.getEnableAutoBlacklist()) ? "已开启" : "已关闭")
                        + "；管理员确认拉黑仍须逐人核对。" );
                result.put("metrics", Map.of("violationLimit", rules.getViolationLimit(),
                        "windowDays", window, "blacklistDays", duration,
                        "autoEnabled", Integer.valueOf(1).equals(rules.getEnableAutoBlacklist())));
            }
            case "RESERVATION" -> {
                long total = reservationMapper.selectCount(new LambdaQueryWrapper<Reservation>()
                        .ge(Reservation::getCreateTime, since));
                long pending = reservationMapper.selectCount(new LambdaQueryWrapper<Reservation>()
                        .in(Reservation::getStatus, "PENDING", "RESCHEDULE_PENDING"));
                long approved = reservationMapper.selectCount(new LambdaQueryWrapper<Reservation>()
                        .eq(Reservation::getStatus, "APPROVED")
                        .ge(Reservation::getCreateTime, since));
                result.put("reply", "近 " + days + " 天新建预约 " + total + " 条，其中已批准 " + approved
                        + " 条；当前待审批 " + pending + " 条。待审批数是当前存量，其余数字按创建时间统计。");
                result.put("metrics", Map.of("created", total, "approved", approved, "pendingNow", pending));
            }
            case "REPAIR" -> {
                long total = repairMapper.selectCount(new LambdaQueryWrapper<Repair>()
                        .ge(Repair::getCreateTime, since));
                long pending = repairMapper.selectCount(new LambdaQueryWrapper<Repair>()
                        .in(Repair::getStatus, "PENDING", "PROCESSING"));
                result.put("reply", "近 " + days + " 天新建报修工单 " + total + " 条；当前待处理或处理中 "
                        + pending + " 条。前者按创建时间统计，后者是当前存量。");
                result.put("metrics", Map.of("created", total, "openNow", pending));
            }
            case "EQUIPMENT" -> {
                long total = equipmentMapper.selectCount(new LambdaQueryWrapper<Equipment>());
                long fault = equipmentMapper.selectCount(new LambdaQueryWrapper<Equipment>()
                        .eq(Equipment::getStatus, "FAULT"));
                long disabled = equipmentMapper.selectCount(new LambdaQueryWrapper<Equipment>()
                        .eq(Equipment::getStatus, "DISABLED"));
                result.put("reply", "当前设备共 " + total + " 台，其中故障 " + fault + " 台、停用 "
                        + disabled + " 台。设备状态是实时快照，不受所选天数影响。");
                result.put("metrics", Map.of("total", total, "fault", fault, "disabled", disabled));
            }
            case "EQUIPMENT_RANKING" -> {
                boolean bookingOnly = question.contains("预约") && !question.contains("使用");
                List<AdminAssistantMapper.EquipmentUsage> rows = assistantMapper.findEquipmentUsage(since, now, bookingOnly);
                List<AdminAssistantMapper.EquipmentUsage> completed = rows.stream()
                        .filter(row -> row.getCompletedCount() != null && row.getCompletedCount() > 0)
                        .toList();
                if (rows.isEmpty()) {
                    result.put("reply", "近 " + days + " 天没有已结束的批准预约，也没有可核实的设备使用记录，暂时无法生成排行。");
                    result.put("rankingBasis", "NO_DATA");
                    result.put("ranking", List.of());
                } else if (!bookingOnly && !completed.isEmpty()) {
                    StringBuilder reply = new StringBuilder("近 " + days + " 天按实际完成使用时长排序：\n");
                    for (int i = 0; i < completed.size(); i++) {
                        AdminAssistantMapper.EquipmentUsage row = completed.get(i);
                        reply.append(i + 1).append(". ").append(row.getEquipmentName())
                                .append("：").append(row.getActualHours()).append(" 小时，完成使用 ")
                                .append(row.getCompletedCount()).append(" 次\n");
                    }
                    reply.append("口径：已批准且完成签到、签退的预约，以实际签到至签退时长计算；只统计所选期间已结束的预约。");
                    result.put("reply", reply.toString());
                    result.put("rankingBasis", "ACTUAL_USAGE");
                    result.put("ranking", completed);
                } else {
                    StringBuilder reply = new StringBuilder();
                    if (!bookingOnly) {
                        reply.append("近 ").append(days).append(" 天没有完成签到和签退的记录，无法判断哪些设备实际用得最多。\n");
                    }
                    reply.append("按已批准预约次数排序（这只是预约热度，不能代表实际使用）：\n");
                    for (int i = 0; i < rows.size(); i++) {
                        AdminAssistantMapper.EquipmentUsage row = rows.get(i);
                        reply.append(i + 1).append(". ").append(row.getEquipmentName())
                                .append("：").append(row.getApprovedCount()).append(" 次预约")
                                .append("，其中 ").append(row.getViolatedCount()).append(" 次违约\n");
                    }
                    reply.append("口径：所选期间已结束、状态为已批准的预约；包含后来被判违约的记录。");
                    result.put("reply", reply.toString());
                    result.put("rankingBasis", "APPROVED_RESERVATIONS");
                    result.put("ranking", rows);
                }
            }
            case "AI_UNAVAILABLE" -> result.put("reply", "AI 模型暂时无法连接。常见业务问题仍可直接查询：违规人数与次数、黑名单状态与规则、拉黑候选名单、预约审批、报修工单、设备状态和设备使用排行；管理操作需在候选名单中确认。");
            case "OUT_OF_SCOPE" -> result.put("reply", "这个工作助手只处理管理员职责内的数据查询、数据导出和候选拉黑。设备操作、实验知识及普通用户使用问题，请使用原有 AI 智能助手。");
            default -> result.put("reply", "工作助手支持查询违规人数与次数、黑名单状态与规则、拉黑候选名单、预约审批、报修工单、设备状态和设备使用排行；也可导出统计报表、预约记录和审计日志。请换一种问法；拉黑需在候选名单中确认。");
        }
        return result;
    }

    public Map<String, Object> candidates() {
        currentAdmin();
        return candidatesInternal(LocalDateTime.now());
    }

    private Map<String, Object> candidatesInternal(LocalDateTime now) {
        BlacklistRules rules = rules();
        int window = Math.max(0, rules.getViolationWindowDays());
        LocalDateTime since = window == 0 ? LocalDateTime.of(1970, 1, 1, 0, 0) : now.minusDays(window);
        List<AdminAssistantMapper.Candidate> rows = assistantMapper.findCandidates(since, now, rules.getViolationLimit());
        boolean truncated = rows.size() > 100;
        Map<String, Object> result = new LinkedHashMap<>();
        result.put("items", truncated ? rows.subList(0, 100) : rows);
        result.put("shown", Math.min(rows.size(), 100));
        result.put("truncated", truncated);
        result.put("threshold", rules.getViolationLimit());
        result.put("windowDays", window);
        result.put("blacklistDays", rules.getAutoBlacklistDays());
        result.put("asOf", now);
        return result;
    }

    @Transactional(isolation = Isolation.READ_COMMITTED)
    public Map<String, Object> confirmBlacklist(Long userId, String ip) {
        SysUser operator = currentAdmin();
        if (userId == null || userId <= 0) throw BusinessException.paramError("请选择候选用户");
        if (userMapper.lockUser(userId) == null) throw BusinessException.notFound("用户不存在");
        // 锁定用户行后重新查询规则与候选资格，避免页面展示后状态发生变化。
        SysUser target = userMapper.selectById(userId);
        if (target == null || !"ACTIVE".equals(target.getStatus())
                || !List.of("STUDENT", "TEACHER").contains(target.getRole())) {
            throw BusinessException.badStatus("该用户不在可拉黑范围内");
        }
        LocalDateTime now = LocalDateTime.now();
        BlacklistRules rules = rules();
        int window = Math.max(0, rules.getViolationWindowDays());
        LocalDateTime since = window == 0 ? LocalDateTime.of(1970, 1, 1, 0, 0) : now.minusDays(window);
        long violations = reservationMapper.selectCount(new LambdaQueryWrapper<Reservation>()
                .eq(Reservation::getUserId, userId)
                .eq(Reservation::getStatus, "APPROVED")
                .eq(Reservation::getFulfillStatus, "VIOLATED")
                .ge(Reservation::getEndTime, since)
                .le(Reservation::getEndTime, now));
        long fresh = reservationMapper.selectCount(new LambdaQueryWrapper<Reservation>()
                .eq(Reservation::getUserId, userId)
                .eq(Reservation::getStatus, "APPROVED")
                .eq(Reservation::getFulfillStatus, "VIOLATED")
                .eq(Reservation::getViolationCounted, false)
                .ge(Reservation::getEndTime, since)
                .le(Reservation::getEndTime, now));
        if (violations <= rules.getViolationLimit() || fresh == 0) {
            throw BusinessException.badStatus("当前违约记录未达到拉黑条件，请刷新候选名单");
        }
        long active = blacklistMapper.selectCount(new LambdaQueryWrapper<Blacklist>()
                .eq(Blacklist::getType, "USER").eq(Blacklist::getUserId, userId)
                .and(w -> w.isNull(Blacklist::getExpireTime).or().gt(Blacklist::getExpireTime, now)));
        if (active > 0) throw BusinessException.conflict("该用户已在生效中的黑名单中");

        Blacklist entry = new Blacklist();
        entry.setType("USER");
        entry.setUserId(userId);
        entry.setReason("管理员工作助手：近" + (window == 0 ? "全部历史" : window + "天")
                + "累计" + violations + "次预约违约，达到当前黑名单规则；管理员确认加入");
        entry.setExpireTime(rules.getAutoBlacklistDays() > 0 ? now.plusDays(rules.getAutoBlacklistDays()) : null);
        entry.setCreatedBy(operator.getId());
        entry.setCreateTime(now);
        blacklistMapper.insert(entry);

        // 与定时任务的幂等标记保持一致，只更新标记，避免覆盖其他预约字段。
        reservationMapper.update(null, new UpdateWrapper<Reservation>()
                .set("violation_counted", true)
                .eq("user_id", userId)
                .eq("status", "APPROVED")
                .eq("fulfill_status", "VIOLATED")
                .eq("violation_counted", false)
                .eq("deleted", 0)
                .ge("end_time", since)
                .le("end_time", now));

        AuditLog audit = new AuditLog();
        audit.setUserId(operator.getId());
        audit.setUserName(operator.getNickname() == null || operator.getNickname().isBlank()
                ? operator.getUsername() : operator.getNickname());
        audit.setAction("CREATE");
        audit.setTargetType("BLACKLIST");
        audit.setTargetId(entry.getId());
        audit.setDetail("管理员工作助手确认拉黑用户 #" + userId + "，违约 " + violations + " 次，黑名单 #" + entry.getId());
        audit.setIp(ip == null ? null : ip.substring(0, Math.min(50, ip.length())));
        audit.setCreateTime(now);
        auditLogMapper.insert(audit);

        return Map.of("blacklistId", entry.getId(), "userId", userId,
                "violationCount", violations, "expireTime", entry.getExpireTime() == null ? "永久" : entry.getExpireTime().toString());
    }

    private BlacklistRules rules() {
        BlacklistRules rules = rulesMapper.selectById(1);
        if (rules == null) rules = new BlacklistRules();
        if (rules.getViolationLimit() == null) rules.setViolationLimit(3);
        if (rules.getViolationWindowDays() == null) rules.setViolationWindowDays(90);
        if (rules.getAutoBlacklistDays() == null) rules.setAutoBlacklistDays(7);
        if (rules.getEnableAutoBlacklist() == null) rules.setEnableAutoBlacklist(1);
        return rules;
    }

    private SysUser currentAdmin() {
        Long id = CurrentUserHolder.getCurrentUserId();
        SysUser user = id == null ? null : userMapper.selectById(id);
        if (user == null || !"ACTIVE".equals(user.getStatus())
                || !List.of("ADMIN", "SYS_ADMIN").contains(user.getRole())) {
            throw BusinessException.forbidden("仅启用中的管理员可使用工作助手");
        }
        return user;
    }
}
