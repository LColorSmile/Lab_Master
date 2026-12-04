-- 增量迁移：保留现有业务数据。新库先执行 01-init.sql，再执行本文件。
USE lab_equipment;
CREATE TABLE IF NOT EXISTS learning_course (
 knowledge_id BIGINT PRIMARY KEY,
 required_seconds INT NOT NULL DEFAULT 60,
 position_no INT NOT NULL DEFAULT 0
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4;
CREATE TABLE IF NOT EXISTS blacklist_learning (
 id BIGINT PRIMARY KEY AUTO_INCREMENT,
 blacklist_id BIGINT NOT NULL UNIQUE,
 user_id BIGINT NOT NULL,
 original_expire_time DATETIME NOT NULL,
 original_reason VARCHAR(500) NOT NULL,
 created_at DATETIME NOT NULL,
 released_at DATETIME NULL,
 active_article_id BIGINT NULL,
 session_token VARCHAR(36) NULL,
 heartbeat_at DATETIME(3) NULL,
 INDEX idx_learning_user(user_id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4;
CREATE TABLE IF NOT EXISTS blacklist_learning_article (
 task_id BIGINT NOT NULL,
 knowledge_id BIGINT NOT NULL,
 title VARCHAR(200) NOT NULL,
 content LONGTEXT NOT NULL,
 required_seconds INT NOT NULL,
 read_seconds INT NOT NULL DEFAULT 0,
 confirmed_at DATETIME NULL,
 PRIMARY KEY(task_id, knowledge_id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4;
CREATE TABLE IF NOT EXISTS reservation_reminder (
 reservation_id BIGINT NOT NULL,
 start_time DATETIME NOT NULL,
 user_id BIGINT NOT NULL,
 claim_token VARCHAR(36) NULL,
 lease_until DATETIME NULL,
 acknowledged_at DATETIME NULL,
 PRIMARY KEY(reservation_id,start_time),
 INDEX idx_reminder_user(user_id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4;
-- 学习文章需系统管理员在「学习内容配置」中明确指定；不自动公开其他知识。
