package com.campus.module.auth;

import com.campus.common.LoginUser;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.stereotype.Component;

/**
 * 权限判定 Bean：@PreAuthorize("@ss.hasPerm(T(Perm).MATERIAL_AUDIT)")
 * 主副角色权限取并集（对应 PRD 2.4 权限矩阵），结果 Redis 缓存 5 分钟。
 */
@Component("ss")
public class Ss {

    private final PermissionService permissionService;

    public Ss(PermissionService permissionService) { this.permissionService = permissionService; }

    public boolean hasPerm(String permCode) {
        Long userId = currentUserId();
        if (userId == null) return false;
        return permissionService.hasPerm(userId, permCode); // 内部: roles(主+副) -> permissions(并集) -> Redis缓存
    }

    public static Long currentUserId() {
        Authentication a = SecurityContextHolder.getContext().getAuthentication();
        return (a != null && a.getPrincipal() instanceof LoginUser u) ? u.userId() : null;
    }
}
