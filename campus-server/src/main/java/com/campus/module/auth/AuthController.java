package com.campus.module.auth;

import com.campus.common.*;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.web.bind.annotation.*;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Set;

@RestController
@RequestMapping("/api/auth")
public class AuthController {

    private final SysUserMapper userMapper;
    private final JwtUtil jwtUtil;
    private final PermissionService permissionService;

    public AuthController(SysUserMapper userMapper, JwtUtil jwtUtil, PermissionService permissionService) {
        this.userMapper = userMapper; this.jwtUtil = jwtUtil; this.permissionService = permissionService;
    }

    public record LoginReq(String username, String password) {}

    @PostMapping("/login")
    public R<Map<String, Object>> login(@RequestBody LoginReq req) {
        if (req.username() == null || req.password() == null)
            throw new BizException(BizCode.PARAM_ERROR, "用户名或密码不能为空");
        SysUser u = userMapper.selectOne(
                new com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper<SysUser>()
                        .eq(SysUser::getUsername, req.username()));
        if (u == null || !new BCryptPasswordEncoder().matches(req.password(), u.getPassword()))
            throw new BizException(BizCode.UNAUTHORIZED, "用户名或密码错误");
        if (u.getStatus() == 0) throw new BizException(BizCode.FORBIDDEN, "账号已锁定，请联系管理员");

        String token = jwtUtil.issue(u.getId(), u.getUsername(), Set.of(u.getMainRoleCode()));

        // 表驱动权限：登录即下发真实权限码与角色清单，前端不再本地写死映射
        Map<String, Object> data = new LinkedHashMap<>();
        data.put("token", token);
        data.put("userId", u.getId());
        data.put("role", u.getMainRoleCode());
        data.put("roles", permissionService.rolesOf(u.getId()));
        data.put("realName", u.getRealName() == null ? "" : u.getRealName());
        data.put("perms", permissionService.permsOf(u.getId()));
        return R.ok(data);
    }

    /** 当前登录用户信息（刷新页面后恢复会话用） */
    @GetMapping("/me")
    public R<Map<String, Object>> me() {
        long uid = Ss.currentUserId();
        SysUser u = userMapper.selectById(uid);
        if (u == null) throw new BizException(BizCode.UNAUTHORIZED, "用户不存在");
        Map<String, Object> data = new LinkedHashMap<>();
        data.put("userId", uid);
        data.put("username", u.getUsername());
        data.put("role", u.getMainRoleCode());
        data.put("roles", permissionService.rolesOf(uid));
        data.put("realName", u.getRealName() == null ? "" : u.getRealName());
        data.put("perms", permissionService.permsOf(uid));
        return R.ok(data);
    }
}
