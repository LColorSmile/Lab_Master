package com.lab.equipment.controller;

import com.lab.equipment.common.result.Result;
import com.lab.equipment.entity.BlacklistRules;
import com.lab.equipment.mapper.BlacklistRulesMapper;
import com.lab.equipment.security.CurrentUserHolder;
import lombok.RequiredArgsConstructor;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;

/**
 * 黑名单规则配置控制器（v3.8）
 * <p>
 * 与预约规则同属「配置主权」：改的是全体用户的权利边界（多久算违约、违约几次拉黑、拉黑多久），
 * 因此写入收归 SYS_ADMIN 独占，ADMIN 只能读取用于向用户解释。
 */
@RestController
@RequestMapping("/api/blacklist-rules")
@RequiredArgsConstructor
public class BlacklistRulesController {

    private final BlacklistRulesMapper rulesMapper;

    /** 获取当前规则（所有登录用户可读） */
    @GetMapping
    public Result<BlacklistRules> get() {
        return Result.success(loadOrInit());
    }

    /** 更新规则 */
    @PutMapping
    @PreAuthorize("hasRole('SYS_ADMIN')")
    public Result<BlacklistRules> update(@RequestBody BlacklistRules rules) {
        BlacklistRules exist = loadOrInit();
        // 只允许更新规则字段，id 恒定；未传的字段沿用原值，避免把配置清成 null
        if (rules.getCheckinBeforeMinutes() != null) exist.setCheckinBeforeMinutes(rules.getCheckinBeforeMinutes());
        if (rules.getCheckinLateMinutes() != null) exist.setCheckinLateMinutes(rules.getCheckinLateMinutes());
        if (rules.getCheckoutWindowMinutes() != null) exist.setCheckoutWindowMinutes(rules.getCheckoutWindowMinutes());
        if (rules.getViolationLimit() != null) exist.setViolationLimit(rules.getViolationLimit());
        if (rules.getViolationWindowDays() != null) exist.setViolationWindowDays(rules.getViolationWindowDays());
        if (rules.getEnableAutoBlacklist() != null) exist.setEnableAutoBlacklist(rules.getEnableAutoBlacklist());
        if (rules.getAutoBlacklistDays() != null) exist.setAutoBlacklistDays(rules.getAutoBlacklistDays());

        exist.setId(1);
        exist.setUpdateBy(CurrentUserHolder.getCurrentUserId());
        rulesMapper.updateById(exist);
        return Result.success("规则已更新", exist);
    }

    /** 读取规则，表内无记录时按默认值初始化（与 DDL 默认值保持一致） */
    private BlacklistRules loadOrInit() {
        BlacklistRules rules = rulesMapper.selectById(1);
        if (rules == null) {
            rules = new BlacklistRules();
            rules.setId(1);
            rules.setCheckinBeforeMinutes(15);
            rules.setCheckinLateMinutes(15);
            rules.setCheckoutWindowMinutes(30);
            rules.setViolationLimit(3);
            rules.setViolationWindowDays(90);
            rules.setEnableAutoBlacklist(1);
            rules.setAutoBlacklistDays(7);
            rulesMapper.insert(rules);
        }
        return rules;
    }
}
