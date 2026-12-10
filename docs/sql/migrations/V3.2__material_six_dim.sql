-- V3.2 素材六维分类（道法术器势心 × 初级/中级/高级）
-- 幂等：全部使用 IF NOT EXISTS / 条件补列
-- main_attr   主维度：dao 道 / fa 法 / shu 术 / qi 器 / shi 势 / xin 心
-- sub_attr     辅助维度：可多值，逗号分隔（如 "fa,shu"）
-- level        级别：primary 初级 / middle 中级 / high 高级
-- classify_status 分类状态：AUTO 已自动分类 / MANUAL 人工校正 / NONE 未分类
-- classify_score  自动分类置信度 0-100

SET @sql := (SELECT IF(
  (SELECT COUNT(*) FROM information_schema.COLUMNS
   WHERE TABLE_SCHEMA = DATABASE() AND TABLE_NAME = 'raw_material' AND COLUMN_NAME = 'main_attr') = 0,
  'ALTER TABLE raw_material ADD COLUMN main_attr VARCHAR(32) NULL COMMENT ''主维度 dao/fa/shu/qi/shi/xin''',
  'SELECT 1'));
PREPARE s FROM @sql; EXECUTE s; DEALLOCATE PREPARE s;

SET @sql := (SELECT IF(
  (SELECT COUNT(*) FROM information_schema.COLUMNS
   WHERE TABLE_SCHEMA = DATABASE() AND TABLE_NAME = 'raw_material' AND COLUMN_NAME = 'sub_attr') = 0,
  'ALTER TABLE raw_material ADD COLUMN sub_attr VARCHAR(128) NULL COMMENT ''辅助维度，逗号分隔''',
  'SELECT 1'));
PREPARE s FROM @sql; EXECUTE s; DEALLOCATE PREPARE s;

SET @sql := (SELECT IF(
  (SELECT COUNT(*) FROM information_schema.COLUMNS
   WHERE TABLE_SCHEMA = DATABASE() AND TABLE_NAME = 'raw_material' AND COLUMN_NAME = 'level') = 0,
  'ALTER TABLE raw_material ADD COLUMN level VARCHAR(16) NULL COMMENT ''级别 primary/middle/high''',
  'SELECT 1'));
PREPARE s FROM @sql; EXECUTE s; DEALLOCATE PREPARE s;

SET @sql := (SELECT IF(
  (SELECT COUNT(*) FROM information_schema.COLUMNS
   WHERE TABLE_SCHEMA = DATABASE() AND TABLE_NAME = 'raw_material' AND COLUMN_NAME = 'classify_status') = 0,
  'ALTER TABLE raw_material ADD COLUMN classify_status VARCHAR(16) NOT NULL DEFAULT ''NONE'' COMMENT ''AUTO/MANUAL/NONE''',
  'SELECT 1'));
PREPARE s FROM @sql; EXECUTE s; DEALLOCATE PREPARE s;

SET @sql := (SELECT IF(
  (SELECT COUNT(*) FROM information_schema.COLUMNS
   WHERE TABLE_SCHEMA = DATABASE() AND TABLE_NAME = 'raw_material' AND COLUMN_NAME = 'classify_score') = 0,
  'ALTER TABLE raw_material ADD COLUMN classify_score INT NULL COMMENT ''自动分类置信度 0-100''',
  'SELECT 1'));
PREPARE s FROM @sql; EXECUTE s; DEALLOCATE PREPARE s;

SET @sql := (SELECT IF(
  (SELECT COUNT(*) FROM information_schema.STATISTICS
   WHERE TABLE_SCHEMA = DATABASE() AND TABLE_NAME = 'raw_material' AND INDEX_NAME = 'idx_raw_attr') = 0,
  'ALTER TABLE raw_material ADD INDEX idx_raw_attr (main_attr, level)',
  'SELECT 1'));
PREPARE s FROM @sql; EXECUTE s; DEALLOCATE PREPARE s;
