package com.campus.module.member;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.annotations.Select;

import java.util.List;
import java.util.Map;

@Mapper
public interface MemberApplyMapper extends BaseMapper<MemberApply> {

    @Select("""
            <script>
            SELECT a.id, a.user_id AS userId, a.username, a.real_name AS realName, a.phone, a.email,
                   a.team_code AS teamCode, a.company, a.position, a.city, a.reason, a.status,
                   a.audit_by AS auditBy, a.audit_time AS auditTime, a.audit_note AS auditNote,
                   a.member_id AS memberId, a.create_time AS createTime,
                   r.role_name AS teamName, u.real_name AS auditName
            FROM member_apply a
            LEFT JOIN sys_role r ON r.role_code = a.team_code
            LEFT JOIN sys_user u ON u.id = a.audit_by
            WHERE 1 = 1
              <if test="status != null and status != ''"> AND a.status = #{status} </if>
              <if test="teamCode != null and teamCode != ''"> AND a.team_code = #{teamCode} </if>
            ORDER BY a.id DESC
            LIMIT #{offset}, #{limit}
            </script>
            """)
    List<Map<String, Object>> selectWithJoin(@Param("status") String status,
                                             @Param("teamCode") String teamCode,
                                             @Param("offset") long offset,
                                             @Param("limit") long limit);

    @Select("""
            <script>
            SELECT COUNT(*) FROM member_apply a WHERE 1 = 1
              <if test="status != null and status != ''"> AND a.status = #{status} </if>
              <if test="teamCode != null and teamCode != ''"> AND a.team_code = #{teamCode} </if>
            </script>
            """)
    long countWithJoin(@Param("status") String status, @Param("teamCode") String teamCode);
}
