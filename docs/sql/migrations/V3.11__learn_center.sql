-- ============================================================
-- V3.11 学员端（学习端）V2：学习中心 / 数据中心 / 会员中心 / 设置中心
-- 学号规则：所有表按 user_id 隔离，学员只能读写自己的数据
-- ============================================================

-- 学习目标（应学任务的来源之一：学员自建 / 教练指派）
CREATE TABLE IF NOT EXISTS learn_goal (
  id           BIGINT       NOT NULL AUTO_INCREMENT,
  user_id      BIGINT       NOT NULL,
  title        VARCHAR(200) NOT NULL,
  goal_type    VARCHAR(24)  NOT NULL DEFAULT 'STUDY' COMMENT 'STUDY 学习/EXAM 考试/PRACTICE 实践',
  textbook_id  BIGINT       NULL,
  chapter_id   BIGINT       NULL,
  target_minutes INT        NOT NULL DEFAULT 0 COMMENT '目标学习分钟',
  target_date  DATE         NULL COMMENT '截止日期',
  priority     VARCHAR(8)   NOT NULL DEFAULT 'MEDIUM' COMMENT 'HIGH/MEDIUM/LOW',
  status       VARCHAR(16)  NOT NULL DEFAULT 'TODO' COMMENT 'TODO/DOING/DONE',
  done_time    DATETIME     NULL,
  sort_no      INT          NOT NULL DEFAULT 0,
  creator      BIGINT       NOT NULL DEFAULT 0,
  create_time  DATETIME     NOT NULL DEFAULT CURRENT_TIMESTAMP,
  updater      BIGINT       NULL,
  update_time  DATETIME     NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
  is_deleted   TINYINT      NOT NULL DEFAULT 0,
  PRIMARY KEY (id),
  KEY idx_goal_user (user_id, is_deleted, status),
  KEY idx_goal_due (user_id, target_date)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COMMENT='学员学习目标/任务';

-- 学习笔记（边学边记，按教材/章节归档）
CREATE TABLE IF NOT EXISTS learn_note (
  id           BIGINT       NOT NULL AUTO_INCREMENT,
  user_id      BIGINT       NOT NULL,
  textbook_id  BIGINT       NULL,
  chapter_id   BIGINT       NULL,
  title        VARCHAR(200) NOT NULL,
  content      TEXT         NULL,
  tags         VARCHAR(255) NULL,
  minute_sec   INT          NOT NULL DEFAULT 0 COMMENT '记录时视频进度（秒），便于回看定位',
  pinned       TINYINT      NOT NULL DEFAULT 0,
  creator      BIGINT       NOT NULL DEFAULT 0,
  create_time  DATETIME     NOT NULL DEFAULT CURRENT_TIMESTAMP,
  updater      BIGINT       NULL,
  update_time  DATETIME     NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
  is_deleted   TINYINT      NOT NULL DEFAULT 0,
  PRIMARY KEY (id),
  KEY idx_note_user (user_id, is_deleted),
  KEY idx_note_book (user_id, textbook_id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COMMENT='学员学习笔记';

-- 收藏（教材 / 课件等）
CREATE TABLE IF NOT EXISTS learn_favorite (
  id           BIGINT      NOT NULL AUTO_INCREMENT,
  user_id      BIGINT      NOT NULL,
  biz_type     VARCHAR(24) NOT NULL DEFAULT 'TEXTBOOK' COMMENT 'TEXTBOOK 教材/COURSEWARE 课件',
  biz_id       BIGINT      NOT NULL,
  title        VARCHAR(200) NULL,
  creator      BIGINT      NOT NULL DEFAULT 0,
  create_time  DATETIME    NOT NULL DEFAULT CURRENT_TIMESTAMP,
  is_deleted   TINYINT     NOT NULL DEFAULT 0,
  PRIMARY KEY (id),
  UNIQUE KEY uk_fav (user_id, biz_type, biz_id),
  KEY idx_fav_user (user_id, is_deleted)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COMMENT='学员收藏';

-- 学员个人设置（一个学员一行，无则返回默认值）
CREATE TABLE IF NOT EXISTS learn_setting (
  id             BIGINT       NOT NULL AUTO_INCREMENT,
  user_id        BIGINT       NOT NULL,
  daily_minutes  INT          NOT NULL DEFAULT 30 COMMENT '每日学习目标（分钟）',
  remind_time    VARCHAR(8)   NOT NULL DEFAULT '20:00',
  remind_enabled TINYINT      NOT NULL DEFAULT 1,
  email_enabled  TINYINT      NOT NULL DEFAULT 0,
  sms_enabled    TINYINT      NOT NULL DEFAULT 0,
  homework_notice TINYINT     NOT NULL DEFAULT 1,
  live_notice    TINYINT      NOT NULL DEFAULT 1,
  grade_notice   TINYINT      NOT NULL DEFAULT 1,
  play_speed     VARCHAR(8)   NOT NULL DEFAULT '1.0',
  subtitle_on    TINYINT      NOT NULL DEFAULT 1,
  theme          VARCHAR(16)  NOT NULL DEFAULT 'light',
  font_size      VARCHAR(16)  NOT NULL DEFAULT 'normal',
  create_time    DATETIME     NOT NULL DEFAULT CURRENT_TIMESTAMP,
  update_time    DATETIME     NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
  PRIMARY KEY (id),
  UNIQUE KEY uk_setting_user (user_id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COMMENT='学员学习偏好设置';

-- 学习打卡日历聚合（按天记录，用于数据中心日历热力图）
CREATE TABLE IF NOT EXISTS learn_daily_stat (
  id           BIGINT   NOT NULL AUTO_INCREMENT,
  user_id      BIGINT   NOT NULL,
  stat_date    DATE     NOT NULL,
  minutes      INT      NOT NULL DEFAULT 0,
  chapters     INT      NOT NULL DEFAULT 0,
  homework_cnt INT      NOT NULL DEFAULT 0,
  points       INT      NOT NULL DEFAULT 0,
  create_time  DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP,
  update_time  DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
  PRIMARY KEY (id),
  UNIQUE KEY uk_stat (user_id, stat_date)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COMMENT='学员每日学习统计';
