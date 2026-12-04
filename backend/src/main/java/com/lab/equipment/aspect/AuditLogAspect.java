package com.lab.equipment.aspect;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.lab.equipment.common.enums.AuditAction;
import com.lab.equipment.common.enums.AuditTargetType;
import com.lab.equipment.entity.AuditLog;
import com.lab.equipment.entity.SysUser;
import com.lab.equipment.mapper.AuditLogMapper;
import com.lab.equipment.mapper.SysUserMapper;
import com.lab.equipment.security.CurrentUserHolder;
import cn.hutool.core.util.StrUtil;
import jakarta.servlet.http.HttpServletRequest;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.aspectj.lang.ProceedingJoinPoint;
import org.aspectj.lang.annotation.Around;
import org.aspectj.lang.annotation.Aspect;
import org.springframework.stereotype.Component;
import org.springframework.web.context.request.RequestContextHolder;
import org.springframework.web.context.request.ServletRequestAttributes;

import java.lang.reflect.Method;
import java.time.LocalDateTime;
import java.util.Map;

/**
 * 审计日志切面 —— 自动记录关键操作
 */
@Slf4j
@Aspect
@Component
@RequiredArgsConstructor
public class AuditLogAspect {

    private final AuditLogMapper auditLogMapper;
    private final SysUserMapper userMapper;

    /** Controller 类名 → 操作对象类型 */
    private static final Map<String, String> TARGET_TYPE_MAP = Map.of(
            "ReservationController", "RESERVATION",
            "EquipmentController", "EQUIPMENT",
            "RepairController", "REPAIR",
            "UserController", "USER",
            "AuthController", "USER",
            "BlacklistController", "BLACKLIST",
            "ReservationRulesController", "RESERVATION_RULE",
            "EquipmentCategoryController", "EQUIPMENT_CATEGORY",
            "AiKnowledgeController", "AI_KNOWLEDGE"
    );

    @Around("execution(* com.lab.equipment.controller..*.*(..))")
    public Object logAudit(ProceedingJoinPoint point) throws Throwable {
        String method = point.getSignature().toShortString();
        Long userId = CurrentUserHolder.getCurrentUserId();

        try {
            Object result = point.proceed();
            // 记录关键写操作到审计表
            if (isWriteOperation(method)) {
                saveLog(userId, method, point, result);
            }
            return result;
        } catch (Throwable t) {
            log.warn("审计日志 - 方法异常: {} - {}", method, t.getMessage());
            throw t;
        }
    }

    private boolean isWriteOperation(String method) {
        String m = method.toLowerCase();
        boolean login = m.contains("login") && m.contains("authcontroller");
        return login || m.contains("create") || m.contains("update") || m.contains("delete")
                || m.contains("approve") || m.contains("reject") || m.contains("assign")
                || m.contains("cancel") || m.contains("reschedule") || m.contains("batchcreate");
    }

    private void saveLog(Long userId, String method, ProceedingJoinPoint point, Object result) {
        try {
            String action = extractAction(method);
            String targetType = extractTargetType(point);
            Long targetId = extractTargetId(point, result);

            // 登录等操作尚未认证，操作人需要从返回值/入参里反查
            Long operatorId = resolveUserId(userId, point, result);

            AuditLog auditLog = new AuditLog();
            auditLog.setUserId(operatorId);
            auditLog.setUserName(resolveUserName(operatorId));
            auditLog.setAction(action);
            auditLog.setDetail(buildDetail(action, targetType, targetId));
            auditLog.setTargetType(targetType);
            auditLog.setTargetId(targetId);
            auditLog.setIp(getClientIp());
            auditLog.setCreateTime(LocalDateTime.now());
            auditLogMapper.insert(auditLog);
        } catch (Exception e) {
            log.warn("审计日志保存失败: {}", e.getMessage());
        }
    }

    /**
     * 解析操作人 id。
     * 登录/注册这类请求在认证之前执行，CurrentUserHolder 取不到用户，需要回溯：
     * 1) 返回值的 data.user.id（LoginVO → UserVO）
     * 2) 入参里的用户名（LoginDTO / RegisterDTO），反查用户表
     */
    private Long resolveUserId(Long userId, ProceedingJoinPoint point, Object result) {
        if (userId != null) return userId;

        Long fromResult = extractUserIdFromResult(result);
        if (fromResult != null) return fromResult;

        for (Object arg : point.getArgs()) {
            String username = tryGetString(arg, "getUsername");
            if (username == null) continue;
            try {
                SysUser user = userMapper.selectOne(
                        new LambdaQueryWrapper<SysUser>().eq(SysUser::getUsername, username).last("LIMIT 1"));
                if (user != null) return user.getId();
            } catch (Exception ignored) {
                // 查不到就跳过，不影响主流程
            }
        }
        return null;
    }

