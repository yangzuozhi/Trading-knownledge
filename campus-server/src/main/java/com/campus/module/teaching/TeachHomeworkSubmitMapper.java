package com.campus.module.teaching;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.annotations.Select;

import java.util.List;
import java.util.Map;

@Mapper
public interface TeachHomeworkSubmitMapper extends BaseMapper<TeachHomeworkSubmit> {

    @Select("""
            SELECT s.id, s.homework_id AS homeworkId, s.user_id AS userId, s.user_name AS userName,
                   s.answers, s.attachment_url AS attachmentUrl, s.status,
                   s.ai_score AS aiScore, s.ai_detail AS aiDetail, s.ai_comment AS aiComment,
                   s.ai_level AS aiLevel, s.ai_time AS aiTime,
                   s.final_score AS finalScore, s.final_comment AS finalComment,
                   s.graded_by AS gradedBy, s.graded_time AS gradedTime,
                   s.create_time AS createTime
            FROM teach_homework_submit s
            WHERE s.homework_id = #{homeworkId} AND s.is_deleted = 0
            ORDER BY s.id ASC
            """)
    List<Map<String, Object>> selectByHomework(@Param("homeworkId") long homeworkId);
}
