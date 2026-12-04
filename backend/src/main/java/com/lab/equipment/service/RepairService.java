package com.lab.equipment.service;

import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.lab.equipment.entity.Repair;

public interface RepairService {

    /** 分页查询 */
    Page<Repair> page(int page, int size, Long equipmentId, String status, String priority);

    /** 我的报修 */
    Page<Repair> myRepairs(int page, int size);

    /** 报修详情 */
    Repair getById(Long id);

    /** 提交报修 */
    Repair create(Repair repair);

    /** 管理员接手工单 */
    Repair assign(Long id);

    /** 更新工单状态 */
    Repair updateStatus(Long id, String status, String result);

    /** 用户评价 */
    Repair evaluate(Long id, Integer score, String comment);
}
