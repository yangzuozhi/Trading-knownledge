package com.campus.module.auth;

import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.campus.common.R;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;

/** 用户管理接口（仅 admin: user:manage） */
@RestController
@RequestMapping("/api/users")
public class UserController {

    private final UserService userService;

    public UserController(UserService userService) { this.userService = userService; }

    @GetMapping
    @PreAuthorize("@ss.hasPerm('user:manage')")
    public R<java.util.Map<String, Object>> page(@RequestParam(defaultValue = "1") long page,
                                                 @RequestParam(defaultValue = "20") long size,
                                                 @RequestParam(required = false) String roleCode,
                                                 @RequestParam(required = false) String keyword) {
        return R.ok(userService.pageWithMember(page, size, roleCode, keyword));
    }

    @PostMapping
    @PreAuthorize("@ss.hasPerm('user:manage')")
    public R<java.util.Map<String, Long>> create(@RequestBody CreateReq req) {
        long id = userService.create(Ss.currentUserId(), req.username(), req.password(),
                req.realName(), req.mainRoleCode(), req.orgId());
        return R.ok(java.util.Map.of("userId", id));
    }

    @PostMapping("/{id}/status/{status}")
    @PreAuthorize("@ss.hasPerm('user:manage')")
    public R<Void> changeStatus(@PathVariable long id, @PathVariable int status) {
        userService.changeStatus(Ss.currentUserId(), id, status);
        return R.ok(null);
    }

    @PostMapping("/{id}/reset-password")
    @PreAuthorize("@ss.hasPerm('user:manage')")
    public R<Void> resetPassword(@PathVariable long id, @RequestParam String newPassword) {
        userService.resetPassword(Ss.currentUserId(), id, newPassword);
        return R.ok(null);
    }

    public record CreateReq(String username, String password, String realName,
                            String mainRoleCode, Long orgId) {}
}
