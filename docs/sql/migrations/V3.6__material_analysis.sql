-- =====================================================================
-- V3.6 创作中心：素材学习与六维拆解
-- 素材 → 学习（摘要/关键要点） → 六维拆解（道法术器心势） → 可转化教材建议
-- =====================================================================

CREATE TABLE IF NOT EXISTS material_analysis (
    id              BIGINT PRIMARY KEY AUTO_INCREMENT,
    material_id     BIGINT       NOT NULL COMMENT '素材 ID',
    status          VARCHAR(20)  NOT NULL DEFAULT 'DONE' COMMENT 'RUNNING / DONE / FAILED',
    engine          VARCHAR(32)  NOT NULL DEFAULT 'rule-v2' COMMENT '分析引擎版本',
    summary         VARCHAR(1000)         COMMENT '一句话摘要（学习结论）',
    key_points      TEXT                  COMMENT '关键要点（JSON 数组）',
    audience        VARCHAR(255)          COMMENT '适用人群',
    use_scene       VARCHAR(255)          COMMENT '课堂使用建议',
    main_attr       VARCHAR(16)           COMMENT '六维主属性',
    aux_attrs       VARCHAR(64)           COMMENT '辅助属性（逗号分隔）',
    level           VARCHAR(16)           COMMENT '难度级别',
    coverage        TEXT                  COMMENT '六维覆盖度（JSON: {dao:3,...}）',
    dims            TEXT                  COMMENT '六维拆解明细（JSON 数组）',
    tags            TEXT                  COMMENT '内容标签（逗号分隔）',
    teachable       INT                   COMMENT '可教性评分 0-100',
    textbook_hint   VARCHAR(500)          COMMENT '可转化教材方向建议',
    read_time       INT                   COMMENT '预计学习时长（分钟）',
    creator         BIGINT,
    create_time     DATETIME DEFAULT CURRENT_TIMESTAMP,
    update_time     DATETIME DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
    is_deleted      TINYINT  DEFAULT 0,
    UNIQUE KEY uk_material (material_id),
    KEY idx_status (status)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COMMENT='素材学习与六维拆解结果';
