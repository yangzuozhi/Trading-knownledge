package com.campus.module.textbook;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Builder;
import lombok.Data;

@Data
@Builder
@TableName("textbook")
public class Textbook {
    @TableId(type = IdType.AUTO)
    private Long id;
    private String title;
    private String description;
    private String contentType;
    private String difficulty;
    private String viewPermission;
    private String accessPassword;
    private String fileUrl;
    private Integer duration;
    private Long sourceMaterialId;
    private String sourceLoc;
    private String mainAttr;
    private Long orgId;
    private Long creator;
    private Long updater;
    private Integer isDeleted;
    private Integer status;
}
