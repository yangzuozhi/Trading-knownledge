-- ============================================================
-- V3.9 教练端 / 讲师端 教学工作台
-- 备课 → 讲课 → 课后作业 → 作业智能批改
-- ============================================================

-- 1) 课后作业（按课次布置，题目以 JSON 存储，支持模板生成与人工编辑）
CREATE TABLE IF NOT EXISTS `teach_homework` (
  `id`            BIGINT       NOT NULL AUTO_INCREMENT,
  `session_id`    BIGINT       NULL COMMENT '关联课次，为空表示整班/整教材作业',
  `class_id`      BIGINT       NULL,
  `textbook_id`   BIGINT       NULL,
  `chapter_id`    BIGINT       NULL COMMENT '关联章节，用于 AI 出题',
  `title`         VARCHAR(200) NOT NULL,
  `hw_type`       VARCHAR(24)  NOT NULL DEFAULT 'EXERCISE' COMMENT 'EXERCISE 练习题 / CASE 案例分析 / PRACTICE 实践任务',
  `questions`     TEXT         NULL COMMENT '题目 JSON：[{no,type,stem,refPoints:[],score}]',
  `description`   VARCHAR(1000) NULL,
  `deadline`      DATETIME     NULL,
  `status`        VARCHAR(16)  NOT NULL DEFAULT 'DRAFT' COMMENT 'DRAFT / PUBLISHED / CLOSED',
  `created_by`    BIGINT       NOT NULL,
  `create_time`   DATETIME     NOT NULL DEFAULT CURRENT_TIMESTAMP,
  `updater`       BIGINT       NULL,
  `update_time`   DATETIME     NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
  `is_deleted`    TINYINT      NOT NULL DEFAULT 0,
  PRIMARY KEY (`id`),
  KEY `idx_hw_session` (`session_id`),
  KEY `idx_hw_class` (`class_id`),
  KEY `idx_hw_status` (`status`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COMMENT='课后作业';

-- 2) 学员提交 + AI 批改结果
CREATE TABLE IF NOT EXISTS `teach_homework_submit` (
  `id`             BIGINT       NOT NULL AUTO_INCREMENT,
  `homework_id`    BIGINT       NOT NULL,
  `user_id`        BIGINT       NOT NULL,
  `user_name`      VARCHAR(64)  NULL COMMENT '冗余姓名，便于批改列表展示',
  `answers`        TEXT         NULL COMMENT '答案 JSON：[{no,text}]',
  `attachment_url` VARCHAR(500) NULL,
  `status`         VARCHAR(16)  NOT NULL DEFAULT 'SUBMITTED' COMMENT 'SUBMITTED / AI_GRADED / REVIEWED',
  `ai_score`       INT          NULL COMMENT 'AI 总分 0-100',
  `ai_detail`      TEXT         NULL COMMENT '逐题批改 JSON',
  `ai_comment`     VARCHAR(2000) NULL COMMENT 'AI 总评',
  `ai_level`       VARCHAR(16)  NULL COMMENT 'EXCELLENT / GOOD / PASS / WEAK',
  `ai_time`        DATETIME     NULL,
  `final_score`    INT          NULL COMMENT '教师复核分',
  `final_comment`  VARCHAR(1000) NULL,
  `graded_by`      BIGINT       NULL,
  `graded_time`    DATETIME     NULL,
  `create_time`    DATETIME     NOT NULL DEFAULT CURRENT_TIMESTAMP,
  `update_time`    DATETIME     NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
  `is_deleted`     TINYINT      NOT NULL DEFAULT 0,
  PRIMARY KEY (`id`),
  UNIQUE KEY `uk_hw_user` (`homework_id`, `user_id`),
  KEY `idx_sub_hw` (`homework_id`),
  KEY `idx_sub_status` (`status`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COMMENT='作业提交与批改';
