package com.campus.module.media;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Builder;
import lombok.Data;

import java.time.LocalDateTime;

/**
 * 录制会话（录课系统）：一次录制从开始到产物归档的全过程留痕。
 * 录制中每 30s 一个分片，chunk_count/duration 由前端心跳更新，刷新页面可凭 sessionId 续录。
 */
@Data
@Builder
@TableName("record_session")
public class RecordSession {
    @TableId(type = IdType.AUTO)
    private Long id;
    /** 录制任务号 REC-yyyyMMddHHmmss */
    private String sessionNo;
    private String title;
    /** screen_only / screen_camera / camera_only / digital_human */
    private String recordMode;
    private Long textbookId;
    private Long chapterId;
    /** 产物归档到哪个素材库 */
    private Long libraryId;
    private Long dhConfigId;
    /** 数字人讲稿 / 主讲提纲 */
    private String script;
    private Integer chunkCount;
    private Integer duration;
    /** RECORDING / PAUSED / UPLOADED / FAILED */
    private String status;
    /** 产物 course_video.id */
    private Long videoId;
    private Long operatorId;
    private LocalDateTime createTime;
    private Long updater;
    private LocalDateTime updateTime;
    private Integer isDeleted;
}
