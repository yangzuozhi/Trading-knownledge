package com.campus.module.agent;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Builder;
import lombok.Data;

@Data
@Builder
@TableName("process_task")
public class ProcessTask {
    @TableId(type = IdType.AUTO)
    private Long id;
    private Long materialId;
    private String taskType;
    private String resultJson;
    private String status;
    private Long confirmor;
    private Long creator;
}
