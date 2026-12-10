package com.campus.module.teach;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import org.apache.ibatis.annotations.Insert;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.annotations.Select;

import java.util.List;
import java.util.Map;

@Mapper
public interface TeachClassMapper extends BaseMapper<TeachClass> {

    /** 班级列表（带讲师姓名、主教材名、排课/结课统计） */
    @Select("""
            <script>
            SELECT c.id, c.class_code AS classCode, c.name, c.textbook_id AS textbookId,
                   c.teacher_id AS teacherId, c.assistant_id AS assistantId,
                   c.start_date AS startDate, c.end_date AS endDate, c.capacity,
                   c.student_count AS studentCount, c.status, c.description, c.create_time AS createTime,
                   u.real_name AS teacherName,
                   t.title AS textbookTitle,
                   (SELECT COUNT(*) FROM teach_session s WHERE s.class_id = c.id AND s.is_deleted = 0) AS sessionCount,
                   (SELECT COUNT(*) FROM teach_session s WHERE s.class_id = c.id AND s.is_deleted = 0 AND s.status = 'FINISHED') AS finishedCount,
                   (SELECT MIN(s.start_time) FROM teach_session s WHERE s.class_id = c.id AND s.is_deleted = 0 AND s.status = 'SCHEDULED') AS nextTime
            FROM teach_class c
            LEFT JOIN sys_user u ON u.id = c.teacher_id
            LEFT JOIN textbook t ON t.id = c.textbook_id
            WHERE c.is_deleted = 0
              <if test="teacherId != null"> AND c.teacher_id = #{teacherId} </if>
              <if test="status != null and status != ''"> AND c.status = #{status} </if>
            ORDER BY c.id DESC
            </script>
            """)
    List<Map<String, Object>> selectWithStats(@Param("teacherId") Long teacherId,
                                              @Param("status") String status);

    @Select("SELECT COUNT(*) FROM teach_class WHERE class_code LIKE CONCAT('CLS-', #{year}, '-%')")
    int countByYear(@Param("year") int year);

    @Insert("INSERT INTO teach_record(session_id, class_id, attend_count, total_count, avg_score, summary, replay_url, creator) " +
            "VALUES(#{sessionId}, #{classId}, #{attend}, #{total}, #{score}, #{summary}, #{replayUrl}, #{creator})")
    int insertRecord(@Param("sessionId") long sessionId, @Param("classId") long classId,
                     @Param("attend") int attend, @Param("total") int total,
                     @Param("score") Double score, @Param("summary") String summary,
                     @Param("replayUrl") String replayUrl, @Param("creator") long creator);

    @Select("SELECT * FROM teach_record WHERE session_id = #{sessionId} LIMIT 1")
    Map<String, Object> selectRecord(@Param("sessionId") long sessionId);
}
