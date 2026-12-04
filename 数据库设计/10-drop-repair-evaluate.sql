-- =============================================================================
-- 迁移脚本 10【待确认，当前不执行】：清理报修评价相关字段
-- 版本：v3.8.8
-- 日期：2026-09-17
--
-- ⚠️⚠️ 本脚本会永久删除历史评价数据，默认不执行，确认后再手工运行。⚠️⚠️
--
-- 背景：工单评价功能于 v3.8.8 下线（前端入口移除）。原因：实验器材数量多，
--       工单阅读者关心的是「修好没有」；评分既冗余，又让人误以为工单还差一步没走完
--       —— 详情页维修进度时间线上原本多出「维修完成，待用户评价」和「用户评价：N 星」两个节点。
--
-- 当前状态：**只是前端与文档下线，代码和字段都还在**。
--   保留：POST /api/repairs/{id}/evaluate 端点、RepairService#evaluate、
--        repair 表的 evaluate_score / evaluate_comment / evaluated 三列。
--
-- 彻底移除需按顺序做三件事：
--   1. 删前端 api/repair.js 里的注释残留（已完成，无函数）
--   2. 删 RepairController#evaluate 与 RepairService#evaluate 及其实现
--   3. 执行下面的 DDL 删掉三列
-- =============================================================================

USE lab_equipment;

-- =============================================================================
-- 执行前先备份（强烈建议，删列不可逆）：
--   mysqldump -uroot -p lab_equipment repair > repair_backup_before_drop_evaluate.sql
-- =============================================================================

-- 先看一眼要丢多少数据：
SELECT COUNT(*) AS evaluated_rows, ROUND(AVG(evaluate_score), 2) AS avg_score
FROM repair WHERE deleted = 0 AND evaluated = 1;

-- =============================================================================
-- 一、删除评价三列（默认注释，确认后再取消注释执行）
-- =============================================================================
-- ALTER TABLE repair DROP COLUMN evaluate_score;
-- ALTER TABLE repair DROP COLUMN evaluate_comment;
-- ALTER TABLE repair DROP COLUMN evaluated;

-- =============================================================================
-- 二、回滚脚本（需要还原时手工执行，默认注释）
--     注意：DROP COLUMN 丢的数据无法用 DDL 还原，只能从上面的备份文件恢复：
--       mysql -uroot -p lab_equipment < repair_backup_before_drop_evaluate.sql
-- =============================================================================
-- ALTER TABLE repair ADD COLUMN evaluate_score INT COMMENT '用户评分 1~5';
-- ALTER TABLE repair ADD COLUMN evaluate_comment VARCHAR(500) COMMENT '用户评价内容';
-- ALTER TABLE repair ADD COLUMN evaluated TINYINT(1) NOT NULL DEFAULT 0 COMMENT '是否已评价：0 否 / 1 是';
