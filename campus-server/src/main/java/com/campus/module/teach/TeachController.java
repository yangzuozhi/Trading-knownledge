package com.campus.module.teach;

import com.campus.common.R;
import com.campus.module.auth.Ss;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;

import java.util.List;
import java.util.Map;

/**
 * 授课系统（讲师/教练端）：
 * GET  /api/teach/classes            教学班列表（带排课进度）
 * POST /api/teach/classes            建班
 * GET  /api/teach/sessions           排课列表
 * POST /api/teach/sessions           排课
 * POST /api/teach/sessions/{id}/finish  结课（写课堂记录）
 * GET  /api/teach/overview           授课概览
 */
@RestController
@RequestMapping("/api/teach")
@PreAuthorize("@ss.hasPerm('teach:all') or @ss.hasPerm('textbook:publish')")
public class TeachController {

    private final TeachService teachService;

    public TeachController(TeachService t) { this.teachService = t; }

    @GetMapping("/overview")
    public R<Map<String, Object>> overview() {
        return R.ok(teachService.overview(Ss.currentUserId()));
    }

    @GetMapping("/classes")
    public R<Map<String, Object>> classes(@RequestParam(defaultValue = "false") boolean mine,
                                          @RequestParam(required = false) String status) {
        return R.ok(teachService.listClasses(Ss.currentUserId(), mine, status));
    }

    @PostMapping("/classes")
    public R<Map<String, Long>> createClass(@RequestBody Map<String, Object> body) {
        return R.ok(Map.of("classId", teachService.createClass(Ss.currentUserId(), body)));
    }

    @PutMapping("/classes/{id}")
    public R<Void> updateClass(@PathVariable long id, @RequestBody Map<String, Object> body) {
        teachService.updateClass(Ss.currentUserId(), id, body);
        return R.ok(null);
    }

    @DeleteMapping("/classes/{id}")
    public R<Void> deleteClass(@PathVariable long id) {
        teachService.deleteClass(Ss.currentUserId(), id);
        return R.ok(null);
    }

    @GetMapping("/sessions")
    public R<List<Map<String, Object>>> sessions(@RequestParam(required = false) Long classId,
                                                 @RequestParam(required = false) String status,
                                                 @RequestParam(defaultValue = "false") boolean mine) {
        return R.ok(teachService.listSessions(Ss.currentUserId(), classId, status, mine));
    }

    @PostMapping("/sessions")
    public R<Map<String, Long>> createSession(@RequestBody Map<String, Object> body) {
        return R.ok(Map.of("sessionId", teachService.createSession(Ss.currentUserId(), body)));
    }

    @PutMapping("/sessions/{id}")
    public R<Void> updateSession(@PathVariable long id, @RequestBody Map<String, Object> body) {
        teachService.updateSession(Ss.currentUserId(), id, body);
        return R.ok(null);
    }

    @PostMapping("/sessions/{id}/finish")
    public R<Void> finish(@PathVariable long id, @RequestBody Map<String, Object> body) {
        teachService.finishSession(Ss.currentUserId(), id, body);
        return R.ok(null);
    }

    @DeleteMapping("/sessions/{id}")
    public R<Void> deleteSession(@PathVariable long id) {
        teachService.deleteSession(Ss.currentUserId(), id);
        return R.ok(null);
    }
}
