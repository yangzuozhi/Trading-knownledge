-- V3.7 创作工坊：基于素材生成演说词、配音、讲解视频与讲义 PPT
USE campus;

CREATE TABLE IF NOT EXISTS creation_work (
    id             BIGINT AUTO_INCREMENT PRIMARY KEY,
    work_no        VARCHAR(32)  NOT NULL,
    material_id    BIGINT       NOT NULL,
    material_title VARCHAR(200),
    title          VARCHAR(200) NOT NULL,
    source_type    VARCHAR(16)  NOT NULL COMMENT 'ppt/doc/pdf',
    doc_kind       VARCHAR(16)  COMMENT 'SLIDES/DOCUMENT（引擎识别）',
    detected       VARCHAR(300) COMMENT '识别结论描述',
    render_mode    VARCHAR(16)  NOT NULL DEFAULT 'ORIGINAL' COMMENT 'ORIGINAL 原貌 / SLIDES 重排讲义',
    script_source  VARCHAR(16)  NOT NULL DEFAULT 'GENERATED' COMMENT 'GENERATED 生成 / ORIGINAL 原文',
    voice          VARCHAR(64),
    rate           VARCHAR(16)  DEFAULT '+0%',
    want_video     TINYINT      DEFAULT 1,
    want_audio     TINYINT      DEFAULT 1,
    want_ppt       TINYINT      DEFAULT 0,
    status         VARCHAR(24)  NOT NULL DEFAULT 'PENDING' COMMENT 'PENDING/RUNNING/SUCCESS/FAILED',
    progress       INT          DEFAULT 0,
    stage_text     VARCHAR(200),
    page_count     INT          DEFAULT 0,
    duration_sec   INT          DEFAULT 0,
    video_url      VARCHAR(300),
    audio_url      VARCHAR(300),
    ppt_url        VARCHAR(300),
    cover_url      VARCHAR(300),
    error_msg      VARCHAR(500),
    creator        BIGINT,
    create_time    DATETIME     NOT NULL DEFAULT CURRENT_TIMESTAMP,
    update_time    DATETIME     NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
    is_deleted     TINYINT      NOT NULL DEFAULT 0,
    KEY idx_material (material_id),
    KEY idx_status (status),
    KEY idx_create (create_time)
) ENGINE = InnoDB DEFAULT CHARSET = utf8mb4 COMMENT = '创作作品';

CREATE TABLE IF NOT EXISTS creation_segment (
    id          BIGINT AUTO_INCREMENT PRIMARY KEY,
    work_id     BIGINT      NOT NULL,
    page_no     INT         NOT NULL,
    title       VARCHAR(300),
    script      TEXT COMMENT '演说词',
    audio_url   VARCHAR(300) COMMENT '该页配音',
    image_url   VARCHAR(300) COMMENT '该页画面',
    duration_ms INT         DEFAULT 0,
    create_time DATETIME    NOT NULL DEFAULT CURRENT_TIMESTAMP,
    KEY idx_work (work_id)
) ENGINE = InnoDB DEFAULT CHARSET = utf8mb4 COMMENT = '作品分段：逐页演说词与配音';

-- 权限：创作工坊沿用 teach:all（sys_permission id=5，已在 V2 分配，无需变更）
