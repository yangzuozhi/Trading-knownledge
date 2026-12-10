package com.campus.module.material;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.annotations.Select;

import java.util.List;
import java.util.Map;

@Mapper
public interface RawMaterialMapper extends BaseMapper<RawMaterial> {

    /** 素材列表（带库名/上传人姓名），全部条件可选 */
    @Select("""
            <script>
            SELECT m.id, m.library_id AS libraryId, m.title, m.file_url AS fileUrl, m.file_type AS fileType,
                   m.file_size AS fileSize, m.remark, m.secret_level AS secretLevel,
                   m.audit_status AS auditStatus, m.source_loc AS sourceLoc,
                   m.main_attr AS mainAttr, m.sub_attr AS subAttr, m.level,
                   m.classify_status AS classifyStatus, m.classify_score AS classifyScore,
                   m.creator, m.create_time AS createTime,
                   u.real_name AS creatorName, l.name AS libraryName, l.lib_code AS libraryCode
            FROM raw_material m
            LEFT JOIN sys_user u ON u.id = m.creator
            LEFT JOIN material_library l ON l.id = m.library_id
            WHERE m.is_deleted = 0
              <if test="libraryId != null"> AND m.library_id = #{libraryId} </if>
              <if test="auditStatus != null and auditStatus != ''"> AND m.audit_status = #{auditStatus} </if>
              <if test="fileType != null and fileType != ''"> AND m.file_type = #{fileType} </if>
              <if test="mainAttr != null and mainAttr != ''"> AND m.main_attr = #{mainAttr} </if>
              <if test="level != null and level != ''"> AND m.level = #{level} </if>
              <if test="classifyStatus != null and classifyStatus != ''"> AND m.classify_status = #{classifyStatus} </if>
              <if test="keyword != null and keyword != ''">
                AND (m.title LIKE CONCAT('%', #{keyword}, '%') OR m.remark LIKE CONCAT('%', #{keyword}, '%'))
              </if>
            ORDER BY m.id DESC
            LIMIT #{offset}, #{limit}
            </script>
            """)
    List<Map<String, Object>> selectDetailPage(@Param("libraryId") Long libraryId,
                                               @Param("auditStatus") String auditStatus,
                                               @Param("fileType") String fileType,
                                               @Param("mainAttr") String mainAttr,
                                               @Param("level") String level,
                                               @Param("classifyStatus") String classifyStatus,
                                               @Param("keyword") String keyword,
                                               @Param("offset") long offset,
                                               @Param("limit") long limit);

    @Select("""
            <script>
            SELECT COUNT(*)
            FROM raw_material m
            WHERE m.is_deleted = 0
              <if test="libraryId != null"> AND m.library_id = #{libraryId} </if>
              <if test="auditStatus != null and auditStatus != ''"> AND m.audit_status = #{auditStatus} </if>
              <if test="fileType != null and fileType != ''"> AND m.file_type = #{fileType} </if>
              <if test="mainAttr != null and mainAttr != ''"> AND m.main_attr = #{mainAttr} </if>
              <if test="level != null and level != ''"> AND m.level = #{level} </if>
              <if test="classifyStatus != null and classifyStatus != ''"> AND m.classify_status = #{classifyStatus} </if>
              <if test="keyword != null and keyword != ''">
                AND (m.title LIKE CONCAT('%', #{keyword}, '%') OR m.remark LIKE CONCAT('%', #{keyword}, '%'))
              </if>
            </script>
            """)
    long countDetail(@Param("libraryId") Long libraryId,
                     @Param("auditStatus") String auditStatus,
                     @Param("fileType") String fileType,
                     @Param("mainAttr") String mainAttr,
                     @Param("level") String level,
                     @Param("classifyStatus") String classifyStatus,
                     @Param("keyword") String keyword);

    /** 单个素材详情（带库名/上传人） */
    @Select("""
            SELECT m.id, m.library_id AS libraryId, m.title, m.file_url AS fileUrl, m.file_type AS fileType,
                   m.file_size AS fileSize, m.remark, m.secret_level AS secretLevel,
                   m.audit_status AS auditStatus, m.source_loc AS sourceLoc,
                   m.main_attr AS mainAttr, m.sub_attr AS subAttr, m.level,
                   m.classify_status AS classifyStatus, m.classify_score AS classifyScore,
                   m.creator, m.create_time AS createTime,
                   u.real_name AS creatorName, l.name AS libraryName, l.lib_code AS libraryCode
            FROM raw_material m
            LEFT JOIN sys_user u ON u.id = m.creator
            LEFT JOIN material_library l ON l.id = m.library_id
            WHERE m.id = #{id} AND m.is_deleted = 0
            """)
    Map<String, Object> selectDetailById(@Param("id") long id);

    /** 六维 × 级别 矩阵计数（用于素材库分类总览） */
    @Select("""
            <script>
            SELECT m.main_attr AS mainAttr, m.level AS level, COUNT(*) AS cnt,
                   COALESCE(SUM(m.file_size), 0) AS bytes
            FROM raw_material m
            WHERE m.is_deleted = 0
              <if test="libraryId != null"> AND m.library_id = #{libraryId} </if>
              <if test="creator != null"> AND m.creator = #{creator} </if>
            GROUP BY m.main_attr, m.level
            </script>
            """)
    List<Map<String, Object>> selectMatrix(@Param("libraryId") Long libraryId,
                                           @Param("creator") Long creator);

    /** 待分类素材（未分类 / 需重算），按库过滤 */
    @Select("""
            <script>
            SELECT m.id, m.library_id AS libraryId, m.title, m.remark, m.file_type AS fileType,
                   m.main_attr AS mainAttr, m.classify_status AS classifyStatus
            FROM raw_material m
            WHERE m.is_deleted = 0
              <if test="libraryId != null"> AND m.library_id = #{libraryId} </if>
              <if test="onlyNone"> AND (m.classify_status = 'NONE' OR m.main_attr IS NULL) </if>
            ORDER BY m.id
            </script>
            """)
    List<Map<String, Object>> selectForClassify(@Param("libraryId") Long libraryId,
                                                @Param("onlyNone") boolean onlyNone);

    /** 写回分类结果 */
    @org.apache.ibatis.annotations.Update("""
            UPDATE raw_material
               SET main_attr = #{mainAttr}, sub_attr = #{subAttr}, level = #{level},
                   classify_status = #{status}, classify_score = #{score}
             WHERE id = #{id} AND is_deleted = 0
            """)
    int updateClassify(@Param("id") long id, @Param("mainAttr") String mainAttr,
                       @Param("subAttr") String subAttr, @Param("level") String level,
                       @Param("status") String status, @Param("score") Integer score);
}
