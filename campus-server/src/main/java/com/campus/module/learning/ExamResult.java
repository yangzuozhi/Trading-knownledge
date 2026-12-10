package com.campus.module.learning;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Builder;
import lombok.Data;

@Data
@Builder
@TableName("exam_result")
public class ExamResult {
    @TableId(type = IdType.AUTO)
    private Long id;
    private Long userId;
    private Long textbookId;
    private String answersJson;
    private Integer score;
    private Integer passed;
    private String feedback;
    private Long creator;
}
