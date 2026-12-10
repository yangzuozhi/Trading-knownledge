package com.campus.module.member;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.annotations.Select;

import java.util.List;
import java.util.Map;

@Mapper
public interface MemberMapper extends BaseMapper<Member> {

    /** 会员列表（带账号、所属团名称），条件全可选 */
    @Select("""
            <script>
            SELECT m.id, m.member_no AS memberNo, m.user_id AS userId, m.team_code AS teamCode,
                   m.real_name AS realName, m.phone, m.email, m.company, m.position, m.city,
                   m.level, m.points, m.status, m.source, m.join_date AS joinDate, m.remark,
                   m.avatar, m.photo, m.title, m.industry, m.headline, m.view_count AS viewCount,
                   m.create_time AS createTime,
                   u.username, u.status AS accountStatus, r.role_name AS teamName
            FROM member m
            LEFT JOIN sys_user u ON u.id = m.user_id
            LEFT JOIN sys_role r ON r.role_code = m.team_code
            WHERE m.is_deleted = 0
              <if test="teamCode != null and teamCode != ''"> AND m.team_code = #{teamCode} </if>
              <if test="status != null and status != ''"> AND m.status = #{status} </if>
              <if test="level != null and level != ''"> AND m.level = #{level} </if>
              <if test="keyword != null and keyword != ''">
                AND (m.real_name LIKE CONCAT('%', #{keyword}, '%')
                  OR m.member_no LIKE CONCAT('%', #{keyword}, '%')
                  OR m.phone LIKE CONCAT('%', #{keyword}, '%')
                  OR u.username LIKE CONCAT('%', #{keyword}, '%'))
              </if>
            ORDER BY m.id DESC
            LIMIT #{offset}, #{limit}
            </script>
            """)
    List<Map<String, Object>> selectWithJoin(@Param("teamCode") String teamCode,
                                             @Param("status") String status,
                                             @Param("level") String level,
                                             @Param("keyword") String keyword,
                                             @Param("offset") long offset,
                                             @Param("limit") long limit);

    @Select("""
            <script>
            SELECT COUNT(*) FROM member m
            LEFT JOIN sys_user u ON u.id = m.user_id
            WHERE m.is_deleted = 0
              <if test="teamCode != null and teamCode != ''"> AND m.team_code = #{teamCode} </if>
              <if test="status != null and status != ''"> AND m.status = #{status} </if>
              <if test="level != null and level != ''"> AND m.level = #{level} </if>
              <if test="keyword != null and keyword != ''">
                AND (m.real_name LIKE CONCAT('%', #{keyword}, '%')
                  OR m.member_no LIKE CONCAT('%', #{keyword}, '%')
                  OR m.phone LIKE CONCAT('%', #{keyword}, '%')
                  OR u.username LIKE CONCAT('%', #{keyword}, '%'))
              </if>
            </script>
            """)
    long countWithJoin(@Param("teamCode") String teamCode,
                       @Param("status") String status,
                       @Param("level") String level,
                       @Param("keyword") String keyword);

    /** 按团统计（人数 / 活跃 / 待审 / 积分合计） */
    @Select("""
            SELECT m.team_code AS teamCode, COUNT(*) AS total,
                   COALESCE(SUM(m.status = 'ACTIVE'), 0) AS active,
                   COALESCE(SUM(m.status = 'DISABLED'), 0) AS disabled,
                   COALESCE(SUM(m.points), 0) AS points
            FROM member m WHERE m.is_deleted = 0
            GROUP BY m.team_code
            """)
    List<Map<String, Object>> selectTeamStats();

    /** 按来源统计 */
    @Select("SELECT source, COUNT(*) AS cnt FROM member WHERE is_deleted = 0 GROUP BY source")
    List<Map<String, Object>> selectSourceStats();

    @Select("SELECT COUNT(*) FROM member WHERE is_deleted = 0 AND member_no LIKE CONCAT('MBR-', #{year}, '-%')")
    long countByYear(@Param("year") String year);

    /** 五团候选账号（有账号但还没有会员档案） */
    @Select("""
            SELECT u.id AS userId, u.username, u.real_name AS realName, u.main_role_code AS roleCode
            FROM sys_user u
            WHERE u.is_deleted = 0
              AND u.main_role_code IN ('coach','teacher','talent','traffic','decision')
              AND NOT EXISTS (SELECT 1 FROM member m WHERE m.user_id = u.id AND m.is_deleted = 0)
            ORDER BY u.id
            """)
    List<Map<String, Object>> selectCandidateUsers();
}
