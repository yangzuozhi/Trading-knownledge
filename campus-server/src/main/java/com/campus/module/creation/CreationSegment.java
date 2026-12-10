package com.campus.module.creation;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.NoArgsConstructor;
import lombok.Data;

/** 作品分段：每一页/每一段的演说词、配音与画面。 */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
@TableName("creation_segment")
public class CreationSegment {
    @TableId(type = IdType.AUTO)
    private Long id;
    private Long workId;
    private Integer pageNo;
    private String title;
    private String script;
    private String audioUrl;
    private String imageUrl;
    private Integer durationMs;
    private java.time.LocalDateTime createTime;
}
