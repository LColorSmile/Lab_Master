USE lab_equipment;

SET FOREIGN_KEY_CHECKS = 0;

-- 修复错误的分类映射
-- id=3  CO2 培养箱 → 应该是培养箱(8)，之前错写成离心机(1)
UPDATE equipment SET category_id = 8 WHERE id = 3 AND name = 'CO2 培养箱';

-- id=12 超净工作台 → 应该是超净工作台(9)，之前错写成离心/纯化(6)
UPDATE equipment SET category_id = 9 WHERE id = 12 AND name = '超净工作台';

SET FOREIGN_KEY_CHECKS = 1;

-- 验证修复结果
SELECT e.id, e.name, e.category_id, c.name AS cat_name
FROM equipment e JOIN equipment_category c ON e.category_id = c.id
WHERE e.deleted = 0 AND (e.id = 3 OR e.id = 12);
