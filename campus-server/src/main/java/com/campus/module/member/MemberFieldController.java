package com.campus.module.member;

import com.campus.common.R;
import com.campus.module.auth.Ss;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;

import java.util.List;
import java.util.Map;

/**
 * 会员字段管理（系统设置）：
 * - 定义 CRUD：/api/member-fields（member:manage）
 * - 启用字段：/api/member-fields/enabled（登录即可，供注册页/表单渲染）
 * - 会员扩展档案值：/api/members/{id}/fields（member:manage）
 */
@RestController
public class MemberFieldController {

    private final MemberFieldService service;

    public MemberFieldController(MemberFieldService service) {
        this.service = service;
    }

    @GetMapping("/api/member-fields")
    @PreAuthorize("@ss.hasPerm('member:manage')")
    public R<List<MemberFieldDef>> list() {
        return R.ok(service.listAll());
    }

    /** 启用字段（供会员表单 / 注册页动态渲染） */
    @GetMapping("/api/member-fields/enabled")
    public R<List<MemberFieldDef>> enabled(@RequestParam(defaultValue = "false") boolean registerOnly) {
        return R.ok(service.listEnabled(registerOnly));
    }

    @PostMapping("/api/member-fields")
    @PreAuthorize("@ss.hasPerm('member:manage')")
    public R<MemberFieldDef> create(@RequestBody Map<String, Object> body) {
        return R.ok(service.create(body));
    }

    @PutMapping("/api/member-fields/{id}")
    @PreAuthorize("@ss.hasPerm('member:manage')")
    public R<Void> update(@PathVariable long id, @RequestBody Map<String, Object> body) {
        service.update(id, body);
        return R.ok(null);
    }

    @DeleteMapping("/api/member-fields/{id}")
    @PreAuthorize("@ss.hasPerm('member:manage')")
    public R<Void> delete(@PathVariable long id) {
        service.delete(id);
        return R.ok(null);
    }

    /** 会员扩展档案值 */
    @GetMapping("/api/members/{id}/fields")
    @PreAuthorize("@ss.hasPerm('member:manage')")
    public R<List<Map<String, Object>>> values(@PathVariable long id) {
        return R.ok(service.valuesOf(id));
    }

    @PutMapping("/api/members/{id}/fields")
    @PreAuthorize("@ss.hasPerm('member:manage')")
    public R<Map<String, Object>> saveValues(@PathVariable long id, @RequestBody Map<String, String> values) {
        int saved = service.saveValues(id, values);
        return R.ok(Map.of("saved", saved));
    }
}
