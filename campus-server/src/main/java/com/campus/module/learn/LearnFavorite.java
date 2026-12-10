package com.campus.module.learn;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.time.LocalDateTime;

/** 学员收藏：教材 / 课件 */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
@TableName("learn_favorite")
public class LearnFavorite {
    @TableId(type = IdType.AUTO)
    private Long id;
    private Long userId;
    /** TEXTBOOK / COURSEWARE */
    private String bizType;
    private Long bizId;
    private String title;
    private Long creator;
    private LocalDateTime createTime;
    private Integer isDeleted;
}
