package com.campus.module.agent;

import com.baomidou.mybatisplus.annotation.*;
import lombok.Data;

import java.time.LocalDateTime;

/** 素材学习与六维拆解结果（一份素材一份分析） */
@Data
@TableName("material_analysis")
public class MaterialAnalysis {

    @TableId(type = IdType.AUTO)
    private Long id;

    private Long materialId;
    private String status;
    private String engine;
    private String summary;
    private String keyPoints;
    private String audience;
    private String useScene;
    private String mainAttr;
    private String auxAttrs;
    private String level;
    private String coverage;
    private String dims;
    private String tags;
    private Integer teachable;
    private String textbookHint;
    private Integer readTime;

    private Long creator;
    @TableField(fill = FieldFill.INSERT)
    private LocalDateTime createTime;
    @TableField(fill = FieldFill.INSERT_UPDATE)
    private LocalDateTime updateTime;
    @TableLogic
    private Integer isDeleted;
}
