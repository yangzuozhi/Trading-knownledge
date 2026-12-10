package com.campus.module.learn;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.time.LocalDate;
import java.time.LocalDateTime;

/** 学员每日学习统计：打卡日历 / 趋势图数据源 */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
@TableName("learn_daily_stat")
public class LearnDailyStat {
    @TableId(type = IdType.AUTO)
    private Long id;
    private Long userId;
    private LocalDate statDate;
    private Integer minutes;
    private Integer chapters;
    private Integer homeworkCnt;
    private Integer points;
    private LocalDateTime createTime;
    private LocalDateTime updateTime;
}
