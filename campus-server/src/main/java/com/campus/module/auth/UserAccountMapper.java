package com.campus.module.auth;

import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.annotations.Select;

import java.util.List;
import java.util.Map;

/**
 * 账号 × 会员 联表查询：账号管理需要直接看到其会员档案（编号 / 所属团 / 会员状态），
 * 并支持从账号一键建档为会员，形成「一个账号一份会员档案」的统一视图。
 */
@Mapper
public interface UserAccountMapper {

    @Select("""
            <script>
            SELECT u.id, u.username, u.real_name AS realName, u.main_role_code AS mainRoleCode,
                   u.org_id AS orgId, u.status, u.create_time AS createTime,
                   m.id AS memberId, m.member_no AS memberNo, m.team_code AS teamCode,
                   m.status AS memberStatus, m.level AS memberLevel, m.headline,
                   mr.role_name AS teamName
            FROM sys_user u
            LEFT JOIN member m ON m.user_id = u.id AND m.is_deleted = 0
            LEFT JOIN sys_role mr ON mr.role_code = m.team_code
            WHERE u.is_deleted = 0
              <if test="roleCode != null and roleCode != ''"> AND u.main_role_code = #{roleCode} </if>
              <if test="keyword != null and keyword != ''">
                AND (u.username LIKE CONCAT('%', #{keyword}, '%')
                  OR u.real_name LIKE CONCAT('%', #{keyword}, '%')
                  OR m.member_no LIKE CONCAT('%', #{keyword}, '%'))
              </if>
            ORDER BY u.id DESC
            LIMIT #{offset}, #{limit}
            </script>
            """)
    List<Map<String, Object>> selectPage(@Param("roleCode") String roleCode,
                                         @Param("keyword") String keyword,
                                         @Param("offset") long offset,
                                         @Param("limit") long limit);

    @Select("""
            <script>
            SELECT COUNT(*) FROM sys_user u
            LEFT JOIN member m ON m.user_id = u.id AND m.is_deleted = 0
            WHERE u.is_deleted = 0
              <if test="roleCode != null and roleCode != ''"> AND u.main_role_code = #{roleCode} </if>
              <if test="keyword != null and keyword != ''">
                AND (u.username LIKE CONCAT('%', #{keyword}, '%')
                  OR u.real_name LIKE CONCAT('%', #{keyword}, '%')
                  OR m.member_no LIKE CONCAT('%', #{keyword}, '%'))
              </if>
            </script>
            """)
    long countPage(@Param("roleCode") String roleCode,
                   @Param("keyword") String keyword);
}
