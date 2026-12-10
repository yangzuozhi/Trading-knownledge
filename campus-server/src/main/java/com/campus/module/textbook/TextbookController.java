package com.campus.module.textbook;

import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.campus.common.R;
import com.campus.module.auth.Ss;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;

/** 教材管理（textbook:publish 权限：admin/auditor） */
@RestController
@RequestMapping("/api/textbooks")
public class TextbookController {

    private final TextbookService textbookService;

    public TextbookController(TextbookService textbookService) {
        this.textbookService = textbookService;
    }

    /** 教材列表：教学端/管理端可全量查看，学员端只读浏览 */
    @GetMapping
    @PreAuthorize("@ss.hasPerm('teach:all') or @ss.hasPerm('textbook:publish') or @ss.hasPerm('learn:study')")
    public R<Page<Textbook>> page(@RequestParam(defaultValue = "1") long page,
                                  @RequestParam(defaultValue = "20") long size,
                                  @RequestParam(required = false) String mainAttr,
                                  @RequestParam(required = false) String roleCode,
                                  @RequestParam(required = false) String difficulty,
                                  @RequestParam(required = false) Integer status) {
        return R.ok(textbookService.page(page, size, mainAttr, roleCode, difficulty, status));
    }

    @GetMapping("/{id}")
    @PreAuthorize("@ss.hasPerm('teach:all') or @ss.hasPerm('textbook:publish') or @ss.hasPerm('learn:study')")
    public R<java.util.Map<String, Object>> detail(@PathVariable long id) {
        return R.ok(textbookService.detail(id));
    }

    @PutMapping("/{id}")
    @PreAuthorize("@ss.hasPerm('textbook:publish')")
    public R<Void> edit(@PathVariable long id, @RequestBody EditReq req) {
        textbookService.edit(Ss.currentUserId(), id, req.patch(), req.roles(), req.auxAttrs());
        return R.ok(null);
    }

    @PostMapping("/{id}/publish")
    @PreAuthorize("@ss.hasPerm('textbook:publish')")
    public R<Void> publish(@PathVariable long id) {
        textbookService.publish(Ss.currentUserId(), id);
        return R.ok(null);
    }

    @PostMapping("/{id}/offline")
    @PreAuthorize("@ss.hasPerm('textbook:publish')")
    public R<Void> offline(@PathVariable long id) {
        textbookService.offline(Ss.currentUserId(), id);
        return R.ok(null);
    }

    public record EditReq(Textbook patch, java.util.List<String> roles, java.util.List<String> auxAttrs) {}

    // ---------------- 备课中心 ----------------

    /** 备课台：我的教材（草稿+已上线），带来源素材与章节数 */
    @GetMapping("/workbench")
    @PreAuthorize("@ss.hasPerm('teach:all') or @ss.hasPerm('textbook:publish')")
    public R<java.util.Map<String, Object>> workbench(@RequestParam(defaultValue = "true") boolean mine,
                                                      @RequestParam(required = false) Integer status,
                                                      @RequestParam(defaultValue = "1") long page,
                                                      @RequestParam(defaultValue = "10") long size) {
        return R.ok(textbookService.workbench(Ss.currentUserId(), mine, status, page, size));
    }

    /** 备课详情：教材 + 适配角色 + 六维标签 + 章节大纲 */
    @GetMapping("/{id}/outline")
    @PreAuthorize("@ss.hasPerm('teach:all') or @ss.hasPerm('textbook:publish')")
    public R<java.util.Map<String, Object>> outline(@PathVariable long id) {
        return R.ok(textbookService.outline(id));
    }

    /** 备课保存：元信息 + 角色 + 六维 + 章节大纲 一次保存 */
    @PutMapping("/{id}/lesson")
    @PreAuthorize("@ss.hasPerm('teach:all') or @ss.hasPerm('textbook:publish')")
    public R<Void> saveLesson(@PathVariable long id, @RequestBody LessonReq req) {
        textbookService.saveLesson(Ss.currentUserId(), id, req.textbook(), req.roles(),
                req.auxAttrs(), req.chapters());
        return R.ok(null);
    }

    public record LessonReq(Textbook textbook, java.util.List<String> roles,
                            java.util.List<String> auxAttrs,
                            java.util.List<java.util.Map<String, Object>> chapters) {}
}
