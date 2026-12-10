package com.campus.module.auth;

import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.stereotype.Service;
import java.time.Duration;
import java.util.HashSet;
import java.util.Set;

/**
 * 权限服务（表驱动）：user -> roles(主+副并集) -> permissions(并集)，Redis 缓存 5 分钟。
 * 权限数据源: sys_role/sys_permission/sys_role_permission（见 schema.sql 初始化数据）。
 * 角色/权限变更后调用 evict() 清缓存即可即时生效。
 */
@Service
public class PermissionService {

    private final PermissionMapper permissionMapper;
    private final StringRedisTemplate redis;

    public PermissionService(PermissionMapper permissionMapper, StringRedisTemplate redis) {
        this.permissionMapper = permissionMapper; this.redis = redis;
    }

    public boolean hasPerm(long userId, String permCode) {
        return permsOf(userId).contains(permCode);
    }

    public Set<String> permsOf(long userId) {
        String cacheKey = "perm:" + userId;
        String cached = redis.opsForValue().get(cacheKey);
        if (cached != null) return Set.of(cached.split(","));
        Set<String> roles = rolesOf(userId);
        Set<String> perms = roles.isEmpty() ? Set.of()
                : new HashSet<>(permissionMapper.selectPermsByRoles(roles));
        redis.opsForValue().set(cacheKey, String.join(",", perms), Duration.ofMinutes(5));
        return perms;
    }

    /** 主角色 + 副角色并集（PRD 2.4 权限矩阵） */
    public Set<String> rolesOf(long userId) {
        String cacheKey = "roles:" + userId;
        String cached = redis.opsForValue().get(cacheKey);
        if (cached != null) return Set.of(cached.split(","));
        Set<String> roles = permissionMapper.selectRoleCodes(userId);
        redis.opsForValue().set(cacheKey, String.join(",", roles), Duration.ofMinutes(5));
        return roles;
    }

    /** 角色/权限/用户角色变更后清除缓存 */
    public void evict(long userId) {
        redis.delete("perm:" + userId);
        redis.delete("roles:" + userId);
    }
}
