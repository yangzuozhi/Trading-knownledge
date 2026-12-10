package com.campus.module.auth;

import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.annotations.Select;
import java.util.Set;

/** 表驱动权限查询：主角色(sys_user.main_role_code) + 副角色(sys_user_role) 取并集 */
public interface PermissionMapper {

    @Select("SELECT main_role_code FROM sys_user WHERE id = #{userId} AND status = 1 " +
            "UNION " +
            "SELECT r.role_code FROM sys_user_role ur " +
            "JOIN sys_role r ON r.id = ur.role_id " +
            "WHERE ur.user_id = #{userId}")
    Set<String> selectRoleCodes(@Param("userId") long userId);

    @Select("<script>" +
            "SELECT DISTINCT p.perm_code FROM sys_role r " +
            "JOIN sys_role_permission rp ON rp.role_id = r.id " +
            "JOIN sys_permission p ON p.id = rp.perm_id " +
            "WHERE r.role_code IN " +
            "<foreach item='c' collection='roleCodes' open='(' separator=',' close=')'>#{c}</foreach>" +
            "</script>")
    Set<String> selectPermsByRoles(@Param("roleCodes") Set<String> roleCodes);
}
