-- ============================================================
-- V3.13 作业中心：学员作业重做（再提交）申请
-- 场景：作业已提交/已批改，学员想利用老师的「可补充」意见再改一版
-- 流程：学员申请 → 教练/老师同意 → 学员可重做（旧提交保留为历史版本）
-- ============================================================
CREATE TABLE IF NOT EXISTS learn_homework_redo (
  id            BIGINT       NOT NULL AUTO_INCREMENT,
  user_id       BIGINT       NOT NULL,
  homework_id   BIGINT       NOT NULL,
  submit_id     BIGINT       NULL COMMENT '针对的旧提交',
  reason        VARCHAR(500) NULL COMMENT '重做理由',
  status        VARCHAR(16)  NOT NULL DEFAULT 'PENDING' COMMENT 'PENDING 待审批/APPROVED 已同意/REJECTED 已驳回/USED 已用掉',
  reviewer      BIGINT       NULL,
  review_time   DATETIME     NULL,
  review_note   VARCHAR(500) NULL,
  creator       BIGINT       NOT NULL DEFAULT 0,
  create_time   DATETIME     NOT NULL DEFAULT CURRENT_TIMESTAMP,
  updater       BIGINT       NULL,
  update_time   DATETIME     NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
  is_deleted    TINYINT      NOT NULL DEFAULT 0,
  PRIMARY KEY (id),
  KEY idx_redo_user (user_id, homework_id, status),
  KEY idx_redo_hw (homework_id, status)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COMMENT='学员作业重做申请';
