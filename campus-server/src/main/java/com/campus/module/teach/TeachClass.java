package com.campus.module.teach;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Builder;
import lombok.Data;

import java.time.LocalDate;
import java.time.LocalDateTime;

/** 教学班：讲师/教练带班授课的基本单元（一个班绑定一份主教材 + 一套排课） */
@Data
@Builder
@TableName("teach_class")
public class TeachClass {
    @TableId(type = IdType.AUTO)
    private Long id;
    private String classCode;
    private String name;
    private Long textbookId;
    private Long teacherId;
    private Long assistantId;
    private LocalDate startDate;
    private LocalDate endDate;
    private Integer capacity;
    private Integer studentCount;
    /** PLANNING 筹备中 / ONGOING 进行中 / FINISHED 已结课 */
    private String status;
    private String description;
    private Long orgId;
    private Long creator;
    private LocalDateTime createTime;
    private Long updater;
    private LocalDateTime updateTime;
    private Integer isDeleted;
}
