package com.campus.module.member;

import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.annotations.Select;

import java.util.List;
import java.util.Map;

/**
 * 会员中心查询（会员主页 / 会员简介 / 会员详情）。
 * 只读聚合，写操作走 MemberMapper / MemberService。
 */
@Mapper
public interface MemberProfileMapper {

    /** 会员名片墙（主页卡片）：仅在册且启用的会员 */
    @Select("""
            <script>
            SELECT m.id, m.member_no AS memberNo, m.real_name AS realName, m.nickname, m.avatar, m.photo,
                   m.gender, m.title, m.team_code AS teamCode, m.company, m.position, m.city,
                   m.industry, m.startup_stage AS startupStage, m.headline, m.expertise, m.tags,
                   m.level, m.points, m.join_date AS joinDate, m.view_count AS viewCount, m.featured
            FROM member m
            WHERE m.is_deleted = 0 AND m.status = 'ACTIVE'
              <if test="keyword != null and keyword != ''">
                AND (m.real_name LIKE CONCAT('%', #{keyword}, '%')
                  OR m.nickname LIKE CONCAT('%', #{keyword}, '%')
                  OR m.title LIKE CONCAT('%', #{keyword}, '%')
                  OR m.company LIKE CONCAT('%', #{keyword}, '%')
                  OR m.city LIKE CONCAT('%', #{keyword}, '%')
                  OR m.headline LIKE CONCAT('%', #{keyword}, '%')
                  OR m.expertise LIKE CONCAT('%', #{keyword}, '%')
                  OR m.tags LIKE CONCAT('%', #{keyword}, '%'))
              </if>
              <if test="teamCode != null and teamCode != ''"> AND m.team_code = #{teamCode} </if>
              <if test="industry != null and industry != ''"> AND m.industry = #{industry} </if>
              <if test="stage != null and stage != ''"> AND m.startup_stage = #{stage} </if>
              <if test="level != null and level != ''"> AND m.level = #{level} </if>
              <if test="featured != null"> AND m.featured = #{featured} </if>
            ORDER BY m.featured DESC, m.view_count DESC, m.id ASC
            LIMIT #{offset}, #{limit}
            </script>
            """)
    List<Map<String, Object>> selectCards(@Param("keyword") String keyword,
                                          @Param("teamCode") String teamCode,
                                          @Param("industry") String industry,
                                          @Param("stage") String stage,
                                          @Param("level") String level,
                                          @Param("featured") Integer featured,
                                          @Param("offset") long offset,
                                          @Param("limit") long limit);

    @Select("""
            <script>
            SELECT COUNT(*) FROM member m
            WHERE m.is_deleted = 0 AND m.status = 'ACTIVE'
              <if test="keyword != null and keyword != ''">
                AND (m.real_name LIKE CONCAT('%', #{keyword}, '%')
                  OR m.nickname LIKE CONCAT('%', #{keyword}, '%')
                  OR m.title LIKE CONCAT('%', #{keyword}, '%')
                  OR m.company LIKE CONCAT('%', #{keyword}, '%')
                  OR m.city LIKE CONCAT('%', #{keyword}, '%')
                  OR m.headline LIKE CONCAT('%', #{keyword}, '%')
                  OR m.expertise LIKE CONCAT('%', #{keyword}, '%')
                  OR m.tags LIKE CONCAT('%', #{keyword}, '%'))
              </if>
              <if test="teamCode != null and teamCode != ''"> AND m.team_code = #{teamCode} </if>
              <if test="industry != null and industry != ''"> AND m.industry = #{industry} </if>
              <if test="stage != null and stage != ''"> AND m.startup_stage = #{stage} </if>
              <if test="level != null and level != ''"> AND m.level = #{level} </if>
              <if test="featured != null"> AND m.featured = #{featured} </if>
            </script>
            """)
    long countCards(@Param("keyword") String keyword,
                    @Param("teamCode") String teamCode,
                    @Param("industry") String industry,
                    @Param("stage") String stage,
                    @Param("level") String level,
                    @Param("featured") Integer featured);

    /** 单个会员完整档案（含账号信息） */
    @Select("""
            SELECT m.id, m.member_no AS memberNo, m.user_id AS userId, m.team_code AS teamCode,
                   m.real_name AS realName, m.phone, m.email, m.company, m.position, m.city,
                   m.level, m.points, m.status, m.source, m.join_date AS joinDate, m.remark,
                   m.avatar, m.photo, m.nickname, m.gender, m.birthday, m.work_years AS workYears,
                   m.title, m.industry, m.startup_stage AS startupStage, m.company_intro AS companyIntro,
                   m.school, m.headline, m.intro, m.expertise, m.offer, m.`need` AS need, m.tags,
                   m.wechat, m.website, m.view_count AS viewCount, m.featured,
                   m.create_time AS createTime, m.update_time AS updateTime,
                   u.username, u.status AS accountStatus, u.main_role_code AS roleCode, r.role_name AS teamName
            FROM member m
            LEFT JOIN sys_user u ON u.id = m.user_id
            LEFT JOIN sys_role r ON r.role_code = m.team_code
            WHERE m.id = #{id} AND m.is_deleted = 0
            """)
    Map<String, Object> selectProfile(@Param("id") long id);

