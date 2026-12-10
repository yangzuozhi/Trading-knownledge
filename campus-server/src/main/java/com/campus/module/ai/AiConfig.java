package com.campus.module.ai;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.math.BigDecimal;
import java.time.LocalDateTime;

/**
 * AI 模型配置（单行，id=1）。
 *
 * <p>优先级：本表配置 &gt; 环境变量（CAMPUS_LLM_*）&gt; 默认值。
 * 表里 enabled=0 或 api_key 为空时，批改与出题自动回落到内置规则引擎，业务不中断。</p>
 */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
@TableName("sys_ai_config")
public class AiConfig {
    @TableId(type = IdType.AUTO)
    private Long id;
    private Integer enabled;
    private String provider;
    private String baseUrl;
    private String apiKey;
    private String model;
    private BigDecimal temperature;
    private Integer timeoutSec;
    private Integer graderEnabled;
    private Integer generatorEnabled;
    private LocalDateTime lastTestAt;
    private Integer lastTestOk;
    private String lastTestMsg;
    private Long creator;
    private LocalDateTime createTime;
    private Long updater;
    private LocalDateTime updateTime;
    private Integer isDeleted;
}
