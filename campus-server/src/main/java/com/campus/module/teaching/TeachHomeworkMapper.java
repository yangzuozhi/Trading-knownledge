package com.campus.module.teaching;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.annotations.Select;

import java.util.List;
import java.util.Map;

@Mapper
public interface TeachHomeworkMapper extends BaseMapper<TeachHomework> {

    /** 作业列表：带课次/班级/教材标题与提交、待批改统计 */
    @Select("""
            <script>
            SELECT h.id, h.session_id AS sessionId, h.class_id AS classId, h.textbook_id AS textbookId,
                   h.chapter_id AS chapterId, h.title, h.hw_type AS hwType, h.description,
                   h.deadline, h.status, h.create_time AS createTime, h.questions,
                   s.title AS sessionTitle, c.name AS className, t.title AS textbookTitle,
                   ch.title AS chapterTitle,
                   (SELECT COUNT(*) FROM teach_homework_submit x
                     WHERE x.homework_id = h.id AND x.is_deleted = 0) AS submitCount,
                   (SELECT COUNT(*) FROM teach_homework_submit x
                     WHERE x.homework_id = h.id AND x.is_deleted = 0 AND x.status = 'SUBMITTED') AS pendingCount,
                   (SELECT COUNT(*) FROM teach_homework_submit x
                     WHERE x.homework_id = h.id AND x.is_deleted = 0 AND x.status = 'REVIEWED') AS reviewedCount,
                   (SELECT ROUND(AVG(COALESCE(x.final_score, x.ai_score)), 1) FROM teach_homework_submit x
                     WHERE x.homework_id = h.id AND x.is_deleted = 0 AND COALESCE(x.final_score, x.ai_score) IS NOT NULL) AS avgScore
            FROM teach_homework h
            LEFT JOIN teach_session s ON s.id = h.session_id
            LEFT JOIN teach_class c ON c.id = h.class_id
            LEFT JOIN textbook t ON t.id = h.textbook_id
            LEFT JOIN textbook_chapter ch ON ch.id = h.chapter_id
            WHERE h.is_deleted = 0
              <if test="sessionId != null"> AND h.session_id = #{sessionId} </if>
              <if test="status != null and status != ''"> AND h.status = #{status} </if>
              <if test="creatorId != null"> AND h.created_by = #{creatorId} </if>
            ORDER BY h.id DESC
            </script>
            """)
    List<Map<String, Object>> selectWithStats(@Param("sessionId") Long sessionId,
                                              @Param("status") String status,
                                              @Param("creatorId") Long creatorId);
}
