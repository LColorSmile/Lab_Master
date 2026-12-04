package com.lab.equipment.controller;

import com.lab.equipment.common.result.Result;
import com.lab.equipment.entity.ReservationRules;
import com.lab.equipment.mapper.ReservationRulesMapper;
import com.lab.equipment.security.CurrentUserHolder;
import lombok.RequiredArgsConstructor;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;

/**
 * 预约规则配置控制器
 */
@RestController
@RequestMapping("/api/reservation-rules")
@RequiredArgsConstructor
public class ReservationRulesController {

    private final ReservationRulesMapper rulesMapper;

    /** 获取当前规则 */
    @GetMapping
    public Result<ReservationRules> get() {
        ReservationRules rules = rulesMapper.selectById(1);
        if (rules == null) {
            // 初始化默认值
            rules = new ReservationRules();
            rules.setId(1);
            rules.setMaxDailyPerUser(3);
            rules.setMaxDurationHours(8);
            rules.setMaxDaysInAdvance(7);
            rules.setMinCancelHours(2);
            rules.setEnableAutoApprove(0);
            rules.setAutoApproveMaxDuration(2);
            rules.setEnableBatch(1);
            rules.setMinBatchItems(2);
            rules.setMaxBatchItems(10);
            rules.setEnablePurposePolish(1);
            rulesMapper.insert(rules);
        }
        return Result.success(rules);
    }

    /** 更新规则 */
    /**
     * 更新预约规则。
     * v3.3 职能重划：规则改的是全体用户的权利边界（自动审批开关、取消时限等），
     * 属配置主权，收归 SYS_ADMIN 独占；ADMIN 只能读取，用于向用户解释规则。
     */
    @PutMapping
    @PreAuthorize("hasRole('SYS_ADMIN')")
    public Result<ReservationRules> update(@RequestBody ReservationRules rules) {
        rules.setId(1);
        rules.setUpdateBy(CurrentUserHolder.getCurrentUserId());
        rulesMapper.updateById(rules);
        return Result.success("规则已更新", rules);
    }
}
