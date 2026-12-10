package com.campus.module.material;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Builder;
import lombok.Data;

@Data
@Builder
@TableName("raw_material")
public class RawMaterial {
    @TableId(type = IdType.AUTO)
    private Long id;
    /** 所属素材库（素材必须先入库，再在库内以列表浏览） */
    private Long libraryId;
    private String title;
    private String fileUrl;
    private String fileType;
    private Long fileSize;
    private String remark;
    private String secretLevel;
    private String auditStatus;
    private Long orgId;
    private Long creator;
    /** 六维主维度 dao/fa/shu/qi/shi/xin */
    private String mainAttr;
    /** 六维辅助维度，逗号分隔 */
    private String subAttr;
    /** 难度级别 primary/middle/high */
    private String level;
    /** 分类状态 AUTO / MANUAL / NONE */
    private String classifyStatus;
    /** 自动分类置信度 0-100 */
    private Integer classifyScore;
}
