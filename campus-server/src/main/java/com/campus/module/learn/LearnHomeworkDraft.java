package com.campus.module.learn;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.time.LocalDateTime;

/** 学员作业草稿：作答过程中自动保存，交卷后清理 */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
@TableName("learn_homework_draft")
public class LearnHomeworkDraft {
    @TableId(type = IdType.AUTO)
    private Long id;
    private Long homeworkId;
    private Long userId;
    /** [{no,text}] */
    private String answersJson;
    private Integer elapsedSec;
    private Integer version;
    private LocalDateTime createTime;
    private LocalDateTime updateTime;
}
