-- =============================================================================
-- 迁移脚本 08：报修工单时间线字段（接单时间 / 完成时间）
-- 版本：v3.8.7
-- 日期：2026-09-17
-- 说明：本脚本幂等，重复执行不会报错（列已存在时跳过）
--
-- 背景：详情页「维修进度」时间线上，「XXX 已接单，开始处理」和「维修完成，待用户评价」
--       两个节点的时间戳一直是空的 —— repair 表压根没存这两个时刻，前端读的
--       acceptTime / completeTime 后端从没返回过。
-- =============================================================================

USE lab_equipment;

-- =============================================================================
-- 一、repair 增加时间线字段
-- =============================================================================

-- 接单时间：维修员点「接单」的时刻（status -> PROCESSING 时写入）
SET @exist = (SELECT COUNT(*) FROM information_schema.COLUMNS
              WHERE TABLE_SCHEMA = DATABASE() AND TABLE_NAME = 'repair' AND COLUMN_NAME = 'accept_time');
SET @sql = IF(@exist = 0,
    'ALTER TABLE repair ADD COLUMN accept_time DATETIME NULL COMMENT ''接单时间（status -> PROCESSING 时写入）'' AFTER handler_id',
    'SELECT ''skip accept_time''');
PREPARE stmt FROM @sql; EXECUTE stmt; DEALLOCATE PREPARE stmt;

-- 维修完成时间（status -> DONE 时写入，判空保证幂等：重复点「标记完成」不刷新）
SET @exist = (SELECT COUNT(*) FROM information_schema.COLUMNS
              WHERE TABLE_SCHEMA = DATABASE() AND TABLE_NAME = 'repair' AND COLUMN_NAME = 'complete_time');
SET @sql = IF(@exist = 0,
    'ALTER TABLE repair ADD COLUMN complete_time DATETIME NULL COMMENT ''维修完成时间（status -> DONE 时写入）'' AFTER accept_time',
    'SELECT ''skip complete_time''');
PREPARE stmt FROM @sql; EXECUTE stmt; DEALLOCATE PREPARE stmt;

-- =============================================================================
-- 二、可选：历史数据回填（默认不执行）
--     现有工单的接单/完成时刻无法精确推断 —— update_time 会被评价等后续操作覆盖，
--     所以建表后历史行这两列保持 NULL，只对新产生的工单生效。
--     若接受「用最后一次更新时间近似」，再手工执行下面两句。
-- =============================================================================
-- UPDATE repair SET complete_time = update_time WHERE status IN ('DONE','CLOSED') AND complete_time IS NULL;
-- UPDATE repair SET accept_time   = update_time WHERE handler_id IS NOT NULL AND accept_time IS NULL;

-- =============================================================================
-- 三、回滚脚本（需要还原时手工执行，默认注释）
-- =============================================================================
-- UPDATE repair SET accept_time = NULL, complete_time = NULL;
-- ALTER TABLE repair DROP COLUMN complete_time;
-- ALTER TABLE repair DROP COLUMN accept_time;
