package com.lab.equipment.controller;

import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.lab.equipment.common.result.Result;
import com.lab.equipment.entity.AiKnowledge;
import com.lab.equipment.service.AiKnowledgeService;
import lombok.RequiredArgsConstructor;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;

import java.util.Map;

/** AI 知识库管理，仅系统管理员可维护。 */
@RestController
@RequestMapping("/api/ai-knowledge")
@RequiredArgsConstructor
@PreAuthorize("hasRole('SYS_ADMIN')")
public class AiKnowledgeController {

    private final AiKnowledgeService knowledgeService;

    @GetMapping
    public Result<Page<AiKnowledge>> page(
            @RequestParam(defaultValue = "1") int page,
            @RequestParam(defaultValue = "10") int size,
            @RequestParam(required = false) String category,
            @RequestParam(required = false) String keyword,
            @RequestParam(required = false) Integer enabled) {
        return Result.success(knowledgeService.page(page, size, category, keyword, enabled));
    }

    @PostMapping
    public Result<AiKnowledge> create(@RequestBody AiKnowledge knowledge) {
        return Result.success("知识条目已创建", knowledgeService.create(knowledge));
    }

    @PutMapping("/{id}")
    public Result<AiKnowledge> update(@PathVariable Long id, @RequestBody AiKnowledge knowledge) {
        return Result.success("知识条目已更新", knowledgeService.update(id, knowledge));
    }

    @PutMapping("/{id}/enabled")
    public Result<AiKnowledge> toggle(@PathVariable Long id, @RequestBody Map<String, Integer> body) {
        return Result.success("状态已更新", knowledgeService.toggle(id, body.get("enabled")));
    }

    @DeleteMapping("/{id}")
    public Result<Void> delete(@PathVariable Long id) {
        knowledgeService.delete(id);
        return Result.success("知识条目已删除", null);
    }
}
