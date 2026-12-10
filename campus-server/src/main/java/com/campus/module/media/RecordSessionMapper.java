package com.campus.module.media;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import org.apache.ibatis.annotations.Insert;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.annotations.Select;

import java.util.List;
import java.util.Map;

@Mapper
public interface RecordSessionMapper extends BaseMapper<RecordSession> {

    @Insert("INSERT INTO raw_material(library_id, title, file_url, file_type, file_size, remark, secret_level, " +
            "audit_status, org_id, creator) VALUES(#{libraryId}, #{title}, #{fileUrl}, 'video', #{fileSize}, " +
            "#{remark}, 'internal', 'PENDING', 1, #{creator})")
    int insertMaterialAsVideo(@Param("libraryId") long libraryId, @Param("title") String title,
                              @Param("fileUrl") String fileUrl, @Param("fileSize") Long fileSize,
                              @Param("remark") String remark, @Param("creator") long creator);

    @Select("SELECT LAST_INSERT_ID()")
    long lastInsertId();

    /** 录制记录列表（带教材名、库名、产物状态） */
    @Select("""
            <script>
            SELECT r.id, r.session_no AS sessionNo, r.title, r.record_mode AS recordMode,
                   r.textbook_id AS textbookId, r.chapter_id AS chapterId, r.library_id AS libraryId,
                   r.dh_config_id AS dhConfigId, r.chunk_count AS chunkCount, r.duration,
                   r.status, r.video_id AS videoId, r.operator_id AS operatorId, r.create_time AS createTime,
                   r.script,
                   t.title AS textbookTitle, l.name AS libraryName,
                   u.real_name AS operatorName,
                   v.audit_status AS videoStatus, v.play_url AS playUrl, v.has_subtitle AS hasSubtitle,
                   v.material_id AS materialId
            FROM record_session r
            LEFT JOIN textbook t ON t.id = r.textbook_id
            LEFT JOIN material_library l ON l.id = r.library_id
            LEFT JOIN sys_user u ON u.id = r.operator_id
            LEFT JOIN course_video v ON v.id = r.video_id
            WHERE r.is_deleted = 0
              <if test="operatorId != null"> AND r.operator_id = #{operatorId} </if>
              <if test="status != null and status != ''"> AND r.status = #{status} </if>
            ORDER BY r.id DESC
            LIMIT 100
            </script>
            """)
    List<Map<String, Object>> selectWithJoin(@Param("operatorId") Long operatorId,
                                             @Param("status") String status);

    /** 录课统计：录制场次、累计时长、待处理/已就绪产物、已归档素材 */
    @Select("""
            SELECT COUNT(*) AS totalSessions,
                   COALESCE(SUM(duration), 0) AS totalSeconds,
                   COALESCE(SUM(status = 'RECORDING'), 0) AS recording,
                   COALESCE(SUM(status = 'UPLOADED'), 0) AS uploaded
            FROM record_session
            WHERE is_deleted = 0 AND operator_id = #{operatorId}
            """)
    Map<String, Object> selectStat(@Param("operatorId") long operatorId);

    /** 数字人形象预设 */
    @Select("SELECT id, figure_code AS figureCode, figure_name AS figureName, layout, scale, " +
            "action_mode AS actionMode FROM digital_human_config WHERE status = 1 ORDER BY id")
    List<Map<String, Object>> selectDigitalHumans();
}
