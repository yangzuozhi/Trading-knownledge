package com.campus.module.media;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Builder;
import lombok.Data;

@Data
@Builder
@TableName("course_video")
public class CourseVideo {
    @TableId(type = IdType.AUTO)
    private Long id;
    /** 来源录制会话 */
    private Long recordSessionId;
    private Long textbookId;
    /** 归档素材库 */
    private Long libraryId;
    /** 归档后生成的素材ID */
    private Long materialId;
    private String title;
    private String recordMode;
    private Integer isDigitalHuman;
    private String actionMode;
    private Long dhConfigId;
    private String rawUrl;
    private String playUrl;
    private String subtitleUrl;
    private String chaptersJson;
    private String auditStatus;
    private Integer duration;
    /** 是否已生成 AI 字幕 */
    private Integer hasSubtitle;
    private Long creator;
    private Long updater;
    private Integer isDeleted;
}
