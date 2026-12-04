-- =============================================================================
-- 融合大语言模型的实验室器材管理系统 —— 数据库初始化脚本
-- =============================================================================
-- 数据库：MySQL 8.0+
-- 字符集：utf8mb4（支持 emoji 和中文）
-- 排序规则：utf8mb4_general_ci
-- 引擎：InnoDB（支持事务、外键、行锁）
-- 版本：v1.0  日期：2026-09-07
-- =============================================================================

-- 如果数据库已存在则删除并重建（生产环境请谨慎！）
DROP DATABASE IF EXISTS lab_equipment;
CREATE DATABASE lab_equipment
  DEFAULT CHARACTER SET utf8mb4
  DEFAULT COLLATE utf8mb4_general_ci;

USE lab_equipment;

-- =============================================================================
-- 第一部分：用户与权限
-- =============================================================================

-- ---------------------------------------------------------------------------
-- 1. sys_user —— 用户表
-- ---------------------------------------------------------------------------
CREATE TABLE sys_user (
    id              BIGINT       NOT NULL AUTO_INCREMENT COMMENT '用户 ID',
    username        VARCHAR(50)  NOT NULL                 COMMENT '登录账号（唯一，不可修改）',
    password        VARCHAR(100) NOT NULL                 COMMENT 'BCrypt 加密后的密码',
    nickname        VARCHAR(50)  NOT NULL                 COMMENT '显示昵称',
    role            VARCHAR(20)  NOT NULL                 COMMENT '角色：SYS_ADMIN / ADMIN / TEACHER / STUDENT',
    email           VARCHAR(100)                          COMMENT '邮箱',
    phone           VARCHAR(20)                           COMMENT '手机号',
    avatar          VARCHAR(255)                          COMMENT '头像 URL',
    status          VARCHAR(20)  NOT NULL DEFAULT 'ACTIVE' COMMENT '状态：ACTIVE 启用 / DISABLED 禁用',
    create_time     DATETIME     NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
    update_time     DATETIME     NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP COMMENT '更新时间',
    deleted         TINYINT(1)   NOT NULL DEFAULT 0       COMMENT '逻辑删除：0 未删除 / 1 已删除',
    PRIMARY KEY (id),
    UNIQUE KEY uk_username (username),
    KEY idx_role (role),
    KEY idx_status (status)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COMMENT='系统用户表';

-- ---------------------------------------------------------------------------
-- 2. equipment_category —— 设备分类表
-- ---------------------------------------------------------------------------
CREATE TABLE equipment_category (
    id              BIGINT       NOT NULL AUTO_INCREMENT COMMENT '分类 ID',
    name            VARCHAR(50)  NOT NULL                 COMMENT '分类名称（唯一）',
    description     VARCHAR(500)                          COMMENT '分类描述',
    sort_order      INT          NOT NULL DEFAULT 0       COMMENT '排序权重（数字小的排前面）',
    create_time     DATETIME     NOT NULL DEFAULT CURRENT_TIMESTAMP,
    update_time     DATETIME     NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
    deleted         TINYINT(1)   NOT NULL DEFAULT 0,
    PRIMARY KEY (id),
    UNIQUE KEY uk_name (name)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COMMENT='设备分类表';

-- =============================================================================
-- 第二部分：设备管理
-- =============================================================================

-- ---------------------------------------------------------------------------
-- 3. equipment —— 设备表
-- ---------------------------------------------------------------------------
CREATE TABLE equipment (
    id              BIGINT       NOT NULL AUTO_INCREMENT COMMENT '设备 ID',
    name            VARCHAR(100) NOT NULL                 COMMENT '设备名称',
    model           VARCHAR(100) NOT NULL                 COMMENT '设备型号',
    category_id     BIGINT       NOT NULL                 COMMENT '分类 ID（关联 equipment_category）',
    location        VARCHAR(100)                          COMMENT '存放位置（如 A栋301）',
    purchase_date   DATE                                  COMMENT '购入日期',
    status          VARCHAR(20)  NOT NULL DEFAULT 'IDLE'   COMMENT '状态：WORKING 在用 / IDLE 闲置 / FAULT 故障 / DISABLED 停用',
    remark          VARCHAR(500)                          COMMENT '备注（维护注意事项等）',
    create_time     DATETIME     NOT NULL DEFAULT CURRENT_TIMESTAMP,
    update_time     DATETIME     NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
    deleted         TINYINT(1)   NOT NULL DEFAULT 0,
    PRIMARY KEY (id),
    KEY idx_category (category_id),
    KEY idx_status (status),
    KEY idx_name (name),
    CONSTRAINT fk_equipment_category FOREIGN KEY (category_id) REFERENCES equipment_category(id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COMMENT='设备表';

-- =============================================================================
-- 第三部分：预约管理
-- =============================================================================

-- ---------------------------------------------------------------------------
-- 4. reservation —— 预约表
-- ---------------------------------------------------------------------------
CREATE TABLE reservation (
    id                  BIGINT       NOT NULL AUTO_INCREMENT COMMENT '预约 ID',
    batch_group_id      VARCHAR(50)                          COMMENT '批量预约分组 ID（同一批次的多条预约共享，单条预约为 NULL）',
    batch_title         VARCHAR(200)                         COMMENT '批量预约标题（单条预约为 NULL）',
    equipment_id        BIGINT       NOT NULL                 COMMENT '预约的设备',
    user_id             BIGINT       NOT NULL                 COMMENT '预约人',
    start_time          DATETIME     NOT NULL                 COMMENT '预约开始时间',
    end_time            DATETIME     NOT NULL                 COMMENT '预约结束时间',
    purpose             VARCHAR(500) NOT NULL                 COMMENT '预约用途',
    original_start_time DATETIME                             COMMENT '改签前的原始开始时间（仅改签过才有值）',
    original_end_time   DATETIME                             COMMENT '改签前的原始结束时间',
    reschedule_reason   VARCHAR(500)                         COMMENT '改签原因',
    status              VARCHAR(20)  NOT NULL DEFAULT 'PENDING' COMMENT '状态：PENDING 待审批 / APPROVED 已批准 / REJECTED 已拒绝 / CANCELLED 已取消 / RESCHEDULE_PENDING 改签待审批 / EXPIRED 已过期（v3.8.5 系统自动）',
    remark              VARCHAR(500)                         COMMENT '审批备注（拒绝原因 / 取消原因）',
    approved_by         BIGINT                               COMMENT '审批人 ID',
    approved_time       DATETIME                             COMMENT '审批时间',
    check_in_time       DATETIME                             COMMENT '签到时间（v3.8）',
    check_out_time      DATETIME                             COMMENT '签退时间（v3.8）',
    fulfill_status      VARCHAR(20)  NOT NULL DEFAULT 'NOT_STARTED' COMMENT '履约状态（v3.8）：NOT_STARTED 待签到 / CHECKED_IN 已签到待签退 / COMPLETED 已完成 / VIOLATED 已违约',
    violation_counted   TINYINT(1)   NOT NULL DEFAULT 0 COMMENT '该违约是否已计入过自动拉黑（v3.8）',
    create_time         DATETIME     NOT NULL DEFAULT CURRENT_TIMESTAMP,
    update_time         DATETIME     NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
    deleted             TINYINT(1)   NOT NULL DEFAULT 0,
    PRIMARY KEY (id),
    KEY idx_equipment_time (equipment_id, start_time, end_time),  -- ⭐ 冲突检测核心索引
    KEY idx_user (user_id),
    KEY idx_status (status),
    KEY idx_batch (batch_group_id),
    KEY idx_create_time (create_time),
    KEY idx_fulfill_scan (fulfill_status, start_time, end_time),  -- ⭐ v3.8 定时扫描超时未签到/未签退
    KEY idx_user_violation (user_id, fulfill_status, end_time),   -- ⭐ v3.8 按用户统计违约次数
    CONSTRAINT fk_reservation_equipment FOREIGN KEY (equipment_id) REFERENCES equipment(id),
    CONSTRAINT fk_reservation_user FOREIGN KEY (user_id) REFERENCES sys_user(id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COMMENT='预约表';

-- =============================================================================
-- 第四部分：报修管理
-- =============================================================================

-- ---------------------------------------------------------------------------
-- 5. repair —— 报修工单表
-- ---------------------------------------------------------------------------
CREATE TABLE repair (
    id              BIGINT       NOT NULL AUTO_INCREMENT COMMENT '工单 ID',
    title           VARCHAR(100) NOT NULL                 COMMENT '工单标题（简要描述故障）',
    description     VARCHAR(1000) NOT NULL                COMMENT '详细故障描述',
    equipment_id    BIGINT       NOT NULL                 COMMENT '故障设备',
    reporter_id     BIGINT       NOT NULL                 COMMENT '报修人',
    handler_id      BIGINT                               COMMENT '处理人（管理员接单后填入，对应 ADMIN / SYS_ADMIN）',
    accept_time     DATETIME                             COMMENT '接单时间（status -> PROCESSING 时写入）',
    complete_time   DATETIME                             COMMENT '维修完成时间（status -> DONE 时写入）',
    priority        VARCHAR(20)  NOT NULL DEFAULT 'MEDIUM' COMMENT '优先级：HIGH / MEDIUM / LOW',
    status          VARCHAR(20)  NOT NULL DEFAULT 'PENDING' COMMENT '状态：PENDING / PROCESSING / DONE / CLOSED',
    images          VARCHAR(1000)                        COMMENT '故障图片 URL（多图逗号分隔）',
    ai_diagnosis    VARCHAR(2000)                        COMMENT 'AI 诊断结果（后端自动调用 AI 后保存）',
    repair_result   VARCHAR(1000)                        COMMENT '维修处理结果（管理员填）',
    -- 以下三列对应的评价功能已于 v3.8.8 下线（前端入口移除、后端端点保留未删）。
    -- 字段暂不删是为了保住历史数据；确认不需要后可连同 RepairService#evaluate 一并清理。
    evaluate_score  INT                                  COMMENT '用户评分 1~5（v3.8.8 评价功能已下线，字段保留）',
    evaluate_comment VARCHAR(500)                         COMMENT '用户评价内容（同上，保留）',
    evaluated       TINYINT(1)   NOT NULL DEFAULT 0       COMMENT '是否已评价：0 否 / 1 是（同上，保留）',
    create_time     DATETIME     NOT NULL DEFAULT CURRENT_TIMESTAMP,
    update_time     DATETIME     NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
    deleted         TINYINT(1)   NOT NULL DEFAULT 0,
    PRIMARY KEY (id),
    KEY idx_equipment (equipment_id),
    KEY idx_reporter (reporter_id),
    KEY idx_handler (handler_id),
    KEY idx_status (status),
    KEY idx_create_time (create_time),
    CONSTRAINT fk_repair_equipment FOREIGN KEY (equipment_id) REFERENCES equipment(id),
    CONSTRAINT fk_repair_reporter FOREIGN KEY (reporter_id) REFERENCES sys_user(id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COMMENT='报修工单表';

-- =============================================================================
-- 第五部分：系统管理
-- =============================================================================

-- ---------------------------------------------------------------------------
-- 6. blacklist —— 黑名单表
-- ---------------------------------------------------------------------------
CREATE TABLE blacklist (
    id              BIGINT       NOT NULL AUTO_INCREMENT,
    type            VARCHAR(20)  NOT NULL                 COMMENT '类型：USER 用户黑名单 / EQUIPMENT 设备黑名单',
    user_id         BIGINT                                COMMENT '被限制的用户（USER 类型必填；v3.5 起可空，EQUIPMENT 类型为 NULL）',
    equipment_id    BIGINT                               COMMENT '限制使用的设备（EQUIPMENT 类型时必填）',
    reason          VARCHAR(500) NOT NULL                 COMMENT '加入黑名单的原因',
    expire_time     DATETIME                             COMMENT '过期时间，NULL = 永久生效',
    create_time     DATETIME     NOT NULL DEFAULT CURRENT_TIMESTAMP,
    created_by      BIGINT                               COMMENT '操作人',
    PRIMARY KEY (id),
    KEY idx_user_active (user_id, type),                    -- ⭐ 预约时校验黑名单用
    KEY idx_equipment (equipment_id),
    KEY idx_expire (expire_time),
    CONSTRAINT fk_blacklist_user FOREIGN KEY (user_id) REFERENCES sys_user(id),
    CONSTRAINT fk_blacklist_equipment FOREIGN KEY (equipment_id) REFERENCES equipment(id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COMMENT='黑名单表';

-- ---------------------------------------------------------------------------
-- 7. audit_log —— 审计日志表
-- ---------------------------------------------------------------------------
CREATE TABLE audit_log (
    id              BIGINT       NOT NULL AUTO_INCREMENT,
    user_id         BIGINT                               COMMENT '操作人（登录外的系统操作为 NULL）',
    user_name       VARCHAR(50)                          COMMENT '操作人昵称（冗余，避免频繁 join）',
    action          VARCHAR(50)  NOT NULL                 COMMENT '操作类型枚举，如 LOGIN / CREATE_RESERVATION / EXPORT_DATA',
    target_type     VARCHAR(50)                          COMMENT '操作对象类型：RESERVATION / REPAIR / USER / BLACKLIST / RULE ...',
    target_id       BIGINT                               COMMENT '操作对象 ID',
    detail          VARCHAR(1000)                        COMMENT '操作详情（人类可读的描述）',
    ip              VARCHAR(50)                          COMMENT '操作 IP',
    create_time     DATETIME     NOT NULL DEFAULT CURRENT_TIMESTAMP,
    PRIMARY KEY (id),
    KEY idx_user (user_id),
    KEY idx_action (action),
    KEY idx_time (create_time),
    KEY idx_target (target_type, target_id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COMMENT='审计日志表';

-- ---------------------------------------------------------------------------
-- 8. reservation_rules —— 预约规则配置表（单例，固定 id=1）
-- ---------------------------------------------------------------------------
CREATE TABLE reservation_rules (
    id                      INT          NOT NULL COMMENT '主键，固定为 1（单例配置）',
    max_daily_per_user      INT          NOT NULL DEFAULT 3       COMMENT '每用户每天最多预约数',
    max_duration_hours      INT          NOT NULL DEFAULT 8       COMMENT '单次预约最长时长（小时）',
    max_days_in_advance     INT          NOT NULL DEFAULT 7       COMMENT '最早可提前多少天预约',
    min_cancel_hours        INT          NOT NULL DEFAULT 2       COMMENT '距离开始不足 N 小时不能取消',
    enable_auto_approve     TINYINT(1)   NOT NULL DEFAULT 0       COMMENT '是否开启自动审批',
    auto_approve_max_duration INT        NOT NULL DEFAULT 2       COMMENT '自动审核时长阈值（小时）：单次预约不超过该值才自动通过',
    enable_batch            TINYINT(1)   NOT NULL DEFAULT 1       COMMENT '是否允许批量预约',
    min_batch_items         INT          NOT NULL DEFAULT 2       COMMENT '单次批量预约最少条数',
    max_batch_items         INT          NOT NULL DEFAULT 10      COMMENT '单次批量预约上限',
    enable_purpose_polish   TINYINT(1)   NOT NULL DEFAULT 1       COMMENT '是否启用 AI 润色理由按钮',
    update_time             DATETIME     NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP COMMENT '最后更新时间',
    update_by               BIGINT                               COMMENT '最后修改人',
    PRIMARY KEY (id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COMMENT='预约规则配置（单例）';

-- ---------------------------------------------------------------------------
-- 8.5 blacklist_rules —— 黑名单规则配置表（单例，固定 id=1）  ⭐ v3.8
-- ---------------------------------------------------------------------------
CREATE TABLE blacklist_rules (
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

-- =============================================================================
-- 第六部分：AI 对话（可选，前端也可自行维护 history）
-- =============================================================================

-- ---------------------------------------------------------------------------
-- 9. ai_chat_session —— AI 问答会话表
-- ---------------------------------------------------------------------------
CREATE TABLE ai_chat_session (
    id              BIGINT       NOT NULL AUTO_INCREMENT,
    user_id         BIGINT       NOT NULL                 COMMENT '会话所属用户',
    title           VARCHAR(200)                         COMMENT '会话标题（AI 自动生成或用户自定义）',
    message_count   INT          NOT NULL DEFAULT 0       COMMENT '消息条数（冗余计数）',
    last_time       DATETIME     NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '最后消息时间',
    create_time     DATETIME     NOT NULL DEFAULT CURRENT_TIMESTAMP,
    PRIMARY KEY (id),
    KEY idx_user_last (user_id, last_time),
    CONSTRAINT fk_session_user FOREIGN KEY (user_id) REFERENCES sys_user(id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COMMENT='AI 问答会话';

-- ---------------------------------------------------------------------------
-- 10. ai_chat_message —— AI 会话消息表
-- ---------------------------------------------------------------------------
CREATE TABLE ai_chat_message (
    id              BIGINT       NOT NULL AUTO_INCREMENT,
    session_id      BIGINT       NOT NULL                 COMMENT '所属会话',
    role            VARCHAR(20)  NOT NULL                 COMMENT '角色：user / assistant / system',
    content         TEXT         NOT NULL                 COMMENT '消息内容',
    create_time     DATETIME     NOT NULL DEFAULT CURRENT_TIMESTAMP,
    PRIMARY KEY (id),
    KEY idx_session (session_id, create_time),
    CONSTRAINT fk_msg_session FOREIGN KEY (session_id) REFERENCES ai_chat_session(id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COMMENT='AI 会话消息';

-- ---------------------------------------------------------------------------
-- 11. ai_knowledge —— AI 本地知识库
-- ---------------------------------------------------------------------------
CREATE TABLE ai_knowledge (
    id              BIGINT       NOT NULL AUTO_INCREMENT,
    category        VARCHAR(50)  NOT NULL COMMENT 'EQUIPMENT_OPERATION / TROUBLESHOOTING / SAFETY_RULE / MAINTENANCE / REAGENT_INFO',
    title           VARCHAR(200) NOT NULL COMMENT '知识标题',
    keywords        VARCHAR(500)          COMMENT '检索关键词，逗号分隔',
    content         TEXT         NOT NULL COMMENT '经过管理员确认的知识正文',
    equipment_id    BIGINT                COMMENT '可选关联设备',
    source_name     VARCHAR(200)          COMMENT '知识来源名称',
    source_url      VARCHAR(500)          COMMENT '知识来源网址',
    enabled         TINYINT(1)   NOT NULL DEFAULT 1 COMMENT '1 启用 / 0 停用',
    create_time     DATETIME     NOT NULL DEFAULT CURRENT_TIMESTAMP,
    update_time     DATETIME     NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
    deleted         TINYINT(1)   NOT NULL DEFAULT 0,
    PRIMARY KEY (id),
    KEY idx_knowledge_category_enabled (category, enabled),
    KEY idx_knowledge_equipment (equipment_id),
    CONSTRAINT fk_knowledge_equipment FOREIGN KEY (equipment_id) REFERENCES equipment(id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COMMENT='AI 本地知识库';


-- =============================================================================
-- 初始数据
-- =============================================================================

-- ----- 10.1 插入预约规则（必须先于用户，SYS_ADMIN 更新时用到） -----
INSERT INTO reservation_rules (id) VALUES (1);

-- ----- 10.1.1 插入黑名单规则（v3.8）-----
INSERT INTO blacklist_rules (id) VALUES (1);

-- ----- 10.2 插入分类 -----
INSERT INTO equipment_category (name, description, sort_order) VALUES
    ('离心机', '各种实验室用高速/低温/台式离心机', 1),
    ('PCR 仪', '聚合酶链式反应仪器', 2),
    ('显微镜', '光学显微镜、倒置显微镜、电子显微镜', 3),
    ('光谱仪', '各类光谱分析仪器', 4),
    ('电泳设备', '核酸/蛋白质电泳仪器', 5),
    ('其他', '未分类的小型设备', 99);
-- 补充分类（显式指定 id，与线上库一致；对应 05-fix-category-id.sql）
INSERT INTO equipment_category (id, name, description, sort_order) VALUES
    (8, '培养箱', '细胞/微生物培养设备', 7),
    (9, '超净工作台', '无菌操作台面设备', 8);

-- ----- 10.3 插入示例设备 -----
INSERT INTO equipment (name, model, category_id, location, purchase_date, status, remark) VALUES
    ('高速离心机 S-3000',   'S-3000',       1, 'A栋301', '2025-03-15', 'IDLE',    '常用设备，注意定期维护'),
    ('低温离心机 L-500',    'L-500',        1, 'A栋302', '2025-06-01', 'IDLE',    '带制冷功能'),
    ('CO2 培养箱',          'C150',         8, 'B栋205', '2024-11-20', 'WORKING', '细胞培养专用'),
    ('PCR 仪 ABI 7500',     '7500 Fast',    2, 'A栋401', '2025-01-10', 'IDLE',    '实时荧光定量 PCR'),
    ('高速离心机 S-3000 B', 'S-3000',       1, 'A栋301', '2025-03-15', 'IDLE',    '备用机'),
    ('普通 PCR 仪',          'TC-5000',      2, 'A栋402', '2023-08-01', 'IDLE',    '常规 PCR 用'),
    ('倒置显微镜',           'IX73',         3, 'B栋201', '2024-05-20', 'IDLE',    '细胞观察'),
    ('电泳仪电源',           'EP-300',       5, 'A栋403', '2024-02-10', 'IDLE',    '配凝胶成像系统使用'),
    ('光学显微镜 XYZ-200',  'XYZ-200',      3, 'B栋202', '2023-12-15', 'IDLE',    '常规光学观察'),
    ('凝胶成像系统',         'GelDoc-2000',  5, 'A栋404', '2024-07-01', 'IDLE',    '与电泳仪配合'),
    ('荧光显微镜',           'BX63',         3, 'B栋203', '2025-02-28', 'IDLE',    '荧光观察'),
    ('超净工作台',           'SW-CJ-2FD',    9, 'B栋204', '2024-04-15', 'IDLE',    '无菌操作'),
    ('原子吸收光谱仪',       'AA-7000',      4, 'C栋101', '2022-10-10', 'FAULT',   '需要维修，已送厂家'),
    ('紫外可见分光光度计',   'UV-1800',      4, 'C栋102', '2023-06-05', 'IDLE',    ''),
    ('普通离心机',           'TDL-5-A',      1, 'A栋303', '2020-09-01', 'DISABLED','老旧设备，已停用');

-- ----- 10.4 插入 4 个系统用户（密码都是 123456，BCrypt 加密） -----
-- BCrypt hash of "123456": $2a$10$N.zmdr9k7uOCQb376NoUnuTJ8iAt6Z5EHsM8lE9lBOsl7iKTVKIUi
INSERT INTO sys_user (username, password, nickname, role, email, phone) VALUES
    ('admin',   '$2a$10$N.zmdr9k7uOCQb376NoUnuTJ8iAt6Z5EHsM8lE9lBOsl7iKTVKIUi', '系统管理员', 'SYS_ADMIN', 'admin@lab.com',   '13800000001'),
    ('manager', '$2a$10$N.zmdr9k7uOCQb376NoUnuTJ8iAt6Z5EHsM8lE9lBOsl7iKTVKIUi', '李管理员',   'ADMIN',     'manager@lab.com', '13800000002'),
    ('teacher', '$2a$10$N.zmdr9k7uOCQb376NoUnuTJ8iAt6Z5EHsM8lE9lBOsl7iKTVKIUi', '王老师',     'TEACHER',   'teacher@lab.com', '13800000003'),
    ('zhangsan','$2a$10$N.zmdr9k7uOCQb376NoUnuTJ8iAt6Z5EHsM8lE9lBOsl7iKTVKIUi', '张三',       'STUDENT',   'zhangsan@lab.com','13800000004');

-- ----- 10.5 插入示例预约数据 -----
INSERT INTO reservation (equipment_id, user_id, start_time, end_time, purpose, status, approved_by, approved_time) VALUES
    (1, 4, '2026-09-05 14:00:00', '2026-09-05 16:00:00', '毕业论文实验 - 蛋白质分离',           'APPROVED', 2, '2026-09-02 10:00:00'),
    (1, 4, '2026-09-06 09:00:00', '2026-09-06 11:00:00', '毕设后续实验',                        'APPROVED', 2, '2026-09-03 11:00:00'),
    (4, 4, '2026-09-08 13:00:00', '2026-09-08 15:00:00', 'PCR 扩增毕设样品',                    'PENDING',  NULL, NULL),
    (3, 2, '2026-09-10 14:00:00', '2026-09-10 17:00:00', '细胞生物学实验课（4组设备批量预约）', 'APPROVED', 2, '2026-09-01 15:00:00');

-- ----- 10.6 插入示例报修数据 -----
INSERT INTO repair (title, description, equipment_id, reporter_id, handler_id, priority, status, ai_diagnosis) VALUES
    ('高速离心机 S-3000 无法启动', '昨天还正常，今天开机没反应，指示灯不亮', 1, 4, 2, 'HIGH',     'PROCESSING', '可能原因：电源接口松动（72%）、内部控制板故障（25%）。建议先检查电源插头。'),
    ('原子吸收光谱仪送修',         '原子吸收光谱仪 AA-7000 分光器故障',       13, 4, NULL, 'MEDIUM',   'PENDING',    '建议联系厂家检修，不要自行拆解。'),
    ('PCR 仪报错 E-02',             'PCR 仪 7500 屏幕报错 E-02，查手册是温度模块异常', 4, 4, 2, 'HIGH', 'DONE', '可能原因：温度传感器接触不良（80%）。建议断电重启并检查温控模块。');

-- ----- 10.7 插入示例审计日志 -----
INSERT INTO audit_log (user_id, user_name, action, target_type, target_id, detail, ip) VALUES
    (1, '系统管理员', 'LOGIN',             NULL,          NULL, '用户 admin 登录系统',                                      '192.168.1.100'),
    (2, '李管理员',   'APPROVE_RESERVATION','RESERVATION',  1,   '审批通过预约 #1（张三 - 高速离心机 S-3000）',              '192.168.1.101'),
    (4, '张三',       'CREATE_RESERVATION', 'RESERVATION',  4,   '发起预约 #4（王老师 - CO2 培养箱 2026-09-10）',            '192.168.1.105'),
    (2, '李管理员',   'ASSIGN_REPAIR',      'REPAIR',      1,   '接手工单 #1（高速离心机 S-3000 无法启动）',                '192.168.1.101'),
    (1, '系统管理员', 'UPDATE_RULES',       'RULE',        1,   '更新预约规则：maxDaily 改为 3, autoApprove 改为 false',   '192.168.1.100'),
    (1, '系统管理员', 'CREATE_USER',        'USER',        5,   '新增用户 wumao@lab.com，角色 STUDENT',                     '192.168.1.100');
