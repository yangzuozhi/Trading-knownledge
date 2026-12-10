package com.campus.module.teach;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.annotations.Select;

import java.util.List;
import java.util.Map;

@Mapper
public interface TeachSessionMapper extends BaseMapper<TeachSession> {

    /** 排课列表（带班级名、教材名、章节名、录像状态） */
    @Select("""
            <script>
            SELECT s.id, s.class_id AS classId, s.title, s.textbook_id AS textbookId,
                   s.chapter_id AS chapterId, s.lesson_no AS lessonNo, s.mode, s.room,
                   s.live_url AS liveUrl, s.start_time AS startTime, s.duration, s.status,
                   s.teacher_id AS teacherId, s.video_id AS videoId, s.replay_url AS replayUrl,
                   s.homework,
                   c.name AS className, c.class_code AS classCode,
                   t.title AS textbookTitle,
                   ch.title AS chapterTitle,
                   u.real_name AS teacherName,
                   v.audit_status AS videoStatus, v.duration AS videoDuration
            FROM teach_session s
            LEFT JOIN teach_class c ON c.id = s.class_id
            LEFT JOIN textbook t ON t.id = s.textbook_id
            LEFT JOIN textbook_chapter ch ON ch.id = s.chapter_id
            LEFT JOIN sys_user u ON u.id = s.teacher_id
            LEFT JOIN course_video v ON v.id = s.video_id
            WHERE s.is_deleted = 0
              <if test="teacherId != null"> AND s.teacher_id = #{teacherId} </if>
              <if test="classId != null"> AND s.class_id = #{classId} </if>
              <if test="status != null and status != ''"> AND s.status = #{status} </if>
            ORDER BY s.start_time ASC
            </script>
            """)
    List<Map<String, Object>> selectWithJoin(@Param("teacherId") Long teacherId,
                                             @Param("classId") Long classId,
                                             @Param("status") String status);

    /** 讲师授课概览：总课时、已结课、未来 7 天待上、覆盖学员 */
    @Select("""
            SELECT
              COUNT(*)                                                   AS totalSessions,
              COALESCE(SUM(CASE WHEN status = 'FINISHED' THEN 1 ELSE 0 END), 0) AS finishedSessions,
              COALESCE(SUM(CASE WHEN status = 'SCHEDULED' AND start_time >= NOW() THEN 1 ELSE 0 END), 0) AS upcomingSessions,
              COALESCE(SUM(CASE WHEN status = 'FINISHED' THEN duration ELSE 0 END), 0) AS finishedMinutes
            FROM teach_session
            WHERE is_deleted = 0 AND teacher_id = #{teacherId}
            """)
    Map<String, Object> selectOverview(@Param("teacherId") long teacherId);
}
