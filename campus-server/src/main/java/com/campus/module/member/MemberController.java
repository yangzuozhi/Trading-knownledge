package com.campus.module.member;

import com.campus.common.R;
import com.campus.module.auth.Ss;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.multipart.MultipartFile;

import java.util.List;
import java.util.Map;

/**
 * 会员中心接口。
 * 管理端（member:manage）：总览、列表、后台创建、编辑、变更团别、启停、删除、吸纳账号、审批
 * 公开端：自助注册（/register）
 */
@RestController
@RequestMapping("/api/members")
public class MemberController {

    private final MemberService service;

    public MemberController(MemberService service) {
        this.service = service;
    }

    /** 团别与等级字典（公开，注册页要用） */
    @GetMapping("/teams")
    public R<Map<String, Object>> teams() {
        return R.ok(service.teams());
    }

    @GetMapping("/overview")
    @PreAuthorize("@ss.hasPerm('member:manage')")
    public R<Map<String, Object>> overview() {
        return R.ok(service.overview());
    }

    @GetMapping
    @PreAuthorize("@ss.hasPerm('member:manage')")
    public R<Map<String, Object>> page(@RequestParam(required = false) String teamCode,
                                       @RequestParam(required = false) String status,
                                       @RequestParam(required = false) String level,
                                       @RequestParam(required = false) String keyword,
                                       @RequestParam(defaultValue = "1") long page,
                                       @RequestParam(defaultValue = "10") long size) {
        return R.ok(service.page(teamCode, status, level, keyword, page, size));
    }

    @PostMapping
    @PreAuthorize("@ss.hasPerm('member:manage')")
    public R<Map<String, Object>> create(@RequestBody MemberService.CreateReq req) {
        return R.ok(service.createByAdmin(Ss.currentUserId(), req));
    }

    @PutMapping("/{id}")
    @PreAuthorize("@ss.hasPerm('member:manage')")
    public R<Void> update(@PathVariable long id, @RequestBody Map<String, Object> body) {
        service.update(Ss.currentUserId(), id, body);
        return R.ok(null);
    }

    @PutMapping("/{id}/team")
    @PreAuthorize("@ss.hasPerm('member:manage')")
    public R<Void> changeTeam(@PathVariable long id, @RequestParam String teamCode) {
        service.changeTeam(Ss.currentUserId(), id, teamCode);
        return R.ok(null);
    }

    @PutMapping("/{id}/status")
    @PreAuthorize("@ss.hasPerm('member:manage')")
    public R<Void> changeStatus(@PathVariable long id, @RequestParam String status) {
        service.changeStatus(Ss.currentUserId(), id, status);
        return R.ok(null);
    }

    @DeleteMapping("/{id}")
    @PreAuthorize("@ss.hasPerm('member:manage')")
    public R<Void> delete(@PathVariable long id) {
        service.delete(Ss.currentUserId(), id);
        return R.ok(null);
    }

    /** 批量删除（会员名录勾选后一次清理） */
    @DeleteMapping("/batch")
    @PreAuthorize("@ss.hasPerm('member:manage')")
    public R<Map<String, Object>> batchDelete(@RequestBody Map<String, List<Long>> body) {
        List<Long> ids = body == null ? null : body.get("ids");
        int n = service.batchDelete(Ss.currentUserId(), ids);
        Map<String, Object> res = new java.util.LinkedHashMap<>();
        res.put("deleted", n);
        return R.ok(res);
    }

    /** 上传/更换会员头像（管理端） */
    @PostMapping("/{id}/avatar")
    @PreAuthorize("@ss.hasPerm('member:manage')")
    public R<Map<String, Object>> uploadAvatar(@PathVariable long id,
                                               @RequestParam("file") MultipartFile file) {
        return R.ok(service.uploadAvatar(Ss.currentUserId(), id, file, true));
    }

    /** 上传自己的头像（我的中心） */
    @PostMapping("/me/avatar")
    public R<Map<String, Object>> uploadMyAvatar(@RequestParam("file") MultipartFile file) {
        return R.ok(service.uploadMyAvatar(Ss.currentUserId(), file));
    }

    /** 可吸纳的已有账号（五团角色但无会员档案） */
    @GetMapping("/candidates")
    @PreAuthorize("@ss.hasPerm('member:manage')")
    public R<List<Map<String, Object>>> candidates() {
        return R.ok(service.candidateUsers());
    }

    @PostMapping("/bind")
    @PreAuthorize("@ss.hasPerm('member:manage')")
    public R<Map<String, Object>> bind(@RequestParam long userId,
                                       @RequestParam(required = false) String level,
                                       @RequestParam(required = false) String remark) {
        return R.ok(service.bindExisting(Ss.currentUserId(), userId, level, remark));
    }

    // ---------------- 自助注册与审批 ----------------

    /** 用户自助注册（公开接口，提交入会申请） */
    @PostMapping("/register")
    public R<Map<String, Object>> register(@RequestBody MemberService.RegisterReq req) {
        return R.ok(service.selfRegister(req));
    }

    @GetMapping("/applies")
    @PreAuthorize("@ss.hasPerm('member:manage')")
    public R<Map<String, Object>> applies(@RequestParam(required = false) String status,
                                          @RequestParam(required = false) String teamCode,
                                          @RequestParam(defaultValue = "1") long page,
                                          @RequestParam(defaultValue = "10") long size) {
        return R.ok(service.applyPage(status, teamCode, page, size));
    }

    public record AuditReq(Boolean approved, String note) {}

    @PostMapping("/applies/{id}/audit")
    @PreAuthorize("@ss.hasPerm('member:manage')")
    public R<Map<String, Object>> audit(@PathVariable long id, @RequestBody AuditReq req) {
        boolean approved = req != null && Boolean.TRUE.equals(req.approved());
        return R.ok(service.auditApply(Ss.currentUserId(), id, approved,
                req == null ? null : req.note()));
    }
}
