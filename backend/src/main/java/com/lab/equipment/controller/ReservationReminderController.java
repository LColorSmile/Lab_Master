package com.lab.equipment.controller;
import com.lab.equipment.service.ReservationReminderService;
import com.lab.equipment.common.result.Result;
import lombok.RequiredArgsConstructor;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;
import java.util.Map;
@RestController
@RequestMapping("/api/reservation-reminders")
@RequiredArgsConstructor
@PreAuthorize("isAuthenticated()")
public class ReservationReminderController {
    private final ReservationReminderService service;
    @GetMapping public Result<?> upcoming(){return Result.success(service.upcoming());}
    @PostMapping("/{id}/claim") public Result<?> claim(@PathVariable long id){return Result.success(service.claim(id));}
    @PostMapping("/{id}/ack") public Result<?> ack(@PathVariable long id,@RequestBody Map<String,String> body){service.acknowledge(id,body.get("token"));return Result.success();}
}
