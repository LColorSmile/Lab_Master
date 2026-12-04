USE lab_equipment;
SET FOREIGN_KEY_CHECKS = 0;

-- 重新计算所有 sibling_count
UPDATE equipment e SET sibling_count = (
  SELECT cnt FROM (SELECT COUNT(*) AS cnt FROM equipment WHERE name = e.name AND deleted = 0) AS t
);

SET FOREIGN_KEY_CHECKS = 1;

-- 验证
SELECT sibling_count, COUNT(*) AS rows FROM equipment WHERE deleted = 0 GROUP BY sibling_count ORDER BY sibling_count;
SELECT name, COUNT(*) AS cnt FROM equipment WHERE deleted = 0 GROUP BY name HAVING cnt > 1 ORDER BY cnt DESC;
