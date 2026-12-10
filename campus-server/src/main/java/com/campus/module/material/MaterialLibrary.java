package com.campus.module.material;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;

import java.time.LocalDateTime;

/**
 * 素材库（素材的组织容器）：一次训练营 / 一门课 / 一个专题 = 一个库。
 * 素材必须先归属某个库，素材列表以库为单位浏览（PRD 素材上传后的归档诉求）。
 */
@Data
@TableName("material_library")
public class MaterialLibrary {
    @TableId(type = IdType.AUTO)
    private Long id;
    /** 库编号，人工可读，如 MAT-2026-001 */
    private String libCode;
    private String name;
    private String description;
    /** business/product/resource/case/media/other */
    private String category;
    /** 库负责人 */
    private Long ownerId;
    /** 库默认密级 internal/public/position */
    private String secretLevel;
    private Long orgId;
    private Long creator;
    private LocalDateTime createTime;
    private Long updater;
    private LocalDateTime updateTime;
    private Integer isDeleted;
}
