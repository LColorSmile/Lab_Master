-- =============================================================================
-- 补充数据脚本 - 根据添加数据.txt
-- =============================================================================

USE lab_equipment;

SET FOREIGN_KEY_CHECKS = 0;

-- =============================================================================
-- 1. 更新/添加分类
-- =============================================================================
UPDATE equipment_category SET name = 'PCR仪', description = '梯度/荧光定量PCR仪' WHERE id = 2;
UPDATE equipment_category SET name = '电泳仪', description = '核酸/蛋白电泳系统' WHERE id = 5;
UPDATE equipment_category SET description = '高速/冷冻/台式离心机' WHERE id = 1;
UPDATE equipment_category SET description = '倒置/荧光/体视显微镜' WHERE id = 3;

INSERT IGNORE INTO equipment_category (name, description, sort_order) VALUES
('培养箱', '恒温/二氧化碳/振荡培养箱', 5),
('超净工作台', '单人/双人超净台', 6),
('冰箱', '超低温/-20℃/4℃医用冰箱', 7);

-- =============================================================================
-- 2. 添加新用户（李四、王五）
-- BCrypt hash of "123456": $2a$10$N.zmdr9k7uOCQb376NoUnuTJ8iAt6Z5EHsM8lE9lBOsl7iKTVKIUi
-- =============================================================================
INSERT IGNORE INTO sys_user (username, password, nickname, role, email, phone) VALUES
('lisi',   '$2a$10$N.zmdr9k7uOCQb376NoUnuTJ8iAt6Z5EHsM8lE9lBOsl7iKTVKIUi', '李四',   'STUDENT', 'lisi@lab.com',   '13800000005'),
('wangwu', '$2a$10$N.zmdr9k7uOCQb376NoUnuTJ8iAt6Z5EHsM8lE9lBOsl7iKTVKIUi', '王五',   'TEACHER', 'wangwu@lab.com', '13800000006');

-- =============================================================================
-- 3. 批量添加设备（文档中25台，去重后添加）
-- 使用子查询匹配分类ID
-- =============================================================================

-- 3.1 离心机（category_id 子查询匹配名称）
INSERT IGNORE INTO equipment (name, model, category_id, location, purchase_date, status, remark) VALUES
('高速冷冻离心机',     'Eppendorf 5810 R',      (SELECT id FROM (SELECT id FROM equipment_category WHERE name='离心机') t), 'A101-1', '2025-03-10', 'WORKING', '日常教学主力机型'),
('台式微量离心机',     'Thermo Pico 21',        (SELECT id FROM (SELECT id FROM equipment_category WHERE name='离心机') t), 'A101-2', '2024-11-05', 'IDLE',    '备用设备'),
('大容量落地离心机',   'Beckman Avanti J-26S',  (SELECT id FROM (SELECT id FROM equipment_category WHERE name='离心机') t), 'A102',   '2023-08-15', 'FAULT',   '转子故障，待维修'),
('小型掌上离心机',     'Labnet C2500',          (SELECT id FROM (SELECT id FROM equipment_category WHERE name='离心机') t), 'A101-3', '2025-06-20', 'WORKING', '学生自助使用');

-- 3.2 PCR仪
INSERT IGNORE INTO equipment (name, model, category_id, location, purchase_date, status, remark) VALUES
('荧光定量PCR仪',     'Bio-Rad CFX96',         (SELECT id FROM (SELECT id FROM equipment_category WHERE name='PCR仪') t), 'B201-1', '2025-01-12', 'WORKING', '核心设备，需预约'),
('普通梯度PCR仪',     'Eppendorf Mastercycler',(SELECT id FROM (SELECT id FROM equipment_category WHERE name='PCR仪') t), 'B201-2', '2024-09-18', 'WORKING', '教学常用'),
('便携式PCR仪',       'MiniPCR',               (SELECT id FROM (SELECT id FROM equipment_category WHERE name='PCR仪') t), 'B202',   '2024-04-22', 'IDLE',    '野外实验专用');

