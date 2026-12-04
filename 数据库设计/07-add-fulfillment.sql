-- =============================================================================
-- 迁移脚本 07：预约履约（签到 / 签退）+ 黑名单规则配置
-- 版本：v3.8
-- 日期：2026-09-15
-- 说明：本脚本幂等，重复执行不会报错（列/表已存在时跳过）
-- =============================================================================

USE lab_equipment;

-- =============================================================================
-- 一、reservation 增加履约字段
-- =============================================================================

-- 签到时间
SET @exist = (SELECT COUNT(*) FROM information_schema.COLUMNS
              WHERE TABLE_SCHEMA = DATABASE() AND TABLE_NAME = 'reservation' AND COLUMN_NAME = 'check_in_time');
SET @sql = IF(@exist = 0,
    'ALTER TABLE reservation ADD COLUMN check_in_time DATETIME NULL COMMENT ''签到时间（在开始前 checkin_before_minutes 分钟至开始后 checkin_late_minutes 分钟内有效）'' AFTER approved_time',
    'SELECT ''skip check_in_time''');
PREPARE stmt FROM @sql; EXECUTE stmt; DEALLOCATE PREPARE stmt;

-- 签退时间
SET @exist = (SELECT COUNT(*) FROM information_schema.COLUMNS
              WHERE TABLE_SCHEMA = DATABASE() AND TABLE_NAME = 'reservation' AND COLUMN_NAME = 'check_out_time');
SET @sql = IF(@exist = 0,
    'ALTER TABLE reservation ADD COLUMN check_out_time DATETIME NULL COMMENT ''签退时间（须在结束后 checkout_window_minutes 分钟内完成）'' AFTER check_in_time',
    'SELECT ''skip check_out_time''');
PREPARE stmt FROM @sql; EXECUTE stmt; DEALLOCATE PREPARE stmt;

-- 履约状态
SET @exist = (SELECT COUNT(*) FROM information_schema.COLUMNS
              WHERE TABLE_SCHEMA = DATABASE() AND TABLE_NAME = 'reservation' AND COLUMN_NAME = 'fulfill_status');
SET @sql = IF(@exist = 0,
    'ALTER TABLE reservation ADD COLUMN fulfill_status VARCHAR(20) NOT NULL DEFAULT ''NOT_STARTED'' COMMENT ''履约状态：NOT_STARTED 待签到 / CHECKED_IN 已签到待签退 / COMPLETED 已完成 / VIOLATED 已违约'' AFTER check_out_time',
    'SELECT ''skip fulfill_status''');
PREPARE stmt FROM @sql; EXECUTE stmt; DEALLOCATE PREPARE stmt;

-- 定时扫描索引：找出「已超时但仍未签到 / 未签退」的预约
SET @exist = (SELECT COUNT(*) FROM information_schema.STATISTICS
              WHERE TABLE_SCHEMA = DATABASE() AND TABLE_NAME = 'reservation' AND INDEX_NAME = 'idx_fulfill_scan');
SET @sql = IF(@exist = 0,
    'ALTER TABLE reservation ADD KEY idx_fulfill_scan (fulfill_status, start_time, end_time)',
    'SELECT ''skip idx_fulfill_scan''');
PREPARE stmt FROM @sql; EXECUTE stmt; DEALLOCATE PREPARE stmt;

-- 该违约是否已计入过自动拉黑。
-- 作用：管理员手动移出黑名单后，只有产生「新的」违约才会再次触发拉黑；
--      否则计数一直超阈值，会出现「一解除就被立刻重新拉黑」的死锁。
SET @exist = (SELECT COUNT(*) FROM information_schema.COLUMNS
              WHERE TABLE_SCHEMA = DATABASE() AND TABLE_NAME = 'reservation' AND COLUMN_NAME = 'violation_counted');
SET @sql = IF(@exist = 0,
    'ALTER TABLE reservation ADD COLUMN violation_counted TINYINT(1) NOT NULL DEFAULT 0 COMMENT ''该违约是否已计入过自动拉黑（v3.8）'' AFTER fulfill_status',
    'SELECT ''skip violation_counted''');
PREPARE stmt FROM @sql; EXECUTE stmt; DEALLOCATE PREPARE stmt;

-- 违约统计索引：按用户统计一段时间内的违约次数
SET @exist = (SELECT COUNT(*) FROM information_schema.STATISTICS
              WHERE TABLE_SCHEMA = DATABASE() AND TABLE_NAME = 'reservation' AND INDEX_NAME = 'idx_user_violation');
SET @sql = IF(@exist = 0,
    'ALTER TABLE reservation ADD KEY idx_user_violation (user_id, fulfill_status, end_time)',
    'SELECT ''skip idx_user_violation''');
PREPARE stmt FROM @sql; EXECUTE stmt; DEALLOCATE PREPARE stmt;

-- =============================================================================
-- 二、blacklist_rules —— 黑名单规则配置表（单例，固定 id=1）
--     字段口径与 reservation_rules 保持一致，前端样式也仿照预约规则配置
-- =============================================================================

CREATE TABLE IF NOT EXISTS blacklist_rules (
    id                        INT          NOT NULL COMMENT '主键，固定为 1（单例配置）',
    checkin_before_minutes    INT          NOT NULL DEFAULT 15      COMMENT '开始前多少分钟允许签到',
    checkin_late_minutes      INT          NOT NULL DEFAULT 15      COMMENT '开始后多少分钟内仍可签到，超过即判定未签到违约',
    checkout_window_minutes   INT          NOT NULL DEFAULT 30      COMMENT '结束后多少分钟内必须签退，超过即判定未签退违约',
    violation_limit           INT          NOT NULL DEFAULT 3       COMMENT '违约次数阈值：超过该值（即第 limit+1 次）才自动拉黑',
    violation_window_days     INT          NOT NULL DEFAULT 90      COMMENT '违约统计周期（天）：0 表示不限制，统计全部历史',
    enable_auto_blacklist     TINYINT(1)   NOT NULL DEFAULT 1       COMMENT '是否启用违约自动拉黑',
    auto_blacklist_days       INT          NOT NULL DEFAULT 7       COMMENT '自动拉黑天数：0 表示永久拉黑，需管理员手动解除',
    update_time               DATETIME     NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP COMMENT '最后更新时间',
    update_by                 BIGINT                                COMMENT '最后修改人',
    PRIMARY KEY (id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COMMENT='黑名单规则配置（单例）';

-- 初始化单例记录（已存在则忽略）
INSERT IGNORE INTO blacklist_rules (id) VALUES (1);

-- =============================================================================
-- 三、回滚脚本（需要还原时手工执行，默认注释）
-- =============================================================================
-- ALTER TABLE reservation DROP INDEX idx_user_violation;
-- ALTER TABLE reservation DROP INDEX idx_fulfill_scan;
-- ALTER TABLE reservation DROP COLUMN violation_counted;
-- ALTER TABLE reservation DROP COLUMN fulfill_status;
-- ALTER TABLE reservation DROP COLUMN check_out_time;
-- ALTER TABLE reservation DROP COLUMN check_in_time;
-- DROP TABLE IF EXISTS blacklist_rules;
