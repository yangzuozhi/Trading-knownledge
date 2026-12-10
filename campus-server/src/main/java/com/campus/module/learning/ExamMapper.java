package com.campus.module.learning;

import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.annotations.Select;
import java.util.List;

public interface ExamMapper {

    @Select("SELECT id, q_type, content, options_json, score FROM exam_question " +
            "WHERE textbook_id = #{tbId} ORDER BY id ASC LIMIT 20")
    List<java.util.Map<String, Object>> selectQuestions(@Param("tbId") long tbId);

    @Select("SELECT id, q_type, answer, score FROM exam_question WHERE textbook_id = #{tbId}")
    List<ExamQuestion> selectAnswers(@Param("tbId") long tbId);

    @org.apache.ibatis.annotations.Insert("INSERT INTO exam_result(user_id, textbook_id, answers_json, score, passed, creator) " +
            "VALUES(#{userId}, #{tbId}, #{answersJson}, #{score}, #{passed}, #{userId})")
    int insertResult(@Param("userId") long userId, @Param("tbId") long tbId,
                     @Param("answersJson") String answersJson, @Param("score") int score,
                     @Param("passed") int passed);
}
