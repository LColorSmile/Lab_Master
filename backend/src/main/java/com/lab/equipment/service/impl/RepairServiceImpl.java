package com.lab.equipment.service.impl;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.lab.equipment.common.exception.BusinessException;
import com.lab.equipment.common.util.PermissionUtils;
import com.lab.equipment.entity.Equipment;
import com.lab.equipment.entity.Repair;
import com.lab.equipment.entity.SysUser;
import com.lab.equipment.mapper.BlacklistMapper;
import com.lab.equipment.mapper.EquipmentMapper;
import com.lab.equipment.mapper.RepairMapper;
import com.lab.equipment.mapper.SysUserMapper;
import com.lab.equipment.security.CurrentUserHolder;
import com.lab.equipment.service.RepairService;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Isolation;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.util.StringUtils;

import java.time.LocalDateTime;
import java.util.*;
import java.util.stream.Collectors;

@Slf4j
@Service
@RequiredArgsConstructor
public class RepairServiceImpl implements RepairService {

    private final RepairMapper repairMapper;
    private final EquipmentMapper equipmentMapper;
    private final SysUserMapper sysUserMapper;
    private final BlacklistMapper blacklistMapper;

    @Override
    public Page<Repair> page(int page, int size, Long equipmentId, String status, String priority) {
        LambdaQueryWrapper<Repair> wrapper = new LambdaQueryWrapper<>();
        if (equipmentId != null) wrapper.eq(Repair::getEquipmentId, equipmentId);
        if (StringUtils.hasText(status)) wrapper.eq(Repair::getStatus, status);
        if (StringUtils.hasText(priority)) wrapper.eq(Repair::getPriority, priority);
        // 角色隔离：非管理员强制只看自己提交的报修
        if (!isAdmin()) {
            wrapper.eq(Repair::getReporterId, CurrentUserHolder.getCurrentUserId());
        }
        wrapper.orderByDesc(Repair::getCreateTime);
        Page<Repair> result = repairMapper.selectPage(new Page<>(page, size), wrapper);
        fillNames(result.getRecords());
        return result;
    }

    /** 管理员判定统一走 PermissionUtils，避免角色字面量散落业务代码 */
    private boolean isAdmin() {
        return PermissionUtils.isAdmin();
    }

    @Override
    public Page<Repair> myRepairs(int page, int size) {
        Long userId = CurrentUserHolder.getCurrentUserId();
        LambdaQueryWrapper<Repair> wrapper = new LambdaQueryWrapper<>();
        wrapper.eq(Repair::getReporterId, userId);
        wrapper.orderByDesc(Repair::getCreateTime);
        Page<Repair> result = repairMapper.selectPage(new Page<>(page, size), wrapper);
        fillNames(result.getRecords());
        return result;
    }

    @Override
    public Repair getById(Long id) {
        Repair repair = repairMapper.selectById(id);
        if (repair == null) throw BusinessException.notFound("工单不存在");
        PermissionUtils.requireOwnerOrAdmin(repair.getReporterId());
        fillNames(Collections.singletonList(repair));
        return repair;
    }

    @Override
    @Transactional
    public Repair create(Repair repair) {
        Long userId = CurrentUserHolder.getCurrentUserId();

        // 用户状态检查：DISABLED 禁止报修
        SysUser u = sysUserMapper.selectById(userId);
        if (u != null && "DISABLED".equals(u.getStatus())) {
            throw new BusinessException("您的账号已被管理员禁用，无法进行报修操作，请联系管理员");
        }

        if (repair.getEquipmentId() == null || equipmentMapper.lockEquipment(repair.getEquipmentId()) == null) {
            throw BusinessException.notFound("报修设备不存在");
        }
        repair.setReporterId(userId);
        repair.setStatus("PENDING");
        repair.setEvaluated(0);
        repairMapper.insert(repair);

        // 自动把设备状态改为 FAULT
        Equipment equipment = equipmentMapper.selectById(repair.getEquipmentId());
        if (equipment != null) {
            equipment.setStatus("FAULT");
            equipmentMapper.updateById(equipment);
        }

        log.info("创建报修工单: id={}, equipmentId={}", repair.getId(), repair.getEquipmentId());
        return repair;
    }

