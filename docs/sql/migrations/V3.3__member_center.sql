-- V3.3 会员中心：五个团（教练/讲师/人才/流量/决策）的人员作为会员统一管理，与账号关联
-- 表设计：member 主表 + member_apply 入会申请（自注册审核流）
-- 幂等：IF NOT EXISTS

CREATE TABLE IF NOT EXISTS `member` (
  `id`            BIGINT       NOT NULL AUTO_INCREMENT,
  `member_no`     VARCHAR(32)  NOT NULL COMMENT '会员编号 MBR-YYYY-NNNN',
  `user_id`       BIGINT       NOT NULL COMMENT '关联账号 sys_user.id',
  `team_code`     VARCHAR(32)  NOT NULL COMMENT '所属团 coach/teacher/talent/traffic/decision',
  `real_name`     VARCHAR(64)  NOT NULL,
  `phone`         VARCHAR(32)           DEFAULT NULL,
  `email`         VARCHAR(128)          DEFAULT NULL,
  `company`       VARCHAR(128)          DEFAULT NULL COMMENT '所在公司/项目',
  `position`      VARCHAR(64)           DEFAULT NULL COMMENT '职位/头衔',
  `city`          VARCHAR(64)           DEFAULT NULL,
  `level`         VARCHAR(16)  NOT NULL DEFAULT 'normal' COMMENT '会员等级 normal/senior/partner',
  `points`        INT          NOT NULL DEFAULT 0 COMMENT '累计积分',
  `status`        VARCHAR(16)  NOT NULL DEFAULT 'ACTIVE' COMMENT 'ACTIVE/DISABLED/PENDING',
  `source`        VARCHAR(16)  NOT NULL DEFAULT 'ADMIN' COMMENT '来源 ADMIN 后台创建 / SELF 自主注册',
  `join_date`     DATE                  DEFAULT NULL,
  `remark`        VARCHAR(255)          DEFAULT NULL,
  `creator`       BIGINT       NOT NULL DEFAULT 0,
  `create_time`   DATETIME     NOT NULL DEFAULT CURRENT_TIMESTAMP,
  `updater`       BIGINT                DEFAULT NULL,
  `update_time`   DATETIME     NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
  `is_deleted`    TINYINT      NOT NULL DEFAULT 0,
  PRIMARY KEY (`id`),
  UNIQUE KEY `uk_member_no` (`member_no`),
  UNIQUE KEY `uk_member_user` (`user_id`),
  KEY `idx_member_team` (`team_code`, `status`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_general_ci COMMENT='会员（五个团人员）';

CREATE TABLE IF NOT EXISTS `member_apply` (
  `id`          BIGINT       NOT NULL AUTO_INCREMENT,
  `user_id`     BIGINT                DEFAULT NULL COMMENT '已有账号则关联',
  `username`    VARCHAR(64)  NOT NULL,
  `real_name`   VARCHAR(64)  NOT NULL,
  `phone`       VARCHAR(32)  NOT NULL,
  `email`       VARCHAR(128)          DEFAULT NULL,
  `team_code`   VARCHAR(32)  NOT NULL COMMENT '申请加入的团',
  `company`     VARCHAR(128)          DEFAULT NULL,
  `position`    VARCHAR(64)           DEFAULT NULL,
  `city`        VARCHAR(64)           DEFAULT NULL,
  `reason`      VARCHAR(500)          DEFAULT NULL COMMENT '申请理由/自我介绍',
  `status`      VARCHAR(16)  NOT NULL DEFAULT 'PENDING' COMMENT 'PENDING/APPROVED/REJECTED',
  `audit_by`    BIGINT                DEFAULT NULL,
  `audit_time`  DATETIME              DEFAULT NULL,
  `audit_note`  VARCHAR(255)          DEFAULT NULL,
  `member_id`   BIGINT                DEFAULT NULL COMMENT '通过后生成的会员 ID',
  `create_time` DATETIME     NOT NULL DEFAULT CURRENT_TIMESTAMP,
  `update_time` DATETIME     NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
  PRIMARY KEY (`id`),
  KEY `idx_apply_status` (`status`),
  KEY `idx_apply_team` (`team_code`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_general_ci COMMENT='入会申请';

-- 存量五团人员补建会员档案（幂等：已存在则跳过）
INSERT INTO `member` (`member_no`, `user_id`, `team_code`, `real_name`, `level`, `points`, `status`, `source`, `join_date`, `creator`)
SELECT CONCAT('MBR-2026-', LPAD(ROW_NUMBER() OVER (ORDER BY u.id), 4, '0')),
       u.id, u.main_role_code, IFNULL(u.real_name, u.username),
       'normal', 0, 'ACTIVE', 'ADMIN', DATE(u.create_time), 1
FROM `sys_user` u
WHERE u.is_deleted = 0
  AND u.main_role_code IN ('coach', 'teacher', 'talent', 'traffic', 'decision')
  AND NOT EXISTS (SELECT 1 FROM `member` m WHERE m.user_id = u.id);
