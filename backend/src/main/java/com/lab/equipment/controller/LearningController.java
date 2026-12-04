package com.lab.equipment.controller;
import com.lab.equipment.service.LearningService;
import com.lab.equipment.common.result.Result;
import lombok.RequiredArgsConstructor;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;
import java.util.*;

@RestController
@RequestMapping("/api/learning")
@RequiredArgsConstructor
@PreAuthorize("isAuthenticated()")
public class LearningController {
    private final LearningService service;
    @GetMapping("/my") public Result<?> mine(){return Result.success(service.mine());}
    @PostMapping("/blacklists/{id}/start") public Result<?> start(@PathVariable long id){return Result.success(service.start(id));}
    @GetMapping("/tasks/{id}") public Result<?> detail(@PathVariable long id){return Result.success(service.detail(id));}
    @PostMapping("/tasks/{id}/articles/{articleId}") public Result<?> read(@PathVariable long id,@PathVariable long articleId,@RequestBody LearningService.Reading body){return Result.success(service.read(id,articleId,body));}
    @PostMapping("/tasks/{id}/release") public Result<?> release(@PathVariable long id){return Result.success(service.release(id));}
    @GetMapping("/course") @PreAuthorize("hasRole('SYS_ADMIN')") public Result<?> course(){return Result.success(service.course());}
    @PutMapping("/course") @PreAuthorize("hasRole('SYS_ADMIN')") public Result<?> configure(@RequestBody List<LearningService.CourseItem> body){service.configure(body);return Result.success();}
    @GetMapping("/history") @PreAuthorize("hasRole('SYS_ADMIN')") public Result<?> history(){return Result.success(service.history());}
}