-- 3.3 电泳仪
INSERT IGNORE INTO equipment (name, model, category_id, location, purchase_date, status, remark) VALUES
('核酸电泳仪',         'Bio-Rad Sub-Cell GT',   (SELECT id FROM (SELECT id FROM equipment_category WHERE name='电泳仪') t), 'C301-1', '2025-02-28', 'WORKING', '琼脂糖凝胶电泳'),
('蛋白电泳系统',       'Bio-Rad Mini-PROTEAN',  (SELECT id FROM (SELECT id FROM equipment_category WHERE name='电泳仪') t), 'C301-2', '2024-10-10', 'WORKING', '含转膜模块'),
('高通量电泳仪',       'Agilent 2100',          (SELECT id FROM (SELECT id FROM equipment_category WHERE name='电泳仪') t), 'C302',   '2023-12-01', 'DISABLED','停用待报废');

-- 3.4 显微镜
INSERT IGNORE INTO equipment (name, model, category_id, location, purchase_date, status, remark) VALUES
('倒置荧光显微镜',     'Olympus IX83',          (SELECT id FROM (SELECT id FROM equipment_category WHERE name='显微镜') t), 'D401-1', '2024-07-19', 'WORKING', '细胞成像'),
('体视显微镜',         'Leica M80',             (SELECT id FROM (SELECT id FROM equipment_category WHERE name='显微镜') t), 'D401-2', '2025-04-08', 'IDLE',    '解剖观察'),
('正置生物显微镜',     'Nikon E200',            (SELECT id FROM (SELECT id FROM equipment_category WHERE name='显微镜') t), 'D402',   '2024-01-25', 'WORKING', '学生实验用'),
('激光共聚焦显微镜',   'Zeiss LSM 800',         (SELECT id FROM (SELECT id FROM equipment_category WHERE name='显微镜') t), 'D403',   '2023-06-14', 'FAULT',   '激光器老化，已报修');

-- 3.5 培养箱
INSERT IGNORE INTO equipment (name, model, category_id, location, purchase_date, status, remark) VALUES
('二氧化碳培养箱',     'Thermo 3111',           (SELECT id FROM (SELECT id FROM equipment_category WHERE name='培养箱') t), 'E501-1', '2025-05-09', 'WORKING', '细胞培养'),
('恒温振荡培养箱',     'INFORS Multitron',      (SELECT id FROM (SELECT id FROM equipment_category WHERE name='培养箱') t), 'E501-2', '2024-08-03', 'WORKING', '微生物振荡培养'),
('生化培养箱',         'Sanyo MIR-154',         (SELECT id FROM (SELECT id FROM equipment_category WHERE name='培养箱') t), 'E502',   '2023-11-20', 'IDLE',    '备用，定期校准'),
('厌氧培养箱',         'Shellab BA-400',        (SELECT id FROM (SELECT id FROM equipment_category WHERE name='培养箱') t), 'E503',   '2024-02-28', 'FAULT',   '气路泄漏，待维修');

-- 3.6 超净工作台
INSERT IGNORE INTO equipment (name, model, category_id, location, purchase_date, status, remark) VALUES
('双人超净工作台',     'Esco LA2-4A1',          (SELECT id FROM (SELECT id FROM equipment_category WHERE name='超净工作台') t), 'F601-1', '2025-07-01', 'WORKING', '细胞操作台'),
('单人超净工作台',     'Thermo 1300 Series',    (SELECT id FROM (SELECT id FROM equipment_category WHERE name='超净工作台') t), 'F601-2', '2024-12-15', 'WORKING', '分子实验使用'),
('水平层流超净台',     'AIRTECH HCB-1300V',     (SELECT id FROM (SELECT id FROM equipment_category WHERE name='超净工作台') t), 'F602',   '2023-09-05', 'DISABLED','过滤系统损坏，停用');

-- 3.7 冰箱
INSERT IGNORE INTO equipment (name, model, category_id, location, purchase_date, status, remark) VALUES
('-80℃超低温冰箱',    'Eppendorf U570',        (SELECT id FROM (SELECT id FROM equipment_category WHERE name='冰箱') t), 'G701-1', '2024-05-20', 'WORKING', '样本长期保存'),
('-20℃冰箱',           'Thermo 902',            (SELECT id FROM (SELECT id FROM equipment_category WHERE name='冰箱') t), 'G701-2', '2025-03-15', 'WORKING', '试剂存放'),
('4℃医用冰箱',         'Panasonic MPR-312',     (SELECT id FROM (SELECT id FROM equipment_category WHERE name='冰箱') t), 'G702-1', '2024-10-02', 'IDLE',    '临时存储'),
('药品冷藏柜',         '海尔 HYC-310',          (SELECT id FROM (SELECT id FROM equipment_category WHERE name='冰箱') t), 'G702-2', '2023-04-18', 'WORKING', '避光试剂');

