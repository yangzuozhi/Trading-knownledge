package com.campus.module.teaching;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.annotations.Select;

import java.util.List;
import java.util.Map;

@Mapper
public interface TeachCoursewareMapper extends BaseMapper<TeachCourseware> {

    /** 课件列表（带章节/教材标题）：ownerId 为空时看全部（管理员） */
    @Select("""
            <script>
            SELECT c.id, c.owner_id AS ownerId, c.title, c.file_name AS fileName, c.file_ext AS fileExt,
                   c.file_size AS fileSize, c.content_type AS contentType, c.chapter_id AS chapterId,
                   c.textbook_id AS textbookId, c.remark, c.created_at AS createdAt,
                   ch.title AS chapterTitle, t.title AS textbookTitle, u.real_name AS ownerName
            FROM teach_courseware c
            LEFT JOIN textbook_chapter ch ON ch.id = c.chapter_id
            LEFT JOIN textbook t ON t.id = c.textbook_id
            LEFT JOIN sys_user u ON u.id = c.owner_id
            WHERE c.is_deleted = 0
              <if test="ownerId != null"> AND c.owner_id = #{ownerId} </if>
              <if test="keyword != null and keyword != ''"> AND (c.title LIKE CONCAT('%', #{keyword}, '%')
                   OR c.file_name LIKE CONCAT('%', #{keyword}, '%')) </if>
            ORDER BY c.id DESC
            </script>
            """)
    List<Map<String, Object>> selectListWithJoin(@Param("ownerId") Long ownerId,
                                                 @Param("keyword") String keyword);
}
