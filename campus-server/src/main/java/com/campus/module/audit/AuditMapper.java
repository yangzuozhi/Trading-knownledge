package com.campus.module.audit;

import org.apache.ibatis.annotations.*;

public interface AuditMapper {

    @Select("SELECT audit_status FROM raw_material WHERE id = #{id}")
    String selectMaterialStatus(long id);

    @Update("UPDATE raw_material SET audit_status = #{status} WHERE id = #{id}")
    int updateMaterialStatus(@Param("id") long id, @Param("status") String status);

    @Select("SELECT id, biz_type, biz_id, action, reason, auditor, create_time " +
            "FROM audit_log WHERE biz_type = #{type} AND biz_id = #{bizId} ORDER BY id DESC")
    java.util.List<java.util.Map<String, Object>> selectHistory(@Param("type") String type,
                                                                @Param("bizId") long bizId);

    @Select("SELECT m.*, u.real_name AS creator_name FROM raw_material m " +
            "LEFT JOIN sys_user u ON u.id = m.creator " +
            "WHERE m.audit_status = #{status} ORDER BY m.id ASC LIMIT #{limit}")
    java.util.List<java.util.Map<String, Object>> selectAuditQueue(@Param("status") String status,
                                                                   @Param("limit") long limit);

    @Insert("INSERT INTO audit_log(biz_type, biz_id, action, reason, auditor) " +
            "VALUES(#{type}, #{bizId}, #{action}, #{reason}, #{auditor})")
    int insertLog(@Param("type") String type, @Param("bizId") long bizId,
                  @Param("action") String action, @Param("reason") String reason,
                  @Param("auditor") long auditor);
}
