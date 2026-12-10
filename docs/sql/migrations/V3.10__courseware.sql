-- V3.10: 教练/讲师自传课件（备课材料）
-- 教师把做好的课件（PPT/PDF/Word/视频等）直接上传到备课中心，作为备课材料，
-- 与平台教材并列出现在「备课」视图中，可在线浏览、可关联章节、可删除。
CREATE TABLE IF NOT EXISTS teach_courseware (
    id            BIGINT AUTO_INCREMENT PRIMARY KEY,
    owner_id      BIGINT       NOT NULL COMMENT '上传人（教练/讲师用户ID）',
    title         VARCHAR(150) NOT NULL COMMENT '课件名称',
    file_name     VARCHAR(255) NOT NULL COMMENT '原始文件名（含扩展名）',
    object_key    VARCHAR(500) NOT NULL COMMENT 'MinIO 对象键',
    file_ext      VARCHAR(20)  NOT NULL DEFAULT '' COMMENT '扩展名（小写）',
    file_size     BIGINT       NOT NULL DEFAULT 0 COMMENT '字节数',
    content_type  VARCHAR(100) NOT NULL DEFAULT '' COMMENT 'MIME',
    chapter_id    BIGINT       NULL COMMENT '关联章节（可空=未关联）',
    textbook_id   BIGINT       NULL COMMENT '关联教材（可空）',
    remark        VARCHAR(300) NOT NULL DEFAULT '' COMMENT '备注',
    is_deleted    TINYINT      NOT NULL DEFAULT 0,
    created_at    DATETIME     NOT NULL DEFAULT CURRENT_TIMESTAMP,
    KEY idx_owner (owner_id, is_deleted),
    KEY idx_chapter (chapter_id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COMMENT='教师自传课件';
