package com.lab.equipment.controller;

import com.lab.equipment.ai.AiService;
import com.lab.equipment.common.result.Result;
import com.lab.equipment.entity.Equipment;
import com.lab.equipment.mapper.EquipmentMapper;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import com.lab.equipment.common.exception.BusinessException;
import com.lab.equipment.entity.SysUser;
import com.lab.equipment.security.CurrentUserHolder;
import com.lab.equipment.mapper.SysUserMapper;
import org.springframework.web.bind.annotation.*;

import java.util.*;

/**
 * AI 智能服务控制器
 */
@RestController
@RequiredArgsConstructor
@Slf4j
public class AiController {

    private final AiService aiService;
    private final EquipmentMapper equipmentMapper;
    private final SysUserMapper sysUserMapper;

    /** DISABLED 用户禁止使用 AI 功能 */
    private void checkEnabled() {
        Long uid = CurrentUserHolder.getCurrentUserId();
        if (uid != null) {
            SysUser u = sysUserMapper.selectById(uid);
            if (u != null && "DISABLED".equals(u.getStatus())) {
                throw new BusinessException("账号已被禁用，无法使用 AI 智能助手功能");
            }
        }
    }

    /**
     * AI 多轮对话
     * POST /api/ai/chat
     */
    @PostMapping("/api/ai/chat")
    public Result<Map<String, Object>> chat(@RequestBody Map<String, Object> body) {
        checkEnabled();
        String message = (String) body.get("message");
        @SuppressWarnings("unchecked")
        List<Map<String, String>> history = (List<Map<String, String>>) body.get("history");
        return Result.success(aiService.chat(message, history));
    }

    /**
     * 预置问答（前端快捷按钮使用，本地直接渲染答案，不消耗 token）
     * GET /api/ai/presets
     */
    @GetMapping("/api/ai/presets")
    public Result<List<Map<String, String>>> presets() {
        // 不要求启用校验：preset 列表是公开的快捷问题
        return Result.success(aiService.getPresets());
    }

    /**
     * 预约理由润色
     * POST /api/ai/polish-purpose
     */
    @PostMapping("/api/ai/polish-purpose")
    public Result<Map<String, Object>> polishPurpose(@RequestBody Map<String, Object> body) {
        checkEnabled();
        String rawText = (String) body.get("rawText");
        Integer targetLength = (Integer) body.get("targetLength");
        return Result.success(aiService.polishPurpose(rawText, targetLength));
    }

    /**
     * 资源组合推荐
     * POST /api/ai/recommend-resources
     */
    @PostMapping("/api/ai/recommend-resources")
    public Result<Map<String, Object>> recommendResources(@RequestBody Map<String, Object> body) {
        checkEnabled();
        String requirement = (String) body.get("requirement");
        Integer participants = (Integer) body.get("participants");
        return Result.success(aiService.recommendResources(requirement, participants));
    }

    /**
     * 智能告警 —— 规则引擎 + LLM 增强（详见 AiService.computeAlerts）
     * GET /api/ai/alerts
     */
    @GetMapping("/api/ai/alerts")
    public Result<Map<String, Object>> alerts(@RequestParam(defaultValue = "30") int days) {
        checkEnabled();
        return Result.success(aiService.computeAlerts(days));
    }

    // ========== 业务内嵌 AI ==========

    /**
     * 故障智能诊断（报修页面内嵌）
     * POST /api/repairs/ai/diagnose
     */
    @PostMapping("/api/repairs/ai/diagnose")
    public Result<Map<String, Object>> diagnose(@RequestBody Map<String, Object> body) {
        checkEnabled();
        String description = body.getOrDefault("description", "").toString();
        String equipmentName = "未知设备";
        try {
            Long equipmentId = null;
            Object equipmentIdObj = body.get("equipmentId");
            if (equipmentIdObj != null) {
                try {
                    equipmentId = Long.valueOf(equipmentIdObj.toString());
                    Equipment eq = equipmentMapper.selectById(equipmentId);
                    if (eq != null) {
                        equipmentName = eq.getName() + (eq.getModel() != null ? " (" + eq.getModel() + ")" : "");
                    }
                } catch (NumberFormatException ignore) {
                    // 非法 id，忽略，当作无 id 处理
                }
            } else if (body.containsKey("equipmentName")) {
                equipmentName = body.getOrDefault("equipmentName", "未知设备").toString();
            }

            return Result.success(aiService.diagnose(equipmentId, equipmentName, description));
        } catch (Exception e) {
            log.error("AI诊断异常, equipment={}, desc={}", equipmentName, description, e);
            Map<String, Object> fallback = new HashMap<>();
            fallback.put("equipmentName", equipmentName);
            Map<String, Object> diagnosis = new HashMap<>();
            List<Map<String, Object>> causes = new ArrayList<>();
            Map<String, Object> c1 = new HashMap<>();
            c1.put("name", "电源/连接问题"); c1.put("probability", 40); c1.put("detail", "检查电源线、网线是否正常");
            causes.add(c1);
            Map<String, Object> c2 = new HashMap<>();
            c2.put("name", "传感器/控制模块异常"); c2.put("probability", 35); c2.put("detail", "内部控制板可能需要校准");
            causes.add(c2);
            Map<String, Object> c3 = new HashMap<>();
            c3.put("name", "机械磨损/老化"); c3.put("probability", 25); c3.put("detail", "建议联系专业人员检修");
            causes.add(c3);
            diagnosis.put("causes", causes);
            diagnosis.put("steps", List.of(
                    "1. 先检查设备电源、连接线是否正常",
                    "2. 记录故障现象",
                    "3. 尝试断电 30 秒后重启设备",
                    "4. 如问题持续，提交报修工单"));
            diagnosis.put("warning", "请勿自行拆解设备外壳，请联系实验室管理员");
            diagnosis.put("summary", "根据故障描述匹配到 3 种可能原因（AI 引擎降级）");
            fallback.put("diagnosis", diagnosis);
            fallback.put("aiPowered", false);
            return Result.success(fallback);
        }
    }
}