    /** Result.data 里可能挂着 user 对象（如 LoginVO.user） */
    private Long extractUserIdFromResult(Object result) {
        Object data = tryGet(result, "getData");
        if (data == null) return null;
        Long id = tryGetId(data);
        if (id != null) return id;
        return tryGetId(tryGet(data, "getUser"));
    }

    private Object tryGet(Object obj, String methodName) {
        if (obj == null) return null;
        try {
            return obj.getClass().getMethod(methodName).invoke(obj);
        } catch (Exception ignored) {
            return null;
        }
    }

    private String tryGetString(Object obj, String methodName) {
        Object value = tryGet(obj, methodName);
        return value instanceof String s && !s.isBlank() ? s : null;
    }

    /** 补操作人姓名：优先昵称，没有则回退用户名 */
    private String resolveUserName(Long userId) {
        if (userId == null) return null;
        try {
            SysUser user = userMapper.selectById(userId);
            if (user == null) return null;
            return StrUtil.isNotBlank(user.getNickname()) ? user.getNickname() : user.getUsername();
        } catch (Exception e) {
            return null;
        }
    }

    /** 补操作对象类型：按 Controller 类名映射 */
    private String extractTargetType(ProceedingJoinPoint point) {
        String simpleName = point.getSignature().getDeclaringType().getSimpleName();
        return TARGET_TYPE_MAP.get(simpleName);
    }

    /**
     * 补操作对象 id：
     * 1) 先从返回值的 data 里取（新增场景，id 由数据库生成后才有）
     * 2) 再从方法参数里取（更新/删除/审批等，id 走 @PathVariable）
     */
    private Long extractTargetId(ProceedingJoinPoint point, Object result) {
        Long id = extractIdFromResult(result);
        if (id != null) return id;

        for (Object arg : point.getArgs()) {
            if (arg instanceof Long l && l > 0) return l;
            if (arg instanceof Integer i && i > 0) return i.longValue();
            Long entityId = tryGetId(arg);
            if (entityId != null) return entityId;
        }
        return null;
    }

    /** Result.data 可能是实体（有 id）、List（批量）或 null */
    private Long extractIdFromResult(Object result) {
        if (result == null) return null;
        try {
            Method getData = result.getClass().getMethod("getData");
            return tryGetId(getData.invoke(result));
        } catch (Exception e) {
            return null;
        }
    }

    /** 反射读 getId()，任何实体/VO 通用 */
    private Long tryGetId(Object obj) {
        if (obj == null) return null;
        try {
            Method getId = obj.getClass().getMethod("getId");
            Object value = getId.invoke(obj);
            if (value instanceof Number n) return n.longValue();
        } catch (Exception ignored) {
            // 没有 getId() 方法，忽略
        }
        return null;
    }

    /** 详情写成中文可读文案：如「审批预约 #31」「修改预约规则」 */
    private String buildDetail(String action, String targetType, Long targetId) {
        String text = AuditAction.labelOf(action) + AuditTargetType.labelOf(targetType);
        return targetId != null ? text + " #" + targetId : text;
    }

    private String extractAction(String method) {
        String m = method.toLowerCase();
        if (m.contains("login")) return "LOGIN";
        if (m.contains("approve")) return "APPROVE";
        if (m.contains("reject")) return "REJECT";
        if (m.contains("create")) return "CREATE";
        if (m.contains("update")) return "UPDATE";
        if (m.contains("delete")) return "DELETE";
        if (m.contains("assign")) return "ASSIGN";
        if (m.contains("cancel")) return "CANCEL";
        if (m.contains("reschedule")) return "RESCHEDULE";
        return "OTHER";
    }

    private String getClientIp() {
        try {
            ServletRequestAttributes attrs = (ServletRequestAttributes) RequestContextHolder.getRequestAttributes();
            if (attrs != null) {
                HttpServletRequest request = attrs.getRequest();
                String ip = request.getHeader("X-Forwarded-For");
                if (ip == null || ip.isBlank()) ip = request.getRemoteAddr();
                return ip;
            }
        } catch (Exception ignored) {}
        return "unknown";
    }
}
