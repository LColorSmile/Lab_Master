package com.lab.equipment.controller;

import com.lab.equipment.common.result.Result;
import com.lab.equipment.common.exception.BusinessException;
import com.lab.equipment.service.AdminAssistantService;
import jakarta.servlet.http.HttpServletRequest;
import lombok.RequiredArgsConstructor;
import org.springframework.http.converter.HttpMessageNotReadableException;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;

import java.util.Map;

@RestController
@RequestMapping("/api/admin-assistant")
@RequiredArgsConstructor
@PreAuthorize("hasAnyRole('ADMIN', 'SYS_ADMIN')")
public class AdminAssistantController {

    private final AdminAssistantService service;

    public record AskRequest(String question, Integer days) {}

    @PostMapping("/ask")
    public Result<Map<String, Object>> ask(@RequestBody AskRequest request) {
        if (request == null) throw BusinessException.paramError("请输入问题和统计范围");
        return Result.success(service.ask(request.question(), request.days() == null ? 30 : request.days()));
    }

    @ExceptionHandler(HttpMessageNotReadableException.class)
    public Result<?> invalidBody(HttpMessageNotReadableException ignored) {
        return Result.paramError("请求内容格式错误");
    }

    @GetMapping("/candidates")
    public Result<Map<String, Object>> candidates() {
        return Result.success(service.candidates());
    }

    @PostMapping("/candidates/{userId}/blacklist")
    public Result<Map<String, Object>> confirmBlacklist(@PathVariable Long userId, HttpServletRequest request) {
        return Result.success("已加入黑名单", service.confirmBlacklist(userId, request.getRemoteAddr()));
    }
}