-- =============================================================================
-- 4. 黑名单记录（3人）
-- 张三：多次损坏设备，过期 2026-12-31
-- 李四：违规操作被举报，永不过期(NULL)
-- 王五：未经培训使用高速冷冻离心机（EQUIPMENT类型，限离心机），过期 2026-10-01
-- =============================================================================
INSERT IGNORE INTO blacklist (type, user_id, equipment_id, reason, expire_time, created_by) VALUES
('USER',      (SELECT id FROM (SELECT id FROM sys_user WHERE username='zhangsan') t), NULL,                                            '多次损坏设备',           '2026-12-31 23:59:59', 1),
('USER',      (SELECT id FROM (SELECT id FROM sys_user WHERE username='lisi') t),   NULL,                                            '违规操作被举报',         NULL,                 1),
('EQUIPMENT', (SELECT id FROM (SELECT id FROM sys_user WHERE username='wangwu') t), (SELECT id FROM (SELECT id FROM equipment WHERE name='高速冷冻离心机') t), '未经培训使用离心机', '2026-10-01 23:59:59', 1);

-- =============================================================================
-- 5. 预约记录（12条，近30天，多状态多设备）
-- 日期范围：2026-08-15 ~ 2026-09-08
-- =============================================================================
INSERT INTO reservation (equipment_id, user_id, start_time, end_time, purpose, status, remark, approved_by, approved_time) VALUES
-- 已批准（APPROVED）
((SELECT id FROM (SELECT id FROM equipment WHERE name='高速冷冻离心机') t),     4, '2026-08-16 09:00:00', '2026-08-16 11:00:00', '蛋白质样品分离',           'APPROVED', NULL,  2, '2026-08-14 10:00:00'),
((SELECT id FROM (SELECT id FROM equipment WHERE name='倒置荧光显微镜') t),     4, '2026-08-18 14:00:00', '2026-08-18 16:00:00', '细胞成像观察',             'APPROVED', NULL,  2, '2026-08-15 15:30:00'),
((SELECT id FROM (SELECT id FROM equipment WHERE name='荧光定量PCR仪') t),     3, '2026-08-20 08:30:00', '2026-08-20 12:00:00', '基因表达定量实验',         'APPROVED', NULL,  2, '2026-08-16 09:00:00'),
((SELECT id FROM (SELECT id FROM equipment WHERE name='二氧化碳培养箱') t),     3, '2026-08-22 09:00:00', '2026-08-29 09:00:00', '细胞培养（长期使用）',     'APPROVED', NULL,  2, '2026-08-17 11:00:00'),
((SELECT id FROM (SELECT id FROM equipment WHERE name='核酸电泳仪') t),         4, '2026-08-25 13:00:00', '2026-08-25 17:00:00', '琼脂糖凝胶电泳实验',       'APPROVED', NULL,  2, '2026-08-21 14:00:00'),
-- 待审批（PENDING）
((SELECT id FROM (SELECT id FROM equipment WHERE name='高速冷冻离心机') t),     5, '2026-09-10 09:00:00', '2026-09-10 11:00:00', '样品离心处理',             'PENDING',  NULL,  NULL, NULL),
((SELECT id FROM (SELECT id FROM equipment WHERE name='双人超净工作台') t),     3, '2026-09-12 14:00:00', '2026-09-12 17:00:00', '无菌细胞操作',             'PENDING',  NULL,  NULL, NULL),
-- 已拒绝（REJECTED）
((SELECT id FROM (SELECT id FROM equipment WHERE name='激光共聚焦显微镜') t),   5, '2026-08-28 10:00:00', '2026-08-28 12:00:00', '高分辨率成像',             'REJECTED', '设备故障中，暂不可用', 2, '2026-08-26 16:00:00'),
((SELECT id FROM (SELECT id FROM equipment WHERE name='高速冷冻离心机') t),     6, '2026-09-05 09:00:00', '2026-09-05 11:00:00', '未经培训预约使用',         'REJECTED', '该用户在离心机黑名单中', 2, '2026-09-03 10:00:00'),
-- 已取消（CANCELLED）
((SELECT id FROM (SELECT id FROM equipment WHERE name='蛋白电泳系统') t),       4, '2026-08-30 14:00:00', '2026-08-30 17:00:00', 'Western Blot 实验',         'CANCELLED','实验计划变更', 2, '2026-08-28 09:00:00'),
((SELECT id FROM (SELECT id FROM equipment WHERE name='便携式PCR仪') t),         3, '2026-09-02 08:00:00', '2026-09-02 18:00:00', '野外现场检测',             'CANCELLED','野外实验取消', 2, '2026-08-31 14:00:00'),
-- 最近的预约
((SELECT id FROM (SELECT id FROM equipment WHERE name='倒置荧光显微镜') t),     4, '2026-09-09 09:00:00', '2026-09-09 11:00:00', '毕设样品成像',             'PENDING',  NULL, NULL, NULL);

