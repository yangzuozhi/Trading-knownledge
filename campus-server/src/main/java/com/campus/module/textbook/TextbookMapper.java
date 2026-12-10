package com.campus.module.textbook;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import org.apache.ibatis.annotations.Delete;
import org.apache.ibatis.annotations.Insert;
import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.annotations.Select;
import org.apache.ibatis.annotations.Update;
import java.util.List;
import java.util.Map;

public interface TextbookMapper extends BaseMapper<Textbook> {

    @Insert("INSERT INTO textbook_role(textbook_id, role_code) VALUES(#{tbId}, #{roleCode})")
    int insertRole(@Param("tbId") long tbId, @Param("roleCode") String roleCode);

    @Insert("INSERT INTO textbook_attr(textbook_id, attr_code, is_aux) VALUES(#{tbId}, #{attrCode}, #{isAux})")
    int insertAttr(@Param("tbId") long tbId, @Param("attrCode") String attrCode, @Param("isAux") int isAux);

    @Delete("DELETE FROM textbook_role WHERE textbook_id = #{tbId}")
    int clearRoles(@Param("tbId") long tbId);

    @Delete("DELETE FROM textbook_attr WHERE textbook_id = #{tbId}")
    int clearAttrs(@Param("tbId") long tbId);

    @Select("SELECT role_code FROM textbook_role WHERE textbook_id = #{tbId}")
    List<String> selectRoles(@Param("tbId") long tbId);

    @Select("SELECT attr_code FROM textbook_attr WHERE textbook_id = #{tbId} ORDER BY is_aux ASC")
    List<String> selectAttrs(@Param("tbId") long tbId);

    @Insert("INSERT INTO textbook_chapter(textbook_id, title, sort_no, duration) " +
            "VALUES(#{tbId}, #{title}, #{sortNo}, #{duration})")
    int insertChapter(@Param("tbId") long tbId, @Param("title") String title,
                      @Param("sortNo") int sortNo, @Param("duration") Integer duration);

    @Select("""
            SELECT id, textbook_id AS textbookId, title, sort_no AS sortNo,
                   content_url AS contentUrl, duration
            FROM textbook_chapter WHERE textbook_id = #{tbId} ORDER BY sort_no ASC
            """)
    List<Map<String, Object>> selectChapters(@Param("tbId") long tbId);

    @Delete("DELETE FROM textbook_chapter WHERE textbook_id = #{tbId}")
    int clearChapters(@Param("tbId") long tbId);

    @Update("UPDATE textbook_chapter SET title = #{title}, duration = #{duration} WHERE id = #{id}")
    int updateChapter(@Param("id") long id, @Param("title") String title,
                      @Param("duration") Integer duration);

    /** 教材列表（带来源素材标题/库名，备课中心追溯用） */
    @Select("""
            <script>
            SELECT t.id, t.title, t.description, t.content_type AS contentType, t.difficulty,
                   t.main_attr AS mainAttr, t.duration, t.status, t.creator, t.create_time AS createTime,
                   t.source_material_id AS sourceMaterialId,
                   m.title AS sourceMaterialTitle, l.name AS sourceLibraryName,
                   u.real_name AS creatorName
            FROM textbook t
            LEFT JOIN raw_material m ON m.id = t.source_material_id
            LEFT JOIN material_library l ON l.id = m.library_id
            LEFT JOIN sys_user u ON u.id = t.creator
            WHERE t.is_deleted = 0
              <if test="creator != null"> AND t.creator = #{creator} </if>
              <if test="status != null"> AND t.status = #{status} </if>
            ORDER BY t.id DESC
            LIMIT #{offset}, #{limit}
            </script>
            """)
    List<Map<String, Object>> selectWorkbench(@Param("creator") Long creator,
                                              @Param("status") Integer status,
                                              @Param("offset") long offset,
                                              @Param("limit") long limit);

    @Select("""
            <script>
            SELECT COUNT(*) FROM textbook t
            WHERE t.is_deleted = 0
              <if test="creator != null"> AND t.creator = #{creator} </if>
              <if test="status != null"> AND t.status = #{status} </if>
            </script>
            """)
    long countWorkbench(@Param("creator") Long creator, @Param("status") Integer status);
}
