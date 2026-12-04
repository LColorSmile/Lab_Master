package com.lab.equipment.controller;

import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.lab.equipment.common.result.Result;
import com.lab.equipment.entity.Repair;
import com.lab.equipment.service.RepairService;
import lombok.RequiredArgsConstructor;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;

import java.util.Map;

/**
 * 报修管理控制器
 */
@RestController
@RequestMapping("/api/repairs")
@RequiredArgsConstructor
public class RepairController {

    private final RepairService repairService;

    /** 分页查询（管理员看全部） */
    @GetMapping
    public Result<Page<Repair>> page(
            @RequestParam(defaultValue = "1") int page,
            @RequestParam(defaultValue = "10") int size,
            @RequestParam(required = false) Long equipmentId,
            @RequestParam(required = false) String status,
            @RequestParam(required = false) String priority) {
        return Result.success(repairService.page(page, size, equipmentId, status, priority));
    }

    /** 我的报修 */
    @GetMapping("/my")
    public Result<Page<Repair>> my(
            @RequestParam(defaultValue = "1") int page,
            @RequestParam(defaultValue = "10") int size) {
        return Result.success(repairService.myRepairs(page, size));
    }

    /** 工单详情 */
    @GetMapping("/{id}")
    public Result<Repair> detail(@PathVariable Long id) {
        return Result.success(repairService.getById(id));
    }

    /** 提交报修 */
    @PostMapping
    public Result<Repair> create(@RequestBody Repair repair) {
        return Result.success("报修提交成功", repairService.create(repair));
    }

    /** 管理员接手工单 */
    @PostMapping("/{id}/assign")
    @PreAuthorize("hasAnyRole('ADMIN', 'SYS_ADMIN')")
    public Result<Repair> assign(@PathVariable Long id) {
        return Result.success(repairService.assign(id));
    }

    /** 更新工单状态 */
    @PutMapping("/{id}/status")
    @PreAuthorize("hasAnyRole('ADMIN', 'SYS_ADMIN')")
    public Result<Repair> updateStatus(@PathVariable Long id, @RequestBody Map<String, String> body) {
        return Result.success(repairService.updateStatus(id, body.get("status"), body.get("result")));
    }

    /**
     * 用户评价（v3.8.8 起已下线，前端入口移除，端点保留待确认后再删）
     * <p>
     * 下线原因：实验器材数量多，工单阅读者关心的是「修好没有」，
     * 评分既冗余，又让人误以为工单还差一步没走完（进度时间线上原本挂着
     * 「维修完成，待用户评价」与「用户评价：N 星」两个节点）。
     * <p>
     * 若要彻底移除，需同时删除：本端点、{@code RepairService#evaluate}、
     * 其实现以及 repair 表的 evaluate_score / evaluate_comment / evaluated 三列。
     */
    @PostMapping("/{id}/evaluate")
    public Result<Repair> evaluate(@PathVariable Long id, @RequestBody Map<String, Object> body) {
        Integer score = (Integer) body.get("score");
        String comment = (String) body.get("comment");
        return Result.success("评价成功", repairService.evaluate(id, score, comment));
    }
}
