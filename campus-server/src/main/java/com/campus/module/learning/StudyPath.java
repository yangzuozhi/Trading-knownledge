package com.campus.module.learning;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;

@Data
@TableName("study_path")
public class StudyPath {
    @TableId(type = IdType.AUTO)
    private Long id;
    private String roleCode;
    private Integer stageNo;
    private Long textbookId;
    private Long prevStageId;
}
