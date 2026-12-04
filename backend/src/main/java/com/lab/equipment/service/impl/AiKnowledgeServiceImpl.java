package com.lab.equipment.service.impl;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.lab.equipment.common.exception.BusinessException;
import com.lab.equipment.entity.AiKnowledge;
import com.lab.equipment.entity.Equipment;
import com.lab.equipment.mapper.AiKnowledgeMapper;
import com.lab.equipment.mapper.EquipmentMapper;
import com.lab.equipment.service.AiKnowledgeService;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.util.StringUtils;

import java.util.Set;

@Service
@RequiredArgsConstructor
public class AiKnowledgeServiceImpl implements AiKnowledgeService {

    private static final Set<String> CATEGORIES = Set.of(
            "EQUIPMENT_OPERATION", "TROUBLESHOOTING", "SAFETY_RULE", "MAINTENANCE", "REAGENT_INFO");

    private final AiKnowledgeMapper knowledgeMapper;
    private final EquipmentMapper equipmentMapper;

    @Override
    public Page<AiKnowledge> page(int page, int size, String category, String keyword, Integer enabled) {
        LambdaQueryWrapper<AiKnowledge> wrapper = new LambdaQueryWrapper<>();
        if (StringUtils.hasText(category)) wrapper.eq(AiKnowledge::getCategory, category.trim());
        if (enabled != null) wrapper.eq(AiKnowledge::getEnabled, enabled);
        if (StringUtils.hasText(keyword)) {
            String value = keyword.trim();
            wrapper.and(w -> w.like(AiKnowledge::getTitle, value)
                    .or().like(AiKnowledge::getKeywords, value)
                    .or().like(AiKnowledge::getContent, value));
        }
        wrapper.orderByDesc(AiKnowledge::getEnabled)
                .orderByDesc(AiKnowledge::getUpdateTime);
        return knowledgeMapper.selectPage(new Page<>(page, size), wrapper);
    }

    @Override
    @Transactional
    public AiKnowledge create(AiKnowledge knowledge) {
        normalizeAndValidate(knowledge);
        knowledge.setId(null);
        if (knowledge.getEnabled() == null) knowledge.setEnabled(1);
        knowledgeMapper.insert(knowledge);
        return knowledge;
    }

    @Override
    @Transactional
    public AiKnowledge update(Long id, AiKnowledge knowledge) {
        if (knowledgeMapper.selectById(id) == null) throw BusinessException.notFound("知识条目不存在");
        normalizeAndValidate(knowledge);
        knowledge.setId(id);
        knowledgeMapper.updateById(knowledge);
        return knowledgeMapper.selectById(id);
    }

    @Override
    @Transactional
    public void delete(Long id) {
        if (knowledgeMapper.selectById(id) == null) throw BusinessException.notFound("知识条目不存在");
        knowledgeMapper.deleteById(id);
    }

    @Override
    @Transactional
    public AiKnowledge toggle(Long id, Integer enabled) {
        AiKnowledge knowledge = knowledgeMapper.selectById(id);
        if (knowledge == null) throw BusinessException.notFound("知识条目不存在");
        if (enabled == null || (enabled != 0 && enabled != 1)) {
            throw BusinessException.badRequest("启用状态只能是 0 或 1");
        }
        knowledge.setEnabled(enabled);
        knowledgeMapper.updateById(knowledge);
        return knowledge;
    }

    private void normalizeAndValidate(AiKnowledge knowledge) {
        if (knowledge == null) throw BusinessException.badRequest("知识内容不能为空");
        if (!StringUtils.hasText(knowledge.getCategory()) || !CATEGORIES.contains(knowledge.getCategory())) {
            throw BusinessException.badRequest("知识类型不正确");
        }
        if (!StringUtils.hasText(knowledge.getTitle())) throw BusinessException.badRequest("知识标题不能为空");
        if (!StringUtils.hasText(knowledge.getContent())) throw BusinessException.badRequest("知识正文不能为空");
        if (knowledge.getTitle().trim().length() > 200) throw BusinessException.badRequest("知识标题不能超过 200 字");
        if (knowledge.getKeywords() != null && knowledge.getKeywords().length() > 500) {
            throw BusinessException.badRequest("检索关键词不能超过 500 字");
        }
        if (knowledge.getEquipmentId() != null) {
            Equipment equipment = equipmentMapper.selectById(knowledge.getEquipmentId());
            if (equipment == null) throw BusinessException.badRequest("关联设备不存在");
        }
        knowledge.setCategory(knowledge.getCategory().trim());
        knowledge.setTitle(knowledge.getTitle().trim());
        knowledge.setContent(knowledge.getContent().trim());
        if (knowledge.getKeywords() != null) knowledge.setKeywords(knowledge.getKeywords().trim());
        if (knowledge.getSourceName() != null) knowledge.setSourceName(knowledge.getSourceName().trim());
        if (knowledge.getSourceUrl() != null) knowledge.setSourceUrl(knowledge.getSourceUrl().trim());
    }
}
