-- =============================================================================
-- 重复名称设备补充脚本
-- 让 equipment 表中同一名称有多台设备，体现 sibling_count 字段意义
-- =============================================================================

USE lab_equipment;

SET FOREIGN_KEY_CHECKS = 0;

-- 高速冷冻离心机：1 台 → 3 台
INSERT INTO equipment (name, model, category_id, location, purchase_date, status, remark) VALUES
('高速冷冻离心机', 'Eppendorf 5810 R', 1, 'A101-4', '2025-08-01', 'IDLE',    '备用机'),
('高速冷冻离心机', 'Eppendorf 5810 R', 1, 'A101-5', '2026-01-15', 'WORKING', '新采购，学生实验课专用');

-- 倒置荧光显微镜：1 台 → 2 台
INSERT INTO equipment (name, model, category_id, location, purchase_date, status, remark) VALUES
('倒置荧光显微镜', 'Olympus IX83', 3, 'D401-3', '2025-11-20', 'IDLE', '共享实验室新增');

-- 荧光定量PCR仪：1 台 → 2 台
INSERT INTO equipment (name, model, category_id, location, purchase_date, status, remark) VALUES
('荧光定量PCR仪', 'Bio-Rad CFX96', 2, 'B201-3', '2025-10-08', 'WORKING', '高通量检测备用');

-- 双人超净工作台：1 台 → 2 台
INSERT INTO equipment (name, model, category_id, location, purchase_date, status, remark) VALUES
('双人超净工作台', 'Esco LA2-4A1', 9, 'F601-3', '2026-03-01', 'WORKING', '细胞房扩建新增');

-- 二氧化碳培养箱：1 台 → 3 台
INSERT INTO equipment (name, model, category_id, location, purchase_date, status, remark) VALUES
('二氧化碳培养箱', 'Thermo 3111', 8, 'E501-3', '2025-09-12', 'IDLE',    '备用'),
('二氧化碳培养箱', 'Thermo 3111', 8, 'E501-4', '2026-02-20', 'WORKING', '干细胞培养专用');

-- 台式微量离心机：1 台 → 3 台
INSERT INTO equipment (name, model, category_id, location, purchase_date, status, remark) VALUES
('台式微量离心机', 'Thermo Pico 21', 1, 'A101-6', '2025-12-01', 'WORKING', '分子实验常用'),
('台式微量离心机', 'Thermo Pico 21', 1, 'A101-7', '2026-04-10', 'FAULT',   '转子异响待维修');

SET FOREIGN_KEY_CHECKS = 1;