    @Override
    @Transactional
    public Repair assign(Long id) {
        Repair repair = getById(id);
        if (!"PENDING".equals(repair.getStatus())) {
            throw BusinessException.badStatus("工单已被处理");
        }
        repair.setStatus("PROCESSING");
        repair.setHandlerId(CurrentUserHolder.getCurrentUserId());
        repair.setAcceptTime(LocalDateTime.now());
        repairMapper.updateById(repair);
        // handlerId 是刚写进去的，getById 时它还为空，这里补填一次，
        // 否则接口返回的 handlerName 仍是 null，前端「维修员」照样显示未分配
        fillNames(Collections.singletonList(repair));
        log.info("接手工单: id={}", id);
        return repair;
    }

    @Override
    @Transactional(isolation = Isolation.READ_COMMITTED)
    public Repair updateStatus(Long id, String status, String result) {
        Repair repair = getById(id);
        repair.setStatus(status);
        // 详情页的「接单处理」走的是本接口，不像 assign() 会写 handler_id。
        // 不在这里补记处理人，工单会一直是「已接单但维修员未分配」的畸形状态。
        if ("PROCESSING".equals(status)) {
            if (repair.getHandlerId() == null) {
                repair.setHandlerId(CurrentUserHolder.getCurrentUserId());
            }
            if (repair.getAcceptTime() == null) {
                repair.setAcceptTime(LocalDateTime.now());
            }
        }
        // 标记完成时补记完成时间。判空是为了幂等：重复点「标记完成」不该把时间刷成最后一次点击
        if ("DONE".equals(status) && repair.getCompleteTime() == null) {
            repair.setCompleteTime(LocalDateTime.now());
        }
        if (StringUtils.hasText(result)) {
            repair.setRepairResult(result);
        }
        if ("DONE".equals(status)) equipmentMapper.lockEquipment(repair.getEquipmentId());
        repairMapper.updateById(repair);
        // 设备锁使同设备完工串行；READ_COMMITTED 保证等待锁后能看见前一笔完工，
        // 避免旧快照把已经完成的另一张工单仍统计为待处理。
        if ("DONE".equals(status)) {
            Long openRepairs = repairMapper.selectCount(new LambdaQueryWrapper<Repair>()
                    .eq(Repair::getEquipmentId, repair.getEquipmentId())
                    .in(Repair::getStatus, "PENDING", "PROCESSING"));
            if (openRepairs != null && openRepairs == 0) {
                Equipment equipment = equipmentMapper.selectById(repair.getEquipmentId());
                if (equipment != null && "FAULT".equals(equipment.getStatus())) {
                    equipment.setStatus("IDLE");
                    equipmentMapper.updateById(equipment);
                }
            }
        }
        fillNames(Collections.singletonList(repair));
        return repair;
    }

    @Override
    @Transactional
    public Repair evaluate(Long id, Integer score, String comment) {
        Repair repair = getById(id);
        if (!"DONE".equals(repair.getStatus()) && !"CLOSED".equals(repair.getStatus())) {
            throw BusinessException.badStatus("工单未完成，无法评价");
        }
        if (repair.getEvaluated() == 1) {
            throw BusinessException.badStatus("已评价过");
        }
        repair.setEvaluateScore(score);
        repair.setEvaluateComment(comment);
        repair.setEvaluated(1);
        repairMapper.updateById(repair);
        return repair;
    }

    /**
     * 批量填充 Repair 的 equipmentName / reporterName / handlerName
     */
    private void fillNames(List<Repair> records) {
        if (records == null || records.isEmpty()) return;

        Set<Long> equipIds = records.stream()
                .map(Repair::getEquipmentId).filter(Objects::nonNull).collect(Collectors.toSet());
        Set<Long> userIds = new HashSet<>();
        records.forEach(r -> {
            if (r.getReporterId() != null) userIds.add(r.getReporterId());
            if (r.getHandlerId() != null) userIds.add(r.getHandlerId());
        });

        Map<Long, String> equipNameMap = new HashMap<>();
        if (!equipIds.isEmpty()) {
            equipmentMapper.selectBatchIds(equipIds).forEach(e -> equipNameMap.put(e.getId(), e.getName()));
        }
        Map<Long, String> userNameMap = new HashMap<>();
        if (!userIds.isEmpty()) {
            sysUserMapper.selectBatchIds(userIds).forEach(u -> userNameMap.put(u.getId(), u.getNickname()));
        }

        for (Repair r : records) {
            r.setEquipmentName(equipNameMap.getOrDefault(r.getEquipmentId(), ""));
            r.setReporterName(userNameMap.getOrDefault(r.getReporterId(), ""));
            if (r.getHandlerId() != null) {
                r.setHandlerName(userNameMap.getOrDefault(r.getHandlerId(), ""));
            }
        }
    }
}
