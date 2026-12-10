-- V3.8: 视频解读 —— 视频素材可提炼为文字稿与讲义 PPT
ALTER TABLE creation_work
    ADD COLUMN transcript_url VARCHAR(255) NULL COMMENT '文字稿下载地址' AFTER ppt_url,
    ADD COLUMN summary TEXT NULL COMMENT '内容摘要' AFTER transcript_url,
    ADD COLUMN keywords VARCHAR(255) NULL COMMENT '关键词，逗号分隔' AFTER summary;

ALTER TABLE creation_work
    MODIFY COLUMN source_type VARCHAR(20) NOT NULL COMMENT '源类型：ppt / doc / pdf / video';
