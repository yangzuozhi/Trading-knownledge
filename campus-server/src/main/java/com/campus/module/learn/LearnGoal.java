package com.campus.module.learn;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.time.LocalDate;
import java.time.LocalDateTime;

/** 学员学习目标/任务：既是「应学任务」的来源，也承载学员自建计划 */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
@TableName("learn_goal")
public class LearnGoal {
    @TableId(type = IdType.AUTO)
    private Long id;
    private Long userId;
    private String title;
    /** STUDY 学习 / EXAM 考试 / PRACTICE 实践 */
    private String goalType;
    private Long textbookId;
    private Long chapterId;
    private Integer targetMinutes;
    private LocalDate targetDate;
    /** HIGH / MEDIUM / LOW */
    private String priority;
    /** TODO / DOING / DONE */
    private String status;
    private LocalDateTime doneTime;
    private Integer sortNo;
    private Long creator;
    private LocalDateTime createTime;
    private Long updater;
    private LocalDateTime updateTime;
    private Integer isDeleted;
}
