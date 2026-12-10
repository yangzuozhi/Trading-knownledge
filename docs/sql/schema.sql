-- ============================================================
-- 创业训练营智能教材素材管理平台 全量建表 DDL V1.0
-- 依据 PRD V2.0 + 系统功能设计文档 §3（含 V2.0 评审补充）
-- MySQL 8.0 / utf8mb4
-- ============================================================

-- 建库与库选择（可直接 `mysql < schema.sql` 执行）
CREATE DATABASE IF NOT EXISTS `campus` DEFAULT CHARACTER SET utf8mb4 COLLATE utf8mb4_general_ci;
USE `campus`;

-- ---------------- 权限组（RBAC 五表） ----------------
CREATE TABLE `sys_user` (
  `id` bigint NOT NULL AUTO_INCREMENT COMMENT '主键',
  `username` varchar(64) NOT NULL COMMENT '登录名',
  `password` varchar(128) NOT NULL COMMENT 'BCrypt加密密码',
  `real_name` varchar(64) DEFAULT NULL COMMENT '姓名',
  `main_role_code` varchar(32) NOT NULL COMMENT '主角色: admin/auditor/coach/teacher/talent/traffic',
  `org_id` bigint NOT NULL DEFAULT 1 COMMENT '组织ID(多租户预留)',
  `status` tinyint NOT NULL DEFAULT 1 COMMENT '1正常 0锁定',
  `creator` bigint NOT NULL,
  `create_time` datetime NOT NULL DEFAULT CURRENT_TIMESTAMP,
  `updater` bigint DEFAULT NULL,
  `update_time` datetime NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
  `is_deleted` tinyint NOT NULL DEFAULT 0,
  PRIMARY KEY (`id`),
  UNIQUE KEY `uk_username` (`username`),
  KEY `idx_main_role` (`main_role_code`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COMMENT='用户账号表';

CREATE TABLE `sys_role` (
  `id` bigint NOT NULL AUTO_INCREMENT,
  `role_code` varchar(32) NOT NULL COMMENT '角色编码',
  `role_name` varchar(64) NOT NULL COMMENT '角色名',
  `side` varchar(16) NOT NULL COMMENT '归属端: admin/teach/learn',
  `remark` varchar(200) DEFAULT NULL,
  `creator` bigint NOT NULL,
  `create_time` datetime NOT NULL DEFAULT CURRENT_TIMESTAMP,
  `updater` bigint DEFAULT NULL,
  `update_time` datetime NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
  `is_deleted` tinyint NOT NULL DEFAULT 0,
  PRIMARY KEY (`id`),
  UNIQUE KEY `uk_role_code` (`role_code`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COMMENT='角色表';

CREATE TABLE `sys_user_role` (
  `id` bigint NOT NULL AUTO_INCREMENT,
  `user_id` bigint NOT NULL,
  `role_id` bigint NOT NULL,
  `is_main` tinyint NOT NULL DEFAULT 0 COMMENT '1主角色 0副角色',
  PRIMARY KEY (`id`),
  UNIQUE KEY `uk_user_role` (`user_id`,`role_id`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COMMENT='用户角色关联';

CREATE TABLE `sys_permission` (
  `id` bigint NOT NULL AUTO_INCREMENT,
  `perm_code` varchar(64) NOT NULL COMMENT '权限编码 如 material:audit',
  `perm_name` varchar(64) NOT NULL,
  `side` varchar(16) NOT NULL COMMENT '所属端',
  PRIMARY KEY (`id`),
  UNIQUE KEY `uk_perm` (`perm_code`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COMMENT='权限表';

CREATE TABLE `sys_role_permission` (
  `id` bigint NOT NULL AUTO_INCREMENT,
  `role_id` bigint NOT NULL,
  `perm_id` bigint NOT NULL,
  PRIMARY KEY (`id`),
  UNIQUE KEY `uk_role_perm` (`role_id`,`perm_id`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COMMENT='角色权限关联';

-- ---------------- 素材库（素材库 → 素材列表 两级） ----------------
-- 素材库是素材的组织容器：一次训练营 / 一门课 / 一个专题 = 一个库，素材挂在库下。
CREATE TABLE `material_library` (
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

-- ---------------- 素材双库 ----------------
CREATE TABLE `raw_material` (
  `id` bigint NOT NULL AUTO_INCREMENT,
  `library_id` bigint NOT NULL COMMENT '所属素材库（素材必须先入库，再以库为单位浏览）',
  `title` varchar(200) NOT NULL COMMENT '素材标题',
  `file_url` varchar(500) NOT NULL COMMENT 'MinIO对象Key',
  `file_type` varchar(32) NOT NULL COMMENT 'doc/pdf/ppt/img/audio/video',
  `file_size` bigint DEFAULT NULL,
  `remark` varchar(500) DEFAULT NULL COMMENT '上传备注(免手动分类)',
  `secret_level` varchar(32) NOT NULL DEFAULT 'public' COMMENT '密级: internal/public/position',
  `audit_status` varchar(32) NOT NULL DEFAULT 'PENDING' COMMENT 'PENDING/AUDITING/PASSED/REJECTED',
  `source_loc` varchar(200) DEFAULT NULL COMMENT '拆分片段源定位',
  `org_id` bigint NOT NULL DEFAULT 1,
  `creator` bigint NOT NULL,
  `create_time` datetime NOT NULL DEFAULT CURRENT_TIMESTAMP,
  `updater` bigint DEFAULT NULL,
  `update_time` datetime NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
  `is_deleted` tinyint NOT NULL DEFAULT 0,
  PRIMARY KEY (`id`),
  KEY `idx_library` (`library_id`),
  KEY `idx_status` (`audit_status`),
  KEY `idx_creator` (`creator`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COMMENT='原始素材表';

CREATE TABLE `raw_material_version` (
  `id` bigint NOT NULL AUTO_INCREMENT,
  `material_id` bigint NOT NULL,
  `version` int NOT NULL DEFAULT 1,
  `file_url` varchar(500) NOT NULL,
  `change_note` varchar(200) DEFAULT NULL,
  `creator` bigint NOT NULL,
  `create_time` datetime NOT NULL DEFAULT CURRENT_TIMESTAMP,
  PRIMARY KEY (`id`),
  KEY `idx_material` (`material_id`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COMMENT='素材版本表';

-- ---------------- 教材库 ----------------
CREATE TABLE `textbook` (
  `id` bigint NOT NULL AUTO_INCREMENT,
  `title` varchar(200) NOT NULL COMMENT '教材名称',
  `description` varchar(500) DEFAULT NULL,
  `content_type` varchar(32) NOT NULL COMMENT 'doc/ppt/audio/video/image',
  `difficulty` varchar(32) NOT NULL COMMENT 'primary/middle/high',
  `view_permission` varchar(32) NOT NULL DEFAULT 'role' COMMENT 'all/role/password',
  `access_password` varchar(64) DEFAULT NULL,
  `file_url` varchar(500) DEFAULT NULL,
  `duration` int DEFAULT NULL COMMENT '时长(分钟)',
  `source_material_id` bigint DEFAULT NULL COMMENT '来源原始素材',
  `source_loc` varchar(200) DEFAULT NULL COMMENT '源定位可回溯',
  `main_attr` varchar(32) NOT NULL COMMENT '主属性: dao/fa/shu/qi/shi/xin',
  `org_id` bigint NOT NULL DEFAULT 1,
  `creator` bigint NOT NULL,
  `create_time` datetime NOT NULL DEFAULT CURRENT_TIMESTAMP,
  `updater` bigint DEFAULT NULL,
  `update_time` datetime NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
  `is_deleted` tinyint NOT NULL DEFAULT 0,
  `status` tinyint NOT NULL DEFAULT 0 COMMENT '0下架 1上线',
  PRIMARY KEY (`id`),
  KEY `idx_attr_diff` (`main_attr`,`difficulty`),
  KEY `idx_status` (`status`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COMMENT='教材主表';

CREATE TABLE `textbook_chapter` (
  `id` bigint NOT NULL AUTO_INCREMENT,
  `textbook_id` bigint NOT NULL,
  `title` varchar(200) NOT NULL,
  `sort_no` int NOT NULL DEFAULT 1,
  `content_url` varchar(500) DEFAULT NULL,
  `duration` int DEFAULT NULL,
  PRIMARY KEY (`id`),
  KEY `idx_tb` (`textbook_id`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COMMENT='课程章节表';

CREATE TABLE `textbook_role` (
  `id` bigint NOT NULL AUTO_INCREMENT,
  `textbook_id` bigint NOT NULL,
  `role_code` varchar(32) NOT NULL COMMENT 'coach/teacher/talent/traffic/decision',
  PRIMARY KEY (`id`),
  UNIQUE KEY `uk_tb_role` (`textbook_id`,`role_code`),
  KEY `idx_role` (`role_code`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COMMENT='教材适配角色';

CREATE TABLE `textbook_attr` (
  `id` bigint NOT NULL AUTO_INCREMENT,
  `textbook_id` bigint NOT NULL,
  `attr_code` varchar(32) NOT NULL COMMENT '属性标签(可多值,主属性另存textbook.main_attr)',
  `is_aux` tinyint NOT NULL DEFAULT 0 COMMENT '1辅助标签 0主标签',
  PRIMARY KEY (`id`),
  KEY `idx_tb` (`textbook_id`),
  KEY `idx_attr` (`attr_code`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COMMENT='教材属性标签';

CREATE TABLE `textbook_tag` (
  `id` bigint NOT NULL AUTO_INCREMENT,
  `tag_code` varchar(32) NOT NULL,
  `tag_name` varchar(64) NOT NULL,
  `tag_type` varchar(32) NOT NULL COMMENT 'attr/difficulty/role',
  `sort_no` int NOT NULL DEFAULT 1,
  PRIMARY KEY (`id`),
  UNIQUE KEY `uk_code` (`tag_code`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COMMENT='标签字典(可配置扩展)';

CREATE TABLE `textbook_category` (
  `id` bigint NOT NULL AUTO_INCREMENT,
  `name` varchar(64) NOT NULL,
  `parent_id` bigint DEFAULT NULL,
  `sort_no` int NOT NULL DEFAULT 1,
  PRIMARY KEY (`id`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COMMENT='分类表';

-- ---------------- 录课 ----------------
CREATE TABLE `course_video` (
  `id` bigint NOT NULL AUTO_INCREMENT,
  `textbook_id` bigint DEFAULT NULL COMMENT '入库后关联教材',
  `title` varchar(200) NOT NULL,
  `record_mode` varchar(32) NOT NULL COMMENT 'screen_only/screen_camera/camera_only/digital_human',
  `is_digital_human` tinyint NOT NULL DEFAULT 0,
  `action_mode` varchar(32) DEFAULT NULL COMMENT 'standing/sitting/gesture_assist',
  `dh_config_id` bigint DEFAULT NULL COMMENT '数字人配置',
  `raw_url` varchar(500) DEFAULT NULL COMMENT '原始录制',
  `play_url` varchar(500) DEFAULT NULL COMMENT '多码流播放地址(JSON)',
  `subtitle_url` varchar(500) DEFAULT NULL COMMENT 'AI字幕',
  `chapters_json` text COMMENT '打点标记/章节(JSON)',
  `audit_status` varchar(32) NOT NULL DEFAULT 'PENDING',
  `duration` int DEFAULT NULL,
  `creator` bigint NOT NULL,
  `create_time` datetime NOT NULL DEFAULT CURRENT_TIMESTAMP,
  `updater` bigint DEFAULT NULL,
  `update_time` datetime NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
  `is_deleted` tinyint NOT NULL DEFAULT 0,
  PRIMARY KEY (`id`),
  KEY `idx_record_mode` (`record_mode`),
  KEY `idx_audit` (`audit_status`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COMMENT='录播课程表';

CREATE TABLE `digital_human_config` (
  `id` bigint NOT NULL AUTO_INCREMENT,
  `figure_code` varchar(32) NOT NULL COMMENT '形象编码(3套预设可扩展)',
  `figure_name` varchar(64) NOT NULL,
  `layout` varchar(32) NOT NULL COMMENT '窗口位置',
  `scale` varchar(32) NOT NULL COMMENT '展示比例',
  `action_mode` varchar(32) NOT NULL COMMENT 'standing/sitting/gesture_assist',
  `status` tinyint NOT NULL DEFAULT 1,
  PRIMARY KEY (`id`),
  UNIQUE KEY `uk_figure` (`figure_code`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COMMENT='数字人配置表';

-- ---------------- 学习与验证 ----------------
CREATE TABLE `study_path` (
  `id` bigint NOT NULL AUTO_INCREMENT,
  `role_code` varchar(32) NOT NULL,
  `stage_no` int NOT NULL COMMENT '关卡序号',
  `textbook_id` bigint NOT NULL,
  `prev_stage_id` bigint DEFAULT NULL COMMENT '前置关卡(闯关解锁)',
  PRIMARY KEY (`id`),
  KEY `idx_role` (`role_code`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COMMENT='学习路径表';

CREATE TABLE `study_record` (
  `id` bigint NOT NULL AUTO_INCREMENT,
  `user_id` bigint NOT NULL,
  `textbook_id` bigint NOT NULL,
  `chapter_id` bigint DEFAULT NULL,
  `progress` int NOT NULL DEFAULT 0 COMMENT '进度0-100',
  `duration` int NOT NULL DEFAULT 0 COMMENT '累计学习秒数',
  `finished` tinyint NOT NULL DEFAULT 0,
  `last_learn_at` datetime DEFAULT NULL,
  `creator` bigint NOT NULL,
  `create_time` datetime NOT NULL DEFAULT CURRENT_TIMESTAMP,
  `updater` bigint DEFAULT NULL,
  `update_time` datetime NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
  `is_deleted` tinyint NOT NULL DEFAULT 0,
  PRIMARY KEY (`id`),
  UNIQUE KEY `uk_user_chapter` (`user_id`,`textbook_id`,`chapter_id`),
  KEY `idx_user` (`user_id`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COMMENT='学习记录表';

CREATE TABLE `exam_question` (
  `id` bigint NOT NULL AUTO_INCREMENT,
  `textbook_id` bigint NOT NULL,
  `q_type` varchar(32) NOT NULL COMMENT 'single/multi/judge/short',
  `content` text NOT NULL,
  `options_json` text COMMENT '选项(JSON)',
  `answer` varchar(200) DEFAULT NULL,
  `score` int NOT NULL DEFAULT 10,
  `analysis` varchar(500) DEFAULT NULL COMMENT '错题解析',
  PRIMARY KEY (`id`),
  KEY `idx_tb` (`textbook_id`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COMMENT='试题表';

CREATE TABLE `exam_result` (
  `id` bigint NOT NULL AUTO_INCREMENT,
  `user_id` bigint NOT NULL,
  `textbook_id` bigint NOT NULL,
  `answers_json` text COMMENT '作答(JSON)',
  `score` int NOT NULL DEFAULT 0,
  `passed` tinyint NOT NULL DEFAULT 0,
  `feedback` varchar(500) DEFAULT NULL COMMENT '教练点评(问答类)',
  `creator` bigint NOT NULL,
  `create_time` datetime NOT NULL DEFAULT CURRENT_TIMESTAMP,
  PRIMARY KEY (`id`),
  KEY `idx_user_tb` (`user_id`,`textbook_id`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COMMENT='验证成绩表';

-- ---------------- 作业 ----------------
CREATE TABLE `homework` (
  `id` bigint NOT NULL AUTO_INCREMENT,
  `textbook_id` bigint NOT NULL,
  `title` varchar(200) NOT NULL,
  `hw_type` varchar(32) NOT NULL COMMENT 'exam/qa/practice',
  `content` text,
  `deadline` datetime DEFAULT NULL,
  `creator` bigint NOT NULL,
  `create_time` datetime NOT NULL DEFAULT CURRENT_TIMESTAMP,
  `updater` bigint DEFAULT NULL,
  `update_time` datetime NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
  `is_deleted` tinyint NOT NULL DEFAULT 0,
  PRIMARY KEY (`id`),
  KEY `idx_tb` (`textbook_id`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COMMENT='作业表';

CREATE TABLE `homework_submit` (
  `id` bigint NOT NULL AUTO_INCREMENT,
  `homework_id` bigint NOT NULL,
  `user_id` bigint NOT NULL,
  `content` text COMMENT '作答内容/附件',
  `file_url` varchar(500) DEFAULT NULL,
  `score` int DEFAULT NULL,
  `comment` varchar(500) DEFAULT NULL COMMENT '批改评语',
  `status` varchar(32) NOT NULL DEFAULT 'SUBMITTED' COMMENT 'SUBMITTED/GRADED/RETURNED',
  `creator` bigint NOT NULL,
  `create_time` datetime NOT NULL DEFAULT CURRENT_TIMESTAMP,
  `updater` bigint DEFAULT NULL,
  `update_time` datetime NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
  `is_deleted` tinyint NOT NULL DEFAULT 0,
  PRIMARY KEY (`id`),
  KEY `idx_hw` (`homework_id`),
  KEY `idx_user` (`user_id`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COMMENT='作业提交表';

-- ---------------- 教学资产 ----------------
CREATE TABLE `teaching_file` (
  `id` bigint NOT NULL AUTO_INCREMENT,
  `owner_id` bigint NOT NULL COMMENT '讲师/教练',
  `title` varchar(200) NOT NULL,
  `file_type` varchar(32) NOT NULL COMMENT 'plan/courseware/note',
  `file_url` varchar(500) NOT NULL,
  `textbook_id` bigint DEFAULT NULL COMMENT '关联教材',
  `creator` bigint NOT NULL,
  `create_time` datetime NOT NULL DEFAULT CURRENT_TIMESTAMP,
  `updater` bigint DEFAULT NULL,
  `update_time` datetime NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
  `is_deleted` tinyint NOT NULL DEFAULT 0,
  PRIMARY KEY (`id`),
  KEY `idx_owner` (`owner_id`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COMMENT='教案/课件表';

-- ---------------- 过程表（V2.0 评审补充） ----------------
CREATE TABLE `audit_log` (
  `id` bigint NOT NULL AUTO_INCREMENT,
  `biz_type` varchar(32) NOT NULL COMMENT 'material/textbook/video',
  `biz_id` bigint NOT NULL,
  `action` varchar(32) NOT NULL COMMENT 'claim/pass/reject/resubmit',
  `reason` varchar(500) DEFAULT NULL COMMENT '驳回理由',
  `auditor` bigint NOT NULL,
  `create_time` datetime NOT NULL DEFAULT CURRENT_TIMESTAMP,
  PRIMARY KEY (`id`),
  KEY `idx_biz` (`biz_type`,`biz_id`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COMMENT='审核流水表';

CREATE TABLE `process_task` (
  `id` bigint NOT NULL AUTO_INCREMENT,
  `material_id` bigint NOT NULL,
  `task_type` varchar(32) NOT NULL COMMENT 'dedup/tag/split/convert',
  `result_json` text COMMENT '智能体建议结果(JSON)',
  `status` varchar(32) NOT NULL DEFAULT 'RUNNING' COMMENT 'RUNNING/WAIT_CONFIRM/CONFIRMED/FAILED',
  `confirmor` bigint DEFAULT NULL COMMENT '人工确认人',
  `creator` bigint NOT NULL,
  `create_time` datetime NOT NULL DEFAULT CURRENT_TIMESTAMP,
  `update_time` datetime NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
  PRIMARY KEY (`id`),
  KEY `idx_material` (`material_id`),
  KEY `idx_status` (`status`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COMMENT='素材加工任务表';

CREATE TABLE `notice` (
  `id` bigint NOT NULL AUTO_INCREMENT,
  `title` varchar(200) NOT NULL,
  `content` varchar(500) DEFAULT NULL,
  `biz_type` varchar(32) DEFAULT NULL COMMENT 'new_course/homework/audit',
  `biz_id` bigint DEFAULT NULL,
  `target_role` varchar(32) DEFAULT NULL COMMENT '目标角色(空=全员)',
  `creator` bigint NOT NULL,
  `create_time` datetime NOT NULL DEFAULT CURRENT_TIMESTAMP,
  `is_deleted` tinyint NOT NULL DEFAULT 0,
  PRIMARY KEY (`id`),
  KEY `idx_role` (`target_role`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COMMENT='通知消息表';

CREATE TABLE `user_notice_read` (
  `id` bigint NOT NULL AUTO_INCREMENT,
  `user_id` bigint NOT NULL,
  `notice_id` bigint NOT NULL,
  `read_at` datetime NOT NULL DEFAULT CURRENT_TIMESTAMP,
  PRIMARY KEY (`id`),
  UNIQUE KEY `uk_user_notice` (`user_id`,`notice_id`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COMMENT='通知已读(红点)';

CREATE TABLE `material_contribution` (
  `id` bigint NOT NULL AUTO_INCREMENT,
  `user_id` bigint NOT NULL,
  `material_id` bigint NOT NULL,
  `points` int NOT NULL DEFAULT 0 COMMENT '获得积分',
  `creator` bigint NOT NULL,
  `create_time` datetime NOT NULL DEFAULT CURRENT_TIMESTAMP,
  PRIMARY KEY (`id`),
  KEY `idx_user` (`user_id`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COMMENT='素材贡献表';

CREATE TABLE `point_record` (
  `id` bigint NOT NULL AUTO_INCREMENT,
  `user_id` bigint NOT NULL,
  `change` int NOT NULL COMMENT '积分变动',
  `reason` varchar(200) NOT NULL,
  `biz_type` varchar(32) DEFAULT NULL,
  `biz_id` bigint DEFAULT NULL,
  `creator` bigint NOT NULL,
  `create_time` datetime NOT NULL DEFAULT CURRENT_TIMESTAMP,
  PRIMARY KEY (`id`),
  KEY `idx_user` (`user_id`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COMMENT='积分流水表';

-- ---------------- 初始化角色字典 ----------------
INSERT INTO `sys_role` (`role_code`,`role_name`,`side`,`creator`) VALUES
('admin','平台管理员','admin',0),
('auditor','内容审核专家','admin',0),
('coach','教练团','teach',0),
('teacher','讲师团','teach',0),
('talent','人才团','learn',0),
('traffic','流量团','learn',0),
('decision','决策团','learn',0);

-- ---------------- 初始化权限字典（PRD 2.4 权限矩阵） ----------------
INSERT INTO `sys_permission` (`perm_code`,`perm_name`,`side`) VALUES
('user:manage','用户管理','admin'),
('material:upload','素材上传','admin'),
('material:audit','素材审核','admin'),
('textbook:publish','教材发布','admin'),
('teach:all','教学端全部','teach'),
('learn:study','学员学习','learn');

-- 角色-权限映射（主副角色并集取权源于此表）
INSERT INTO `sys_role_permission` (`role_id`,`perm_id`)
SELECT r.id, p.id FROM sys_role r JOIN sys_permission p
WHERE (r.role_code='admin' AND p.perm_code IN ('user:manage','material:upload','material:audit','textbook:publish'))
   OR (r.role_code='auditor' AND p.perm_code IN ('material:audit','textbook:publish'))
   OR (r.role_code IN ('coach','teacher') AND p.perm_code IN ('material:upload','teach:all'))
   OR (r.role_code IN ('talent','traffic','decision') AND p.perm_code='learn:study');

-- 种子账号: admin / Admin@2024（BCrypt），首次登录后必须改密
INSERT INTO `sys_user` (`username`,`password`,`real_name`,`main_role_code`,`creator`)
VALUES ('admin','$2a$10$DP5DkC.edWkAh0n6bkMGluCLXfg2tgfJr6NROF2gxLzP89cpyQJ3u','平台管理员','admin',0);
