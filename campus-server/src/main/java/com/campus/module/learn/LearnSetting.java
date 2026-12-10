package com.campus.module.learn;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.time.LocalDateTime;

/** 学员学习偏好设置：一个学员一行，缺失时按默认值返回 */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
@TableName("learn_setting")
public class LearnSetting {
    @TableId(type = IdType.AUTO)
    private Long id;
    private Long userId;
    /** 每日学习目标（分钟） */
    private Integer dailyMinutes;
    private String remindTime;
    private Integer remindEnabled;
    private Integer emailEnabled;
    private Integer smsEnabled;
    private Integer homeworkNotice;
    private Integer liveNotice;
    private Integer gradeNotice;
    private String playSpeed;
    private Integer subtitleOn;
    private String theme;
    private String fontSize;
    private LocalDateTime createTime;
    private LocalDateTime updateTime;
}
