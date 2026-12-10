package com.campus.module.teaching;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.time.LocalDateTime;

/** 课后作业：由课次（或教材章节）布置，题目以 JSON 存储，支持模板生成与人工编辑 */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
@TableName("teach_homework")
public class TeachHomework {
    @TableId(type = IdType.AUTO)
    private Long id;
    private Long sessionId;
    private Long classId;
    private Long textbookId;
    private Long chapterId;
    private String title;
    /** EXERCISE 练习题 / CASE 案例分析 / PRACTICE 实践任务 */
    private String hwType;
    /** 题目 JSON 数组 */
    private String questions;
    private String description;
    private LocalDateTime deadline;
    /** DRAFT / PUBLISHED / CLOSED */
    private String status;
    private Long createdBy;
    private LocalDateTime createTime;
    private Long updater;
    private LocalDateTime updateTime;
    private Integer isDeleted;
}
