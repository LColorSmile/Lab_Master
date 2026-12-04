package com.lab.equipment.controller;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.lab.equipment.common.exception.BusinessException;
import com.lab.equipment.common.result.Result;
import com.lab.equipment.entity.Blacklist;
import com.lab.equipment.entity.Equipment;
import com.lab.equipment.entity.SysUser;
import com.lab.equipment.mapper.BlacklistMapper;
import com.lab.equipment.mapper.EquipmentMapper;
import com.lab.equipment.mapper.SysUserMapper;
import com.lab.equipment.security.CurrentUserHolder;
import lombok.RequiredArgsConstructor;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.util.StringUtils;
import org.springframework.web.bind.annotation.*;

import java.time.LocalDateTime;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.stream.Collectors;

/**
 * 黑名单管理控制器
 */
@RestController
@RequestMapping("/api/blacklist")
@RequiredArgsConstructor
/**
 * 黑名单控制器。
 * v3.3 职能重划：拉黑等于剥夺他人预约权，属配置主权，收归 SYS_ADMIN 独占。
 * v3.5 重写：分页回填 targetName/status；create 加完整校验（对象必选、原因必填、
 *          防重复拉黑、过期时间须晚于当前）；新增 available-users 供前端选择。
 */
@PreAuthorize("hasRole('SYS_ADMIN')")
public class BlacklistController {

    private final BlacklistMapper blacklistMapper;
    private final SysUserMapper sysUserMapper;
    private final EquipmentMapper equipmentMapper;

    /** 生效中（未过期）的黑名单子查询条件 */
    private static final String ACTIVE_SUBSQL =
            "SELECT user_id FROM blacklist WHERE type='USER' AND (expire_time IS NULL OR expire_time > NOW())";
    private static final String ACTIVE_EQUIP_SUBSQL =
            "SELECT equipment_id FROM blacklist WHERE type='EQUIPMENT' AND (expire_time IS NULL OR expire_time > NOW())";

    /** 分页查询黑名单（回填对象名称与生效状态） */
    @GetMapping
    public Result<Page<Blacklist>> page(
            @RequestParam(defaultValue = "1") int page,
            @RequestParam(defaultValue = "10") int size,
            @RequestParam(required = false) String type,
            @RequestParam(required = false) String status,
            @RequestParam(required = false) Long userId) {

        LambdaQueryWrapper<Blacklist> wrapper = new LambdaQueryWrapper<>();
        if (StringUtils.hasText(type)) wrapper.eq(Blacklist::getType, type);
        if (userId != null) wrapper.eq(Blacklist::getUserId, userId);
        if ("ACTIVE".equals(status)) {
            wrapper.and(w -> w.isNull(Blacklist::getExpireTime).or().gt(Blacklist::getExpireTime, LocalDateTime.now()));
        } else if ("EXPIRED".equals(status)) {
            wrapper.isNotNull(Blacklist::getExpireTime).le(Blacklist::getExpireTime, LocalDateTime.now());
        }
        wrapper.orderByDesc(Blacklist::getCreateTime);
        Page<Blacklist> result = blacklistMapper.selectPage(new Page<>(page, size), wrapper);
        fillTransient(result.getRecords());
        return Result.success(result);
    }

    /** 可拉黑的用户列表（排除已生效拉黑的），供前端下拉选择 */
    @GetMapping("/available-users")
    public Result<List<Map<String, Object>>> availableUsers() {
        List<SysUser> users = sysUserMapper.selectList(
                new LambdaQueryWrapper<SysUser>()
                        .notInSql(SysUser::getId, ACTIVE_SUBSQL)
                        .orderByAsc(SysUser::getId));
        List<Map<String, Object>> list = users.stream().map(u -> {
            Map<String, Object> m = new HashMap<>();
            m.put("id", u.getId());
            m.put("username", u.getUsername());
            m.put("nickname", u.getNickname());
            m.put("role", u.getRole());
            m.put("status", u.getStatus());
            return m;
        }).collect(Collectors.toList());
        return Result.success(list);
    }

    /**
     * 当前登录用户自己的「生效中」黑名单记录，供登录后弹窗提醒。
     * 方法级 @PreAuthorize 会覆盖类级的 SYS_ADMIN 限制，只需登录即可访问；
     * 且强制按当前登录人 userId 过滤，普通用户无法借此查看他人记录。
     */
    @GetMapping("/my")
    @PreAuthorize("isAuthenticated()")
    public Result<List<Blacklist>> myBlacklist() {
        Long userId = CurrentUserHolder.getCurrentUserId();
        if (userId == null) return Result.success(List.of());
        List<Blacklist> list = blacklistMapper.selectList(new LambdaQueryWrapper<Blacklist>()
                .eq(Blacklist::getType, "USER")
                .eq(Blacklist::getUserId, userId)
                .and(w -> w.isNull(Blacklist::getExpireTime).or().gt(Blacklist::getExpireTime, LocalDateTime.now()))
                .orderByDesc(Blacklist::getCreateTime));
        fillTransient(list);
        return Result.success(list);
    }

