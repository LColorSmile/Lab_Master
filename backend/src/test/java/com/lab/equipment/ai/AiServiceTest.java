package com.lab.equipment.ai;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.lab.equipment.entity.AiKnowledge;
import com.lab.equipment.entity.Equipment;
import com.lab.equipment.mapper.EquipmentMapper;
import com.lab.equipment.mapper.RepairMapper;
import com.lab.equipment.mapper.ReservationMapper;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import java.util.List;
import java.util.Map;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class AiServiceTest {
    @Mock AiModelClient modelClient;
    @Mock AiKnowledgeRetriever knowledgeRetriever;
    @Mock AiWebSearchService webSearchService;
    @Mock EquipmentMapper equipmentMapper;
    @Mock RepairMapper repairMapper;
    @Mock ReservationMapper reservationMapper;
    AiService service;

    @BeforeEach
    void createService() {
        service = new AiService(modelClient, knowledgeRetriever, webSearchService,
                new AiResponseParser(new ObjectMapper()), equipmentMapper, repairMapper, reservationMapper);
    }

    @Test
    void presetAnswersNeedNoExternalCall() {
        String question = service.getPresets().get(0).get("question");
        assertEquals("PRESET", service.chat(question, List.of()).get("answerMode"));
        verifyNoInteractions(modelClient, knowledgeRetriever, webSearchService);
    }

    @Test
    void matchedKnowledgeKeepsSourcesAndSkipsWebSearch() {
        AiKnowledge item = new AiKnowledge();
        List<AiKnowledge> matches = List.of(item);
        List<Map<String, Object>> sources = List.of(Map.of("title", "设备手册"));
        when(knowledgeRetriever.search("验证设备校准", 3)).thenReturn(matches);
        when(knowledgeRetriever.context(matches)).thenReturn("校准说明");
        when(knowledgeRetriever.sources(matches)).thenReturn(sources);
        when(modelClient.chat(anyList())).thenReturn("根据手册完成校准");
        Map<String, Object> result = service.chat("验证设备校准", List.of());
        assertEquals("KNOWLEDGE_AI", result.get("answerMode"));
        assertEquals(sources, result.get("sources"));
        verifyNoInteractions(webSearchService);
    }

    @Test
    void unavailableModelKeepsLocalKnowledgeAnswer() {
        List<AiKnowledge> matches = List.of(new AiKnowledge());
        when(knowledgeRetriever.search("验证设备说明", 3)).thenReturn(matches);
        when(knowledgeRetriever.context(matches)).thenReturn("说明");
        when(knowledgeRetriever.fallback(matches)).thenReturn("本地知识内容");
        Map<String, Object> result = service.chat("验证设备说明", List.of());
        assertEquals("KNOWLEDGE", result.get("answerMode"));
        assertEquals("本地知识内容", result.get("reply"));
        assertEquals(false, result.get("aiPowered"));
    }

    @Test
    void webAnswerPreservesSourceAttribution() {
        List<Map<String, Object>> sources = List.of(Map.of("sourceUrl", "https://example.com/manual"));
        when(webSearchService.search("新设备手册查询")).thenReturn(
                new AiWebSearchService.WebSearchResult("网络资料摘要", sources));
        Map<String, Object> result = service.chat("新设备手册查询", List.of());
        assertEquals("WEB_SEARCH", result.get("answerMode"));
        assertEquals(sources, result.get("sources"));
        verifyNoInteractions(modelClient);
    }

    @Test
    void suggestionsParseFencedJsonAndNormalizeRealEquipmentId() {
        availableEquipment();
        when(modelClient.chat(anyList())).thenReturn("```json\n{\"equipmentSuggestions\":[{\"id\":\"9\"}]}\n```");
        Map<String, Object> result = service.suggestEquipment("验证推荐");
        Map<?, ?> suggestion = (Map<?, ?>) ((List<?>) result.get("equipmentSuggestions")).get(0);
        assertEquals(9L, suggestion.get("id"));
        assertEquals("验证设备", suggestion.get("name"));
        assertEquals(true, result.get("aiPowered"));
    }

    @Test
    void diagnosisKeepsStructuredModelOutput() {
        when(modelClient.chat(anyList())).thenReturn("```json\n{\"causes\":[{\"name\":\"电源故障\"}]}\n```");
        Map<String, Object> result = service.diagnose(null, "验证设备", "无法启动");
        assertEquals(true, result.get("aiPowered"));
        assertTrue(((Map<?, ?>) result.get("diagnosis")).containsKey("causes"));
    }

    @Test
    void resourceGroupsUseSharedParserAndRealEquipmentIds() {
        availableEquipment();
        when(modelClient.chat(anyList())).thenReturn("```json\n{\"equipmentGroups\":[{\"equipments\":[{\"id\":9}]}]}\n```");
        Map<String, Object> result = service.recommendResources("验证课程", 5);
        Map<?, ?> group = (Map<?, ?>) ((List<?>) result.get("equipmentGroups")).get(0);
        Map<?, ?> equipment = (Map<?, ?>) ((List<?>) group.get("equipments")).get(0);
        assertEquals(9L, equipment.get("id"));
        assertEquals("验证设备", equipment.get("name"));
        assertEquals(true, result.get("aiPowered"));
    }

    @Test
    void polishUsesModelTextAndMarksChanged() {
        when(modelClient.chat(anyList())).thenReturn("  使用显微镜观察细胞形态。  ");
        Map<String, Object> result = service.polishPurpose("看看细胞", null);
        assertEquals("使用显微镜观察细胞形态。", result.get("polishedText"));
        assertEquals(true, result.get("aiPowered"));
        assertEquals(true, result.get("changed"));
    }

    @Test
    void unchangedPolishDoesNotReportAChange() {
        when(modelClient.chat(anyList())).thenReturn("观察细胞");
        Map<String, Object> result = service.polishPurpose("观察细胞", 200);
        assertEquals(false, result.get("changed"));
        assertTrue(result.get("tips").toString().contains("未给出不同表述"));
    }

    @Test
    void unavailablePolishUsesHonestBasicFormatting() {
        Map<String, Object> result = service.polishPurpose("观察细胞", null);
        assertEquals("预约用途：观察细胞。", result.get("polishedText"));
        assertEquals(false, result.get("aiPowered"));
        assertEquals(true, result.get("changed"));
        assertTrue(result.get("tips").toString().contains("AI 暂不可用"));
    }

    @Test
    void blankModelResponseAlsoUsesFallback() {
        when(modelClient.chat(anyList())).thenReturn("   ");
        assertEquals(false, service.polishPurpose("观察细胞", null).get("aiPowered"));
    }

    @Test
    void repeatedBasicFormattingDoesNotNestPrefixes() {
        Map<String, Object> result = service.polishPurpose("预约用途：观察细胞。", null);
        assertEquals("预约用途：观察细胞。", result.get("polishedText"));
        assertEquals(false, result.get("changed"));
    }

    @Test
    void tooLongModelResponsePreservesOriginalWithoutTruncation() {
        when(modelClient.chat(anyList())).thenReturn("实验".repeat(101));
        Map<String, Object> result = service.polishPurpose("观察细胞", 200);
        assertEquals("观察细胞", result.get("polishedText"));
        assertEquals(false, result.get("changed"));
        assertTrue(result.get("tips").toString().contains("超过目标字数"));
    }

    @Test
    void fallbackPreservesInputAtLengthLimit() {
        String original = "细胞".repeat(100);
        assertEquals(original, service.polishPurpose(original, null).get("polishedText"));
    }

    @Test
    void invalidPolishInputDoesNotCallModel() {
        assertThrows(com.lab.equipment.common.exception.BusinessException.class, () -> service.polishPurpose(null, null));
        assertThrows(com.lab.equipment.common.exception.BusinessException.class, () -> service.polishPurpose("  ", null));
        assertThrows(com.lab.equipment.common.exception.BusinessException.class, () -> service.polishPurpose("字".repeat(201), null));
        verifyNoInteractions(modelClient);
    }

    private void availableEquipment() {
        Equipment equipment = new Equipment();
        equipment.setId(9L);
        equipment.setName("验证设备");
        equipment.setStatus("IDLE");
        when(equipmentMapper.selectList(any())).thenReturn(List.of(equipment));
    }
}
