package com.campus.module.learn;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.time.LocalDateTime;

/** 学员学习笔记：绑定教材/章节，可记录视频进度点，便于回看定位 */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
@TableName("learn_note")
public class LearnNote {
    @TableId(type = IdType.AUTO)
    private Long id;
    private Long userId;
    private Long textbookId;
    private Long chapterId;
    private String title;
    private String content;
    private String tags;
    /** 记录时视频进度（秒） */
    private Integer minuteSec;
    private Integer pinned;
    private Long creator;
    private LocalDateTime createTime;
    private Long updater;
    private LocalDateTime updateTime;
    private Integer isDeleted;
}