-- =============================================================================
-- 6. 报修工单（关联故障设备，多状态多优先级）
-- =============================================================================
INSERT INTO repair (title, description, equipment_id, reporter_id, handler_id, priority, status, ai_diagnosis, repair_result, evaluate_score, evaluate_comment, evaluated) VALUES
-- 处理中（PROCESSING）- 高优先级
('大容量落地离心机转子卡死',    '开机后转子无法转动，有异响，怀疑轴承损坏',
    (SELECT id FROM (SELECT id FROM equipment WHERE name='大容量落地离心机') t), 4, 2, 'HIGH', 'PROCESSING',
    '可能原因：转子轴承磨损（85%）、主轴变形（10%）。建议先检查轴承并申请厂家更换。',
    NULL, NULL, NULL, 0),

('厌氧培养箱气路泄漏',          '箱体内无法维持无氧环境，压力表持续下降',
    (SELECT id FROM (SELECT id FROM equipment WHERE name='厌氧培养箱') t), 3, 2, 'HIGH', 'PROCESSING',
    '可能原因：密封圈老化（70%）、气路接头松动（25%）。建议更换密封圈并重新密封气路。',
    NULL, NULL, NULL, 0),

('激光共聚焦显微镜激光器老化',  '成像出现明显噪点，激光强度下降明显',
    (SELECT id FROM (SELECT id FROM equipment WHERE name='激光共聚焦显微镜') t), 4, 2, 'MEDIUM', 'PROCESSING',
    '可能原因：激光器使用寿命到期（90%）。建议联系厂家更换激光模块。',
    NULL, NULL, NULL, 0),

-- 待处理（PENDING）
('台式微量离心机震动异常',      '运行时明显震动增大，放在实验台上有移位现象',
    (SELECT id FROM (SELECT id FROM equipment WHERE name='台式微量离心机') t), 5, NULL, 'MEDIUM', 'PENDING',
    '可能原因：离心管放置不平衡（50%）、减震垫老化（40%）。建议先检查转子和减震垫。',
    NULL, NULL, NULL, 0),

('普通梯度PCR仪温度不均',       '同一模块不同孔温度差异超过2℃，实验重复性差',
    (SELECT id FROM (SELECT id FROM equipment WHERE name='普通梯度PCR仪') t), 3, NULL, 'HIGH', 'PENDING',
    '可能原因：温控传感器偏移（80%）。建议重新校准温度模块。',
    NULL, NULL, NULL, 0),

-- 已完成（DONE）
('高速冷冻离心机制冷异常',      '离心机内温度无法降到-20℃以下，最低只能-10℃',
    (SELECT id FROM (SELECT id FROM equipment WHERE name='高速冷冻离心机') t), 4, 2, 'MEDIUM', 'DONE',
    '可能原因：制冷剂泄漏（60%）、压缩机效率下降（35%）。',
    '更换压缩机滤芯并补充制冷剂，恢复正常。', 5, '维修及时，效果很好！', 1),

('核酸电泳仪电源不稳定',        '电泳过程中电压波动大，条带扭曲',
    (SELECT id FROM (SELECT id FROM equipment WHERE name='核酸电泳仪') t), 3, 2, 'LOW', 'DONE',
    '可能原因：电源模块电容老化（85%）。建议更换电解电容。',
    '更换电源模块的滤波电容，电压稳定。', 4, '不错，就是花了点时间。', 1),

-- 已关闭（CLOSED）
('单人超净工作台风速不达标',    '实测风速仅0.2m/s，低于标准0.3m/s',
    (SELECT id FROM (SELECT id FROM equipment WHERE name='单人超净工作台') t), 4, 2, 'LOW', 'CLOSED',
    '可能原因：过滤器堵塞（90%）。建议更换高效过滤器。',
    '更换HEPA过滤器，风速恢复至0.45m/s。', 5, '完美！', 1);

SET FOREIGN_KEY_CHECKS = 1;
