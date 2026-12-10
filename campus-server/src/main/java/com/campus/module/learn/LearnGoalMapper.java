package com.campus.module.learn;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.annotations.Select;

import java.util.List;
import java.util.Map;

public interface LearnGoalMapper extends BaseMapper<LearnGoal> {

    @Select("SELECT g.*, t.title AS textbookTitle, c.title AS chapterTitle " +
            "FROM learn_goal g " +
            "LEFT JOIN textbook t ON t.id = g.textbook_id " +
            "LEFT JOIN textbook_chapter c ON c.id = g.chapter_id " +
            "WHERE g.user_id = #{userId} AND g.is_deleted = 0 " +
            "ORDER BY FIELD(g.status,'DOING','TODO','DONE'), FIELD(g.priority,'HIGH','MEDIUM','LOW'), " +
            "g.target_date IS NULL, g.target_date ASC, g.id DESC")
    List<Map<String, Object>> selectMine(@Param("userId") long userId);
}
