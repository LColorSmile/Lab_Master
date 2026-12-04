package com.lab.equipment.controller;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.lab.equipment.common.result.Result;
import com.lab.equipment.common.util.AuditLogSupport;
import com.lab.equipment.common.util.PermissionUtils;
import com.lab.equipment.entity.AuditLog;
import com.lab.equipment.mapper.AuditLogMapper;
import com.lab.equipment.mapper.SysUserMapper;
import com.lab.equipment.security.CurrentUserHolder;
import lombok.RequiredArgsConstructor;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;

import java.time.LocalDateTime;

/**
 * 审计日志控制器
 *
 * v3.3 职能重划：ADMIN 能审批、派单、删设备却看不到自己的操作记录，
 * 属权力与监督错配。现放行 ADMIN 进入，但强制收敛到「仅自身操作」；
 * SYS_ADMIN 保持全量可见。
 */
@RestController
@RequestMapping("/api/audit-logs")
@RequiredArgsConstructor
@PreAuthorize("hasAnyRole('SYS_ADMIN', 'ADMIN')")
public class AuditLogController {

    private final AuditLogMapper auditLogMapper;
    private final SysUserMapper sysUserMapper;

    /**
     * 分页查询
     *
     * @param action     业务模块（RESERVATION / REPAIR / APPROVE / EQUIPMENT / CONFIG / USER / LOGIN）
     *                   或具体动作（CREATE / UPDATE / DELETE / APPROVE / ASSIGN / CANCEL / OTHER）
     * @param targetType 操作对象类型精确过滤，可选
     * @param keyword    操作人昵称/账号模糊搜索，可选
     */
    @GetMapping
    public Result<Page<AuditLog>> page(
            @RequestParam(defaultValue = "1") int page,
            @RequestParam(defaultValue = "10") int size,
            @RequestParam(required = false) Long userId,
            @RequestParam(required = false) String action,
            @RequestParam(required = false) String targetType,
            @RequestParam(required = false) String keyword,
            @RequestParam(required = false) @DateTimeFormat(pattern = "yyyy-MM-dd HH:mm:ss") LocalDateTime startTime,
            @RequestParam(required = false) @DateTimeFormat(pattern = "yyyy-MM-dd HH:mm:ss") LocalDateTime endTime) {

        LambdaQueryWrapper<AuditLog> wrapper = new LambdaQueryWrapper<>();
        // 权限收敛：实验室管理员只能检索自己的操作记录，前端传来的 userId 一并忽略
        if (!PermissionUtils.canViewAllAudit()) {
            wrapper.eq(AuditLog::getUserId, CurrentUserHolder.getCurrentUserId());
        } else if (userId != null) {
            wrapper.eq(AuditLog::getUserId, userId);
        }
        if (targetType != null && !targetType.isBlank()) wrapper.eq(AuditLog::getTargetType, targetType.trim());
        AuditLogSupport.applyActionFilter(wrapper, action);
        AuditLogSupport.applyKeywordFilter(wrapper, keyword);
        if (startTime != null) wrapper.ge(AuditLog::getCreateTime, startTime);
        if (endTime != null) wrapper.le(AuditLog::getCreateTime, endTime);
        wrapper.orderByDesc(AuditLog::getCreateTime);

        Page<AuditLog> result = auditLogMapper.selectPage(new Page<>(page, size), wrapper);
        AuditLogSupport.fillUserInfo(result.getRecords(), sysUserMapper);
        return Result.success(result);
    }
}
