-- =============================================================
-- V3.1 讲师/教练端：授课系统 + 录课系统
-- 授课系统：教学班 → 排课（直播/面授/录播课）→ 课堂记录（到场/回放/教材）
-- 录课系统：录制会话（四种模式、分片续传、录制中缓存）→ 产物登记 → 转码 → 归档为素材
-- 幂等：可重复执行。
-- =============================================================

-- ---------------- 教学班 ----------------
CREATE TABLE IF NOT EXISTS `teach_class` (
  `id` bigint NOT NULL AUTO_INCREMENT,
  `class_code` varchar(32) NOT NULL COMMENT '班号 CLS-2026-001',
  `name` varchar(100) NOT NULL COMMENT '班级名称',
  `textbook_id` bigint DEFAULT NULL COMMENT '主教材',
  `teacher_id` bigint NOT NULL COMMENT '主讲讲师/教练',
  `assistant_id` bigint DEFAULT NULL COMMENT '助教',
  `start_date` date DEFAULT NULL,
  `end_date` date DEFAULT NULL,
  `capacity` int NOT NULL DEFAULT 50 COMMENT '计划人数',
  `student_count` int NOT NULL DEFAULT 0 COMMENT '在班人数',
  `status` varchar(16) NOT NULL DEFAULT 'PLANNING' COMMENT 'PLANNING/ONGOING/FINISHED',
  `description` varchar(500) DEFAULT NULL,
  `org_id` bigint NOT NULL DEFAULT 1,
  `creator` bigint NOT NULL,
  `create_time` datetime NOT NULL DEFAULT CURRENT_TIMESTAMP,
  `updater` bigint DEFAULT NULL,
  `update_time` datetime NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
  `is_deleted` tinyint NOT NULL DEFAULT 0,
  PRIMARY KEY (`id`),
  UNIQUE KEY `uk_class_code` (`class_code`),
  KEY `idx_teacher` (`teacher_id`),
  KEY `idx_status` (`status`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COMMENT='教学班';

-- ---------------- 排课（课堂） ----------------
CREATE TABLE IF NOT EXISTS `teach_session` (
  `id` bigint NOT NULL AUTO_INCREMENT,
  `class_id` bigint NOT NULL,
  `title` varchar(200) NOT NULL COMMENT '课题',
  `textbook_id` bigint DEFAULT NULL,
  `chapter_id` bigint DEFAULT NULL COMMENT '对应章节',
  `lesson_no` int NOT NULL DEFAULT 1 COMMENT '第几讲',
  `mode` varchar(16) NOT NULL DEFAULT 'LIVE' COMMENT 'LIVE直播/FACE面授/RECORDED录播',
  `room` varchar(64) DEFAULT NULL COMMENT '教室/直播间',
  `live_url` varchar(500) DEFAULT NULL COMMENT '直播/回放入口',
  `start_time` datetime NOT NULL,
  `duration` int NOT NULL DEFAULT 90 COMMENT '计划时长(分钟)',
  `status` varchar(16) NOT NULL DEFAULT 'SCHEDULED' COMMENT 'SCHEDULED/ONGOING/FINISHED/CANCELED',
  `teacher_id` bigint NOT NULL,
  `video_id` bigint DEFAULT NULL COMMENT '关联录课产物 course_video.id',
  `replay_url` varchar(500) DEFAULT NULL,
  `homework` varchar(500) DEFAULT NULL COMMENT '课后作业说明',
  `creator` bigint NOT NULL,
  `create_time` datetime NOT NULL DEFAULT CURRENT_TIMESTAMP,
  `updater` bigint DEFAULT NULL,
  `update_time` datetime NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
  `is_deleted` tinyint NOT NULL DEFAULT 0,
  PRIMARY KEY (`id`),
  KEY `idx_class` (`class_id`),
  KEY `idx_start` (`start_time`),
  KEY `idx_teacher` (`teacher_id`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COMMENT='排课/课堂';

-- ---------------- 课堂记录（授课结果留痕） ----------------
CREATE TABLE IF NOT EXISTS `teach_record` (
  `id` bigint NOT NULL AUTO_INCREMENT,
  `session_id` bigint NOT NULL,
  `class_id` bigint NOT NULL,
  `attend_count` int NOT NULL DEFAULT 0 COMMENT '实到人数',
  `total_count` int NOT NULL DEFAULT 0 COMMENT '应到人数',
  `avg_score` decimal(5,1) DEFAULT NULL COMMENT '课堂评分(5分制)',
  `summary` varchar(1000) DEFAULT NULL COMMENT '课堂小结/教学复盘',
  `replay_url` varchar(500) DEFAULT NULL,
  `creator` bigint NOT NULL,
  `create_time` datetime NOT NULL DEFAULT CURRENT_TIMESTAMP,
  `is_deleted` tinyint NOT NULL DEFAULT 0,
  PRIMARY KEY (`id`),
  UNIQUE KEY `uk_session` (`session_id`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COMMENT='课堂记录(授课复盘)';

-- ---------------- 录制会话（录课系统） ----------------
CREATE TABLE IF NOT EXISTS `record_session` (
  `id` bigint NOT NULL AUTO_INCREMENT,
  `session_no` varchar(40) NOT NULL COMMENT '录制任务号 REC-时间戳',
  `title` varchar(200) NOT NULL,
  `record_mode` varchar(32) NOT NULL COMMENT 'screen_only/screen_camera/camera_only/digital_human',
  `textbook_id` bigint DEFAULT NULL COMMENT '录的是哪份教材',
  `chapter_id` bigint DEFAULT NULL,
  `library_id` bigint DEFAULT NULL COMMENT '产物归档到哪个素材库',
  `dh_config_id` bigint DEFAULT NULL COMMENT '数字人形象',
  `script` text COMMENT '数字人讲稿/主讲提纲',
  `chunk_count` int NOT NULL DEFAULT 0 COMMENT '已上传分片数',
  `duration` int NOT NULL DEFAULT 0 COMMENT '已录制秒数',
  `status` varchar(16) NOT NULL DEFAULT 'RECORDING' COMMENT 'RECORDING/PAUSED/UPLOADED/FAILED',
  `video_id` bigint DEFAULT NULL COMMENT '产物 course_video.id',
  `operator_id` bigint NOT NULL,
  `create_time` datetime NOT NULL DEFAULT CURRENT_TIMESTAMP,
  `updater` bigint DEFAULT NULL,
  `update_time` datetime NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
  `is_deleted` tinyint NOT NULL DEFAULT 0,
  PRIMARY KEY (`id`),
  UNIQUE KEY `uk_session_no` (`session_no`),
  KEY `idx_operator` (`operator_id`),
  KEY `idx_status` (`status`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COMMENT='录制会话(录制中状态/断点续传)';

-- course_video 补充：来源录制会话、归属素材库、归档状态
SET @c := (SELECT COUNT(*) FROM information_schema.COLUMNS
           WHERE TABLE_SCHEMA = DATABASE() AND TABLE_NAME = 'course_video' AND COLUMN_NAME = 'record_session_id');
SET @s := IF(@c = 0, 'ALTER TABLE `course_video` ADD COLUMN `record_session_id` bigint NULL COMMENT ''来源录制会话'' AFTER `id`', 'SELECT 1');
PREPARE st FROM @s; EXECUTE st; DEALLOCATE PREPARE st;

SET @c := (SELECT COUNT(*) FROM information_schema.COLUMNS
           WHERE TABLE_SCHEMA = DATABASE() AND TABLE_NAME = 'course_video' AND COLUMN_NAME = 'library_id');
SET @s := IF(@c = 0, 'ALTER TABLE `course_video` ADD COLUMN `library_id` bigint NULL COMMENT ''归档素材库'' AFTER `textbook_id`', 'SELECT 1');
PREPARE st FROM @s; EXECUTE st; DEALLOCATE PREPARE st;

SET @c := (SELECT COUNT(*) FROM information_schema.COLUMNS
           WHERE TABLE_SCHEMA = DATABASE() AND TABLE_NAME = 'course_video' AND COLUMN_NAME = 'material_id');
SET @s := IF(@c = 0, 'ALTER TABLE `course_video` ADD COLUMN `material_id` bigint NULL COMMENT ''归档后生成的素材ID'' AFTER `library_id`', 'SELECT 1');
PREPARE st FROM @s; EXECUTE st; DEALLOCATE PREPARE st;

SET @c := (SELECT COUNT(*) FROM information_schema.COLUMNS
           WHERE TABLE_SCHEMA = DATABASE() AND TABLE_NAME = 'course_video' AND COLUMN_NAME = 'has_subtitle');
SET @s := IF(@c = 0, 'ALTER TABLE `course_video` ADD COLUMN `has_subtitle` tinyint NOT NULL DEFAULT 0 COMMENT ''是否已生成AI字幕''', 'SELECT 1');
PREPARE st FROM @s; EXECUTE st; DEALLOCATE PREPARE st;
