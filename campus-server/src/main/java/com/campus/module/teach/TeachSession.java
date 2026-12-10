package com.campus.module.teach;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Builder;
import lombok.Data;

import java.time.LocalDateTime;

/** 排课/课堂：第几讲、什么形式、什么时间、讲哪一章 */
@Data
@Builder
@TableName("teach_session")
public class TeachSession {
    @TableId(type = IdType.AUTO)
    private Long id;
    private Long classId;
    private String title;
    private Long textbookId;
    private Long chapterId;
    private Integer lessonNo;
    /** LIVE 直播 / FACE 面授 / RECORDED 录播 */
    private String mode;
    private String room;
    private String liveUrl;
    private LocalDateTime startTime;
    private Integer duration;
    /** SCHEDULED / ONGOING / FINISHED / CANCELED */
    private String status;
    private Long teacherId;
    private Long videoId;
    private String replayUrl;
    private String homework;
    private Long creator;
    private LocalDateTime createTime;
    private Long updater;
    private LocalDateTime updateTime;
    private Integer isDeleted;
}
