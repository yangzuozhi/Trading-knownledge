package com.campus.module.learning;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;

@Data
@TableName("exam_question")
public class ExamQuestion {
    @TableId(type = IdType.AUTO)
    private Long id;
    private Long textbookId;
    private String qType;
    private String content;
    private String optionsJson;
    private String answer;
    private Integer score;
    private String analysis;
}
