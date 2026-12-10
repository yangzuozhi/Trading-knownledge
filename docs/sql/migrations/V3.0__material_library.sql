-- =============================================================
-- V3.0 素材库（素材 → 库 → 列表 两级组织）
-- 背景：素材上传后直接进素材列表，缺少「库」这一层组织容器，
--       素材多了以后无法按训练营/课程/专题归集、无法按库授权、无法统计库维度供给。
-- 变更：新增 material_library；raw_material 增加 library_id（非空）。
-- 幂等：可重复执行。
-- =============================================================

CREATE TABLE IF NOT EXISTS `material_library` (
  `id` bigint NOT NULL AUTO_INCREMENT,
  `lib_code` varchar(32) NOT NULL COMMENT '库编号 MAT-2026-001，人工可读',
  `name` varchar(100) NOT NULL COMMENT '素材库名称',
  `description` varchar(500) DEFAULT NULL COMMENT '库说明：范围/来源/使用场景',
  `category` varchar(32) NOT NULL DEFAULT 'other' COMMENT 'business/product/resource/case/media/other',
  `owner_id` bigint NOT NULL COMMENT '库负责人(默认为创建人)',
  `secret_level` varchar(32) NOT NULL DEFAULT 'internal' COMMENT '库默认密级 internal/public/position',
  `org_id` bigint NOT NULL DEFAULT 1,
  `creator` bigint NOT NULL,
  `create_time` datetime NOT NULL DEFAULT CURRENT_TIMESTAMP,
  `updater` bigint DEFAULT NULL,
  `update_time` datetime NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
  `is_deleted` tinyint NOT NULL DEFAULT 0,
  PRIMARY KEY (`id`),
  UNIQUE KEY `uk_lib_code` (`lib_code`),
  KEY `idx_category` (`category`),
  KEY `idx_owner` (`owner_id`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COMMENT='素材库(素材的组织容器)';

-- raw_material.library_id：先加可空列 -> 回填历史数据 -> 再收紧为非空
SET @c := (SELECT COUNT(*) FROM information_schema.COLUMNS
           WHERE TABLE_SCHEMA = DATABASE() AND TABLE_NAME = 'raw_material' AND COLUMN_NAME = 'library_id');
SET @s := IF(@c = 0,
  'ALTER TABLE `raw_material` ADD COLUMN `library_id` bigint NULL COMMENT ''所属素材库'' AFTER `id`',
  'SELECT 1');
PREPARE st FROM @s; EXECUTE st; DEALLOCATE PREPARE st;

-- 历史素材归属「历史素材（迁移归档）」库，保证不丢数据
INSERT INTO `material_library` (`lib_code`,`name`,`description`,`category`,`owner_id`,`creator`)
SELECT 'MAT-2024-000','历史素材（迁移归档）','V3.0 素材库上线前的存量素材统一归档于此，可按需拆分到具体库',
       'other', 1, 1
FROM DUAL
WHERE NOT EXISTS (SELECT 1 FROM `material_library` WHERE `lib_code` = 'MAT-2024-000');

UPDATE `raw_material`
SET `library_id` = (SELECT `id` FROM `material_library` WHERE `lib_code` = 'MAT-2024-000')
WHERE `library_id` IS NULL;

ALTER TABLE `raw_material` MODIFY COLUMN `library_id` bigint NOT NULL COMMENT '所属素材库';

SET @i := (SELECT COUNT(*) FROM information_schema.STATISTICS
           WHERE TABLE_SCHEMA = DATABASE() AND TABLE_NAME = 'raw_material' AND INDEX_NAME = 'idx_library');
SET @s := IF(@i = 0, 'ALTER TABLE `raw_material` ADD KEY `idx_library` (`library_id`)', 'SELECT 1');
PREPARE st FROM @s; EXECUTE st; DEALLOCATE PREPARE st;
