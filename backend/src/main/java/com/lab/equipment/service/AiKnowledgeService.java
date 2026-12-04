package com.lab.equipment.service;

import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.lab.equipment.entity.AiKnowledge;

public interface AiKnowledgeService {

    Page<AiKnowledge> page(int page, int size, String category, String keyword, Integer enabled);

    AiKnowledge create(AiKnowledge knowledge);

    AiKnowledge update(Long id, AiKnowledge knowledge);

    void delete(Long id);

    AiKnowledge toggle(Long id, Integer enabled);
}
