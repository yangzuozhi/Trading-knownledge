package com.campus.module.learning;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Builder;
import lombok.Data;
import java.time.LocalDateTime;

@Data
@Builder
@TableName("study_record")
public class StudyRecord {
    @TableId(type = IdType.AUTO)
    private Long id;
    private Long userId;
    private Long textbookId;
    private Long chapterId;
    private Integer progress;
    private Integer duration;
    private Integer finished;
    private LocalDateTime lastLearnAt;
    private Long creator;
    private Long updater;
    private Integer isDeleted;
}
