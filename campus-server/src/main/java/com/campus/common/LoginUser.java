package com.campus.common;

import java.util.Set;

/** JWT 认证主体：userId + 主副角色并集 */
public record LoginUser(Long userId, String username, Set<String> roles) {}
