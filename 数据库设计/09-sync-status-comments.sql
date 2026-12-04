-- =============================================================================
-- 迁移脚本 09：同步状态枚举的列注释
-- 版本：v3.8.7
-- 日期：2026-09-17
-- 说明：只改 COLUMN_COMMENT，不动数据、不改类型，重复执行结果一致
--
-- 背景：v3.8.5 给预约加了 EXPIRED（时段已过未审批 → 系统自动置为终态），
--       但 reservation.status 的列注释还停在旧枚举，看表结构的人会以为只有 5 种状态。
--       status 是 varchar(20)，加枚举值不需要改类型，这里只补注释。
-- =============================================================================

USE lab_equipment;

-- =============================================================================
-- 一、reservation.status 注释补 EXPIRED
-- =============================================================================

ALTER TABLE reservation
    MODIFY COLUMN status VARCHAR(20) NOT NULL DEFAULT 'PENDING'
    COMMENT '状态：PENDING 待审批 / APPROVED 已批准 / REJECTED 已拒绝 / CANCELLED 已取消 / RESCHEDULE_PENDING 改签待审批 / EXPIRED 已过期（v3.8.5 系统自动）';

-- =============================================================================
-- 二、回滚脚本（需要还原时手工执行，默认注释）
-- =============================================================================
-- ALTER TABLE reservation
--     MODIFY COLUMN status VARCHAR(20) NOT NULL DEFAULT 'PENDING'
--     COMMENT '状态：PENDING 待审批 / APPROVED 已批准 / REJECTED 已拒绝 / CANCELLED 已取消';
