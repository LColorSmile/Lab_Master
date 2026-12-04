package com.lab.equipment.ai;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.ai.chat.model.ChatModel;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.mockito.Mockito.verifyNoInteractions;

@ExtendWith(MockitoExtension.class)
class AdminAssistantAiServiceTest {

    @Mock ChatModel chatModel;
    @InjectMocks AdminAssistantAiService service;

    @Test
    void refusesEquipmentTutorialAndUnrelatedQuestions() {
        assertEquals("OUT_OF_SCOPE", service.classify("如何使用显微镜？"));
        assertEquals("OUT_OF_SCOPE", service.classify("显微镜怎么用？"));
        assertEquals("OUT_OF_SCOPE", service.classify("设备如何维修？"));
        assertEquals("OUT_OF_SCOPE", service.classify("今天天气如何？"));
        verifyNoInteractions(chatModel);
    }

    @Test
    void unsupportedBusinessQuestionsDoNotGetUnrelatedStatistics() {
        assertEquals("UNKNOWN", service.classify("设备价格是多少？"));
        assertEquals("UNKNOWN", service.classify("预约最早能提前几天？"));
        verifyNoInteractions(chatModel);
    }

    @Test
    void keepsSupportedManagementQuestions() {
        assertEquals("VIOLATION", service.classify("有几个人违规？"));
        assertEquals("CANDIDATES", service.classify("哪些人符合拉黑规则？"));
        assertEquals("CANDIDATES", service.classify("哪些人符合拉黑规则？告诉我，他的名字"));
        assertEquals("BLACKLIST_STATUS", service.classify("黑名单里有多少人？"));
        assertEquals("BLACKLIST_RULES", service.classify("黑名单规则是什么？"));
        assertEquals("RESERVATION", service.classify("当前有多少待审批预约？"));
        assertEquals("REPAIR", service.classify("报修工单情况如何？"));
        assertEquals("EQUIPMENT", service.classify("设备状态怎么样？"));
        assertEquals("EQUIPMENT_RANKING", service.classify("最近哪些设备用的最多？"));
        assertEquals("EQUIPMENT_RANKING", service.classify("设备使用排行"));
        assertEquals("EQUIPMENT_RANKING", service.classify("预约最多的设备有哪些？"));
        verifyNoInteractions(chatModel);
    }
}
