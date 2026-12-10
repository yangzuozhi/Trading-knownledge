package com.campus.module.material;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.annotations.Select;

import java.util.List;
import java.util.Map;

@Mapper
public interface MaterialLibraryMapper extends BaseMapper<MaterialLibrary> {

    /** 库列表 + 实时统计（素材数、大小、各审核状态计数、最近上传时间） */
    @Select("""
            SELECT l.id, l.lib_code AS libCode, l.name, l.description, l.category,
                   l.owner_id AS ownerId, l.secret_level AS secretLevel,
                   l.creator, l.create_time AS createTime,
                   u.real_name AS ownerName,
                   COUNT(m.id)                                        AS materialCount,
                   COALESCE(SUM(m.file_size), 0)                      AS totalSize,
                   COALESCE(SUM(m.audit_status = 'PENDING'), 0)       AS pendingCount,
                   COALESCE(SUM(m.audit_status = 'AUDITING'), 0)      AS auditingCount,
                   COALESCE(SUM(m.audit_status = 'PASSED'), 0)        AS passedCount,
                   COALESCE(SUM(m.audit_status = 'REJECTED'), 0)      AS rejectedCount,
                   MAX(m.create_time)                                 AS lastUploadTime
            FROM material_library l
            LEFT JOIN sys_user u ON u.id = l.owner_id
            LEFT JOIN raw_material m ON m.library_id = l.id AND m.is_deleted = 0
            WHERE l.is_deleted = 0
            GROUP BY l.id
            ORDER BY l.id DESC
            """)
    List<Map<String, Object>> selectWithStats();

    /** 库编号序号，用于生成 MAT-YYYY-NNN */
    @Select("SELECT COUNT(*) FROM material_library WHERE lib_code LIKE CONCAT('MAT-', #{year}, '-%')")
    int countByYear(@Param("year") int year);

    /** 素材按类型分布（库详情用） */
    @Select("""
            SELECT file_type AS fileType, COUNT(*) AS cnt
            FROM raw_material
            WHERE library_id = #{libraryId} AND is_deleted = 0
            GROUP BY file_type
            """)
    List<Map<String, Object>> selectTypeDist(@Param("libraryId") long libraryId);

    /** 库维度素材类型分布（批量，用于列表卡片展示构成） */
    @Select("""
            SELECT library_id AS libraryId, file_type AS fileType, COUNT(*) AS cnt
            FROM raw_material
            WHERE is_deleted = 0
            GROUP BY library_id, file_type
            """)
    List<Map<String, Object>> selectAllTypeDist();

    /** 可作为库负责人的用户（上传/审核/教学岗） */
    @Select("""
            SELECT id, username, real_name AS realName, main_role_code AS roleCode
            FROM sys_user
            WHERE status = 1 AND is_deleted = 0
            ORDER BY id
            """)
    List<Map<String, Object>> selectOwnerCandidates();
}
