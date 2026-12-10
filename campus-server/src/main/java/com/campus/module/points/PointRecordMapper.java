package com.campus.module.points;

import org.apache.ibatis.annotations.Insert;
import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.annotations.Select;

import java.util.List;
import java.util.Map;

public interface PointRecordMapper {

    @Insert("INSERT INTO point_record(user_id, `change`, reason, biz_type, biz_id, creator) " +
            "VALUES(#{userId}, #{change}, #{reason}, #{bizType}, #{bizId}, #{userId})")
    int insert(@Param("userId") long userId, @Param("change") int change,
               @Param("reason") String reason, @Param("bizType") String bizType,
               @Param("bizId") long bizId);

    @Select("SELECT COALESCE(SUM(`change`),0) FROM point_record WHERE user_id = #{userId}")
    int totalOf(@Param("userId") long userId);

    /** 当月（含）起的每个用户积分合计，用于重建 Redis 月榜 */
    @Select("SELECT user_id, COALESCE(SUM(`change`),0) AS total FROM point_record " +
            "WHERE create_time >= #{monthStart} GROUP BY user_id")
    List<Map<String, Object>> sumByUserInMonth(@Param("monthStart") String monthStart);

    @Select("SELECT real_name FROM sys_user WHERE id = #{userId}")
    String nameOf(@Param("userId") long userId);

    /** 我的积分流水（最新 N 条），用于数据中心 / 会员中心展示 */
    @Select("SELECT id, `change` AS changeVal, reason, biz_type AS bizType, biz_id AS bizId, " +
            "create_time AS createTime FROM point_record WHERE user_id = #{userId} " +
            "ORDER BY id DESC LIMIT #{limit}")
    List<Map<String, Object>> recentOf(@Param("userId") long userId, @Param("limit") int limit);
}