    /** 新增黑名单（校验对象必选、原因必填、防重复、过期时间合法） */
    @PostMapping
    public Result<Blacklist> create(@RequestBody Blacklist blacklist) {
        String type = blacklist.getType();
        if (!"USER".equals(type) && !"EQUIPMENT".equals(type)) {
            throw new BusinessException("对象类型必须是 USER 或 EQUIPMENT");
        }
        if (!StringUtils.hasText(blacklist.getReason())) {
            throw new BusinessException("请填写拉黑原因");
        }
        if (blacklist.getReason() != null && blacklist.getReason().length() > 500) {
            throw new BusinessException("拉黑原因不能超过 500 字");
        }
        LocalDateTime expire = blacklist.getExpireTime();
        if (expire != null && !expire.isAfter(LocalDateTime.now())) {
            throw new BusinessException("过期时间必须晚于当前时间，或留空表示永久");
        }

        if ("USER".equals(type)) {
            Long userId = blacklist.getUserId();
            if (userId == null) throw new BusinessException("请选择要拉黑的用户");
            SysUser user = sysUserMapper.selectById(userId);
            if (user == null) throw new BusinessException("用户不存在");
            blacklist.setEquipmentId(null);
            // 防重复：已生效的用户黑名单不能重复添加
            Long dup = blacklistMapper.selectCount(new LambdaQueryWrapper<Blacklist>()
                    .eq(Blacklist::getType, "USER")
                    .eq(Blacklist::getUserId, userId)
                    .and(w -> w.isNull(Blacklist::getExpireTime).or().gt(Blacklist::getExpireTime, LocalDateTime.now())));
            if (dup > 0) throw new BusinessException("该用户已在黑名单中（生效中），无需重复添加");
        } else {
            Long equipmentId = blacklist.getEquipmentId();
            if (equipmentId == null) throw new BusinessException("请选择要拉黑的设备");
            Equipment equipment = equipmentMapper.selectById(equipmentId);
            if (equipment == null) throw new BusinessException("设备不存在");
            blacklist.setUserId(null);
            Long dup = blacklistMapper.selectCount(new LambdaQueryWrapper<Blacklist>()
                    .eq(Blacklist::getType, "EQUIPMENT")
                    .eq(Blacklist::getEquipmentId, equipmentId)
                    .and(w -> w.isNull(Blacklist::getExpireTime).or().gt(Blacklist::getExpireTime, LocalDateTime.now())));
            if (dup > 0) throw new BusinessException("该设备已在黑名单中（生效中），无需重复添加");
        }

        blacklist.setCreatedBy(CurrentUserHolder.getCurrentUserId());
        blacklist.setCreateTime(LocalDateTime.now());
        blacklistMapper.insert(blacklist);
        fillTransient(List.of(blacklist));
        return Result.success("已加入黑名单", blacklist);
    }

    /** 解除黑名单（移出） */
    @DeleteMapping("/{id}")
    public Result<Void> delete(@PathVariable Long id) {
        blacklistMapper.deleteById(id);
        return Result.success("已移出黑名单", null);
    }

    /** 回填非表字段：targetName / status / createdByName */
    private void fillTransient(List<Blacklist> records) {
        if (records == null || records.isEmpty()) return;
        LocalDateTime now = LocalDateTime.now();
        List<Long> userIds = records.stream().map(Blacklist::getUserId).filter(Objects::nonNull).distinct().toList();
        List<Long> equipIds = records.stream().map(Blacklist::getEquipmentId).filter(Objects::nonNull).distinct().toList();
        List<Long> creatorIds = records.stream().map(Blacklist::getCreatedBy).filter(Objects::nonNull).distinct().toList();

        Map<Long, String> userNames = userIds.isEmpty() ? Map.of() :
                sysUserMapper.selectBatchIds(userIds).stream()
                        .collect(Collectors.toMap(SysUser::getId, u -> {
                            String nick = u.getNickname();
                            return StringUtils.hasText(nick) ? nick + " (" + u.getUsername() + ")" : u.getUsername();
                        }));
        Map<Long, String> equipNames = equipIds.isEmpty() ? Map.of() :
                equipmentMapper.selectBatchIds(equipIds).stream()
                        .collect(Collectors.toMap(Equipment::getId, Equipment::getName));
        Map<Long, String> creatorNames = creatorIds.isEmpty() ? Map.of() :
                sysUserMapper.selectBatchIds(creatorIds).stream()
                        .collect(Collectors.toMap(SysUser::getId, u -> {
                            String nick = u.getNickname();
                            return StringUtils.hasText(nick) ? nick : u.getUsername();
                        }));

        for (Blacklist b : records) {
            if ("USER".equals(b.getType()) && b.getUserId() != null) {
                b.setTargetName(userNames.getOrDefault(b.getUserId(), "未知用户#" + b.getUserId()));
            } else if ("EQUIPMENT".equals(b.getType()) && b.getEquipmentId() != null) {
                b.setTargetName(equipNames.getOrDefault(b.getEquipmentId(), "未知设备#" + b.getEquipmentId()));
            }
            b.setStatus(b.getExpireTime() == null || b.getExpireTime().isAfter(now) ? "ACTIVE" : "EXPIRED");
            if (b.getCreatedBy() != null) {
                b.setCreatedByName(creatorNames.get(b.getCreatedBy()));
            } else {
                // v3.8：created_by 为空 = 定时任务按违约规则自动拉黑
                b.setCreatedByName("系统自动");
            }
        }
    }
}
