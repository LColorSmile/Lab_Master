package com.lab.equipment.service;

import com.lab.equipment.ai.AdminAssistantAiService;
import com.lab.equipment.common.exception.BusinessException;
import com.lab.equipment.entity.*;
import com.lab.equipment.mapper.*;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.core.context.SecurityContextHolder;

import java.util.List;
import java.util.Map;
import java.math.BigDecimal;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class AdminAssistantServiceTest {

    @Mock AdminAssistantAiService ai;
    @Mock AdminAssistantMapper assistantMapper;
    @Mock SysUserMapper userMapper;
    @Mock ReservationMapper reservationMapper;
    @Mock RepairMapper repairMapper;
    @Mock EquipmentMapper equipmentMapper;
    @Mock BlacklistMapper blacklistMapper;
    @Mock BlacklistRulesMapper rulesMapper;
    @Mock AuditLogMapper auditLogMapper;
    @InjectMocks AdminAssistantService service;

    @BeforeEach
    void login() {
        SecurityContextHolder.getContext().setAuthentication(new UsernamePasswordAuthenticationToken(
                1L, null, List.of(new SimpleGrantedAuthority("ROLE_ADMIN"))));
        SysUser operator = new SysUser();
        operator.setId(1L);
        operator.setRole("ADMIN");
        operator.setStatus("ACTIVE");
        operator.setUsername("manager");
        when(userMapper.selectById(1L)).thenReturn(operator);
    }

    @AfterEach
    void logout() {
        SecurityContextHolder.clearContext();
    }

    @Test
    void violationAnswerUsesDatabaseCounts() {
        when(ai.classify("有几个人违规？")).thenReturn("VIOLATION");
        when(reservationMapper.selectCount(any())).thenReturn(4L);
        when(assistantMapper.countViolationUsers(any(), any())).thenReturn(2L);

        Map<String, Object> answer = service.ask("有几个人违规？", 30);

        assertEquals(Map.of("users", 2L, "records", 4L), answer.get("metrics"));
        assertTrue(((String) answer.get("reply")).contains("2 人"));
        verifyNoInteractions(blacklistMapper, auditLogMapper);
    }

    @Test
    void revokedAdminCannotUseAssistant() {
        SysUser teacher = new SysUser();
        teacher.setId(1L);
        teacher.setRole("TEACHER");
        teacher.setStatus("ACTIVE");
        when(userMapper.selectById(1L)).thenReturn(teacher);

        assertThrows(BusinessException.class, () -> service.ask("有几个人违规？", 30));
        verifyNoInteractions(ai, reservationMapper, assistantMapper);
    }

    @Test
    void modelUnavailableIsReportedWithoutQueryingDatabase() {
        when(ai.classify("请分析管理趋势")).thenReturn("AI_UNAVAILABLE");

        Map<String, Object> answer = service.ask("请分析管理趋势", 30);

        assertTrue(((String) answer.get("reply")).contains("模型暂时无法连接"));
        assertEquals("功能说明", answer.get("source"));
        verifyNoInteractions(reservationMapper, assistantMapper, blacklistMapper);
    }

    @Test
    void outOfScopeQuestionNeverQueriesBusinessData() {
        when(ai.classify("如何使用显微镜？")).thenReturn("OUT_OF_SCOPE");

        Map<String, Object> answer = service.ask("如何使用显微镜？", 30);

        assertEquals("OUT_OF_SCOPE", answer.get("intent"));
        assertEquals("功能说明", answer.get("source"));
        assertTrue(((String) answer.get("reply")).contains("只处理管理员职责内"));
        verifyNoInteractions(reservationMapper, assistantMapper, repairMapper, equipmentMapper, blacklistMapper);
    }

    @Test
    void activeBlacklistCountIsNotCandidateCount() {
        when(ai.classify("黑名单里有多少人？")).thenReturn("BLACKLIST_STATUS");
        when(assistantMapper.countActiveBlacklistUsers(any())).thenReturn(2L);

        Map<String, Object> answer = service.ask("黑名单里有多少人？", 30);

        assertEquals(Map.of("activeUsers", 2L), answer.get("metrics"));
        assertTrue(((String) answer.get("reply")).contains("生效中的黑名单"));
        verify(assistantMapper, never()).findCandidates(any(), any(), anyInt());
    }

    @Test
    void candidateAnswerIncludesNameAndAccount() {
        String question = "哪些人符合拉黑规则？告诉我，他的名字";
        when(ai.classify(question)).thenReturn("CANDIDATES");
        when(rulesMapper.selectById(1)).thenReturn(rules());
        AdminAssistantMapper.Candidate candidate = new AdminAssistantMapper.Candidate();
        candidate.setUserId(26L);
        candidate.setUsername("test_blacklist_20261009");
        candidate.setNickname("拉黑候选测试用户");
        candidate.setViolationCount(4L);
        candidate.setNewViolationCount(4L);
        when(assistantMapper.findCandidates(any(), any(), anyInt())).thenReturn(List.of(candidate));

        Map<String, Object> answer = service.ask(question, 30);

        String reply = (String) answer.get("reply");
        assertTrue(reply.contains("拉黑候选测试用户"));
        assertTrue(reply.contains("test_blacklist_20261009"));
        assertTrue(reply.contains("违约 4 次"));
        verifyNoInteractions(blacklistMapper, auditLogMapper);
    }

    @Test
    void blacklistRulesComeFromCurrentConfiguration() {
        when(ai.classify("黑名单规则是什么？")).thenReturn("BLACKLIST_RULES");
        when(rulesMapper.selectById(1)).thenReturn(rules());

        Map<String, Object> answer = service.ask("黑名单规则是什么？", 30);

        assertTrue(((String) answer.get("reply")).contains("超过 3 次"));
        assertEquals(90, ((Map<?, ?>) answer.get("metrics")).get("windowDays"));
    }

    @Test
    void equipmentRankingUsesCompletedCheckInHours() {
        when(ai.classify("最近哪些设备用的最多？")).thenReturn("EQUIPMENT_RANKING");
        when(assistantMapper.findEquipmentUsage(any(), any(), eq(false)))
                .thenReturn(List.of(usage("显微镜", 2, "3.5", 4, 1)));

        Map<String, Object> answer = service.ask("最近哪些设备用的最多？", 30);

        assertEquals("ACTUAL_USAGE", answer.get("rankingBasis"));
        assertTrue(((String) answer.get("reply")).contains("显微镜：3.5 小时"));
        assertTrue(((String) answer.get("reply")).contains("完成签到、签退"));
    }

    @Test
    void equipmentRankingLabelsBookingsWhenActualUsageMissing() {
        when(ai.classify("最近哪些设备用的最多？")).thenReturn("EQUIPMENT_RANKING");
        when(assistantMapper.findEquipmentUsage(any(), any(), eq(false)))
                .thenReturn(List.of(usage("离心机", 0, "0.0", 4, 4)));

        Map<String, Object> answer = service.ask("最近哪些设备用的最多？", 30);

        assertEquals("APPROVED_RESERVATIONS", answer.get("rankingBasis"));
        assertTrue(((String) answer.get("reply")).contains("无法判断哪些设备实际用得最多"));
        assertTrue(((String) answer.get("reply")).contains("4 次违约"));
    }

    @Test
    void changedRulePreventsBlacklistWrite() {
        when(userMapper.lockUser(2L)).thenReturn(2L);
        when(userMapper.selectById(2L)).thenReturn(student());
        when(rulesMapper.selectById(1)).thenReturn(rules());
        when(reservationMapper.selectCount(any())).thenReturn(3L, 1L);

        assertThrows(BusinessException.class, () -> service.confirmBlacklist(2L, "127.0.0.1"));

        verify(blacklistMapper, never()).insert(any(Blacklist.class));
        verifyNoInteractions(auditLogMapper);
    }

    @Test
    void confirmedCandidateIsWrittenAndAudited() {
        when(userMapper.lockUser(2L)).thenReturn(2L);
        when(userMapper.selectById(2L)).thenReturn(student());
        when(rulesMapper.selectById(1)).thenReturn(rules());
        when(reservationMapper.selectCount(any())).thenReturn(4L, 2L);
        when(blacklistMapper.selectCount(any())).thenReturn(0L);
        when(blacklistMapper.insert(any(Blacklist.class))).thenAnswer(invocation -> {
            Blacklist entry = invocation.getArgument(0);
            entry.setId(42L);
            return 1;
        });

        Map<String, Object> result = service.confirmBlacklist(2L, "127.0.0.1");

        assertEquals(42L, result.get("blacklistId"));
        ArgumentCaptor<Blacklist> blacklist = ArgumentCaptor.forClass(Blacklist.class);
        verify(blacklistMapper).insert(blacklist.capture());
        assertEquals(1L, blacklist.getValue().getCreatedBy());
        assertNotNull(blacklist.getValue().getExpireTime());
        ArgumentCaptor<AuditLog> audit = ArgumentCaptor.forClass(AuditLog.class);
        verify(auditLogMapper).insert(audit.capture());
        assertEquals("BLACKLIST", audit.getValue().getTargetType());
        assertEquals(42L, audit.getValue().getTargetId());
        assertEquals(1L, audit.getValue().getUserId());
    }

    private SysUser student() {
        SysUser user = new SysUser();
        user.setId(2L);
        user.setRole("STUDENT");
        user.setStatus("ACTIVE");
        return user;
    }

    private BlacklistRules rules() {
        BlacklistRules rules = new BlacklistRules();
        rules.setViolationLimit(3);
        rules.setViolationWindowDays(90);
        rules.setAutoBlacklistDays(7);
        return rules;
    }

    private AdminAssistantMapper.EquipmentUsage usage(String name, long completed, String hours,
                                                       long approved, long violated) {
        AdminAssistantMapper.EquipmentUsage row = new AdminAssistantMapper.EquipmentUsage();
        row.setEquipmentId(1L);
        row.setEquipmentName(name);
        row.setCompletedCount(completed);
        row.setActualHours(new BigDecimal(hours));
        row.setApprovedCount(approved);
        row.setViolatedCount(violated);
        return row;
    }
}
