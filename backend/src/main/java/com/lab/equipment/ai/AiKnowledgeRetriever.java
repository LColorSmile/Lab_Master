package com.lab.equipment.ai;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.lab.equipment.entity.AiKnowledge;
import com.lab.equipment.mapper.AiKnowledgeMapper;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import java.util.*;

@Service
@RequiredArgsConstructor
public class AiKnowledgeRetriever {
    private final AiKnowledgeMapper aiKnowledgeMapper;

    /**
     * 轻量级知识检索。当前知识量较小，直接加载启用条目并在内存中打分，
     * 不引入向量数据库，便于本科项目部署和演示。
     */
    public List<AiKnowledge> search(String question, int limit) {
        if (question == null || question.isBlank()) return List.of();
        String normalizedQuestion = normalizeSearchText(question);
        List<AiKnowledge> enabled = aiKnowledgeMapper.selectList(
                new LambdaQueryWrapper<AiKnowledge>()
                        .eq(AiKnowledge::getEnabled, 1)
                        .orderByDesc(AiKnowledge::getUpdateTime));

        return enabled.stream()
                .map(item -> Map.entry(item, knowledgeScore(normalizedQuestion, item)))
                .filter(entry -> entry.getValue() >= 4)
                .sorted((a, b) -> Integer.compare(b.getValue(), a.getValue()))
                .limit(limit)
                .map(Map.Entry::getKey)
                .toList();
    }

    private int knowledgeScore(String question, AiKnowledge item) {
        int score = 0;
        String title = normalizeSearchText(item.getTitle());
        if (!title.isEmpty() && (question.contains(title) || title.contains(question))) score += 10;

        if (item.getKeywords() != null) {
            for (String keyword : item.getKeywords().split("[,，、;；\\s]+")) {
                String normalizedKeyword = normalizeSearchText(keyword);
                if (normalizedKeyword.length() >= 2 && question.contains(normalizedKeyword)) {
                    score += normalizedKeyword.length() >= 4 ? 6 : 4;
                }
            }
        }

        String content = normalizeSearchText(item.getContent());
        for (int i = 0; i + 2 <= question.length(); i++) {
            String pair = question.substring(i, i + 2);
            if (content.contains(pair)) score++;
        }
        return score;
    }

    private String normalizeSearchText(String text) {
        return text == null ? "" : text.toLowerCase(Locale.ROOT)
                .replaceAll("[^a-z0-9\\u4e00-\\u9fff]", "");
    }

    public String context(List<AiKnowledge> knowledgeList) {
        StringBuilder context = new StringBuilder();
        for (int i = 0; i < knowledgeList.size(); i++) {
            AiKnowledge item = knowledgeList.get(i);
            context.append("[知识库").append(i + 1).append("] ")
                    .append(item.getTitle()).append('\n')
                    .append(item.getContent()).append('\n');
            if (item.getSourceName() != null && !item.getSourceName().isBlank()) {
                context.append("来源：").append(item.getSourceName()).append('\n');
            }
        }
        return context.toString();
    }

    public String fallback(List<AiKnowledge> knowledgeList) {
        StringBuilder reply = new StringBuilder("已从本地知识库找到以下相关资料：\n\n");
        for (int i = 0; i < knowledgeList.size(); i++) {
            AiKnowledge item = knowledgeList.get(i);
            reply.append("**").append(item.getTitle()).append("** [知识库")
                    .append(i + 1).append("]\n")
                    .append(item.getContent()).append("\n\n");
        }
        return reply.toString().trim();
    }

    public List<Map<String, Object>> sources(List<AiKnowledge> knowledgeList) {
        List<Map<String, Object>> sources = new ArrayList<>();
        for (int i = 0; i < knowledgeList.size(); i++) {
            AiKnowledge item = knowledgeList.get(i);
            Map<String, Object> source = new LinkedHashMap<>();
            source.put("index", i + 1);
            source.put("title", item.getTitle());
            source.put("sourceName", item.getSourceName());
            source.put("sourceUrl", item.getSourceUrl());
            source.put("category", item.getCategory());
            sources.add(source);
        }
        return sources;
    }

}
