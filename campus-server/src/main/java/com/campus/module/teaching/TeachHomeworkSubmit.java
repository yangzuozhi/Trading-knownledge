package com.campus.module.teaching;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.time.LocalDateTime;

/** 学员作业提交 + AI 批改结果 + 教师复核 */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
@TableName("teach_homework_submit")
public class TeachHomeworkSubmit {
    @TableId(type = IdType.AUTO)
    private Long id;
    private Long homeworkId;
    private Long userId;
    private String userName;
    /** 答案 JSON 数组 */
    private String answers;
    private String attachmentUrl;
    /** SUBMITTED / AI_GRADED / REVIEWED */
    private String status;
    private Integer aiScore;
    /** 逐题批改 JSON */
    private String aiDetail;
    private String aiComment;
    /** EXCELLENT / GOOD / PASS / WEAK */
    private String aiLevel;
    private LocalDateTime aiTime;
    private Integer finalScore;
    private String finalComment;
    private Long gradedBy;
    private LocalDateTime gradedTime;
    private LocalDateTime createTime;
    private LocalDateTime updateTime;
    private Integer isDeleted;
}
