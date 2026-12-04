package com.lab.equipment.common.util;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.lab.equipment.entity.AuditLog;
import com.lab.equipment.entity.SysUser;
import com.lab.equipment.mapper.SysUserMapper;
import cn.hutool.core.util.StrUtil;

import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.function.Function;
import java.util.stream.Collectors;

/**
 * 审计日志查询公共逻辑
 * <p>
 * 背景：界面的「操作类型」下拉是<b>业务模块</b>语义（预约 / 报修 / 审批 ...），
 * 而表里 action 列存的是<b>动作</b>（CREATE / APPROVE ...），二者本来对不上，导致按「预约」搜索恒为空。
 * 这里做统一映射：模块值翻译成「target_type 命中 或 action 命中 + 动作值兼容历史复合写法」。
 */
public final class AuditLogSupport {

    private AuditLogSupport() {}

    /**
     * 应用「操作类型」过滤。
     *
     * @param wrapper 查询条件
     * @param raw     界面传入的值，可为业务模块（RESERVATION/REPAIR/...）或具体动作（CREATE/UPDATE/...）
     */
    public static void applyActionFilter(LambdaQueryWrapper<AuditLog> wrapper, String raw) {
        if (raw == null || raw.isBlank()) return;
        String v = raw.trim().toUpperCase();

        switch (v) {
            case "LOGIN" ->
                    wrapper.and(w -> w.eq(AuditLog::getAction, "LOGIN")
                            .or().eq(AuditLog::getTargetType, "USER").like(AuditLog::getAction, "LOGIN"));
            case "RESERVATION" ->
                    wrapper.and(w -> w.eq(AuditLog::getTargetType, "RESERVATION")
                            .or().like(AuditLog::getAction, "RESERVATION"));
            case "REPAIR" ->
                    wrapper.and(w -> w.eq(AuditLog::getTargetType, "REPAIR")
                            .or().like(AuditLog::getAction, "REPAIR"));
            case "APPROVE" ->
                    wrapper.like(AuditLog::getAction, "APPROVE");
            case "EQUIPMENT" ->
                    wrapper.and(w -> w.in(AuditLog::getTargetType, "EQUIPMENT", "EQUIPMENT_CATEGORY")
                            .or().like(AuditLog::getAction, "EQUIPMENT"));
            case "CONFIG" ->
                    wrapper.and(w -> w.in(AuditLog::getTargetType, "RESERVATION_RULE", "RULE", "BLACKLIST")
                            .or().like(AuditLog::getAction, "RULE")
                            .or().like(AuditLog::getAction, "BLACKLIST"));
            case "USER" ->
                    wrapper.and(w -> w.eq(AuditLog::getTargetType, "USER")
                            .or().like(AuditLog::getAction, "USER"));
            default ->
                    // 具体动作：精确值 + 历史「动作_对象」复合写法
                    wrapper.and(w -> w.eq(AuditLog::getAction, v)
                            .or().likeRight(AuditLog::getAction, v + "_"));
        }
    }

    /**
     * 按操作人姓名/账号模糊搜索（不含纯数字场景，纯数字走 userId 精确过滤）。
     */
    public static void applyKeywordFilter(LambdaQueryWrapper<AuditLog> wrapper, String keyword) {
        if (keyword == null || keyword.isBlank()) return;
        String kw = keyword.trim();
        wrapper.and(w -> w.like(AuditLog::getUserName, kw)
                .or().apply(
                        "EXISTS (SELECT 1 FROM sys_user u WHERE u.id = audit_log.user_id AND (u.nickname LIKE {0} OR u.username LIKE {0}))",
                        "%" + kw + "%"));
    }

    /**
     * 补全操作人信息：userName 为空的历史数据回查 sys_user，并回填其角色，供前端展示。
     */
    public static void fillUserInfo(List<AuditLog> records, SysUserMapper userMapper) {
        if (records == null || records.isEmpty()) return;

        Set<Long> ids = records.stream()
                .map(AuditLog::getUserId)
                .filter(Objects::nonNull)
                .collect(Collectors.toSet());
        if (ids.isEmpty()) return;

        Map<Long, SysUser> userMap = userMapper.selectBatchIds(ids).stream()
                .collect(Collectors.toMap(SysUser::getId, Function.identity(), (a, b) -> a));

        for (AuditLog log : records) {
            if (log.getUserId() == null) continue;
            SysUser user = userMap.get(log.getUserId());
            if (user == null) continue;
            if (StrUtil.isBlank(log.getUserName())) {
                log.setUserName(StrUtil.isNotBlank(user.getNickname()) ? user.getNickname() : user.getUsername());
            }
            log.setUserRole(user.getRole());
        }
    }
}