    /** 按账号查会员（"我的名片"用） */
    @Select("""
            SELECT m.id, m.member_no AS memberNo, m.user_id AS userId, m.team_code AS teamCode,
                   m.real_name AS realName, m.phone, m.email, m.company, m.position, m.city,
                   m.level, m.points, m.status, m.source, m.join_date AS joinDate, m.remark,
                   m.avatar, m.photo, m.nickname, m.gender, m.birthday, m.work_years AS workYears,
                   m.title, m.industry, m.startup_stage AS startupStage, m.company_intro AS companyIntro,
                   m.school, m.headline, m.intro, m.expertise, m.offer, m.`need` AS need, m.tags,
                   m.wechat, m.website, m.view_count AS viewCount, m.featured,
                   m.create_time AS createTime, m.update_time AS updateTime,
                   u.username, u.status AS accountStatus, r.role_name AS teamName
            FROM member m
            LEFT JOIN sys_user u ON u.id = m.user_id
            LEFT JOIN sys_role r ON r.role_code = m.team_code
            WHERE m.user_id = #{userId} AND m.is_deleted = 0
            LIMIT 1
            """)
    Map<String, Object> selectByUserId(@Param("userId") long userId);

    /** 会员贡献统计：素材数 / 通过数 / 待审数 / 总量 */
    @Select("""
            SELECT
              (SELECT COUNT(*) FROM raw_material r WHERE r.creator = #{userId} AND r.is_deleted = 0) AS materialCount,
              (SELECT COUNT(*) FROM raw_material r WHERE r.creator = #{userId} AND r.is_deleted = 0 AND r.audit_status = 'PASSED') AS passedCount,
              (SELECT COUNT(*) FROM raw_material r WHERE r.creator = #{userId} AND r.is_deleted = 0 AND r.audit_status = 'PENDING') AS pendingCount,
              (SELECT COALESCE(SUM(r.file_size), 0) FROM raw_material r WHERE r.creator = #{userId} AND r.is_deleted = 0) AS totalSize
            """)
    Map<String, Object> selectContribution(@Param("userId") long userId);

    /** 最近贡献的素材（详情页动态） */
    @Select("""
            SELECT r.id, r.title, r.file_type AS fileType, r.file_size AS fileSize,
                   r.audit_status AS auditStatus, r.main_attr AS mainAttr, r.level, r.create_time AS createTime
            FROM raw_material r
            WHERE r.creator = #{userId} AND r.is_deleted = 0
            ORDER BY r.id DESC LIMIT 6
            """)
    List<Map<String, Object>> selectRecentMaterials(@Param("userId") long userId);

    /** 会员主页概览：总数 / 启用 / 本月新增 / 推荐位 / 覆盖行业 */
    @Select("""
            SELECT COUNT(*) AS total,
                   COALESCE(SUM(status = 'ACTIVE'), 0) AS active,
                   COALESCE(SUM(status = 'PENDING'), 0) AS pending,
                   COALESCE(SUM(DATE_FORMAT(create_time, '%Y-%m') = DATE_FORMAT(NOW(), '%Y-%m')), 0) AS monthNew,
                   COALESCE(SUM(featured = 1), 0) AS featuredCount,
                   COUNT(DISTINCT industry) AS industryCount,
                   COALESCE(SUM(points), 0) AS points
            FROM member WHERE is_deleted = 0
            """)
    Map<String, Object> selectHomeStats();

    /** 五团分布（主页侧栏） */
    @Select("""
            SELECT team_code AS teamCode, COUNT(*) AS cnt
            FROM member WHERE is_deleted = 0 AND status = 'ACTIVE'
            GROUP BY team_code ORDER BY cnt DESC
            """)
    List<Map<String, Object>> selectTeamDistribution();

    /** 已有会员使用的行业（筛选下拉） */
    @Select("""
            SELECT industry, COUNT(*) AS cnt FROM member
            WHERE is_deleted = 0 AND status = 'ACTIVE' AND industry IS NOT NULL AND industry <> ''
            GROUP BY industry ORDER BY cnt DESC
            """)
    List<Map<String, Object>> selectIndustries();
}
