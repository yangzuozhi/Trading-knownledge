package com.campus.module.learn;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import org.apache.ibatis.annotations.Insert;
import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.annotations.Select;

import java.util.List;
import java.util.Map;

public interface LearnDailyStatMapper extends BaseMapper<LearnDailyStat> {

    /** 累加当日统计（无记录则插入）。用于心跳、打卡、交作业时轻量打点 */
    @Insert("INSERT INTO learn_daily_stat(user_id, stat_date, minutes, chapters, homework_cnt, points) " +
            "VALUES(#{userId}, #{date}, #{minutes}, #{chapters}, #{homework}, #{points}) " +
            "ON DUPLICATE KEY UPDATE minutes = minutes + #{minutes}, chapters = chapters + #{chapters}, " +
            "homework_cnt = homework_cnt + #{homework}, points = points + #{points}")
    int bump(@Param("userId") long userId, @Param("date") String date, @Param("minutes") int minutes,
             @Param("chapters") int chapters, @Param("homework") int homework, @Param("points") int points);

    @Select("SELECT stat_date AS statDate, minutes, chapters, homework_cnt AS homeworkCnt, points " +
            "FROM learn_daily_stat WHERE user_id = #{userId} AND stat_date >= #{from} ORDER BY stat_date ASC")
    List<Map<String, Object>> range(@Param("userId") long userId, @Param("from") String from);
}
