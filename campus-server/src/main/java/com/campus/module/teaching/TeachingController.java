package com.campus.module.teaching;

import com.campus.common.R;
import com.campus.module.auth.Ss;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;

import java.util.List;
import java.util.Map;

/**
 * 教练端 / 讲师端 教学工作台接口：
 *
 * <pre>
 * GET  /api/teaching/overview                    四模块概览
 * GET  /api/teaching/prep                        备课清单（我的教材 + 章节 + 排课状态）
 * POST /api/teaching/schedule                    按章节批量排课
 * GET  /api/teaching/sessions?scope=todo|done    讲课课次
 * POST /api/teaching/sessions/{id}/start|finish  开始上课 / 结课
 * GET  /api/teaching/homeworks                   作业列表
 * GET  /api/teaching/homeworks/{id}              作业详情 + 提交
 * POST /api/teaching/homeworks/generate          按章节生成题目草稿
 * POST /api/teaching/homeworks                   新建 / 更新作业
 * POST /api/teaching/homeworks/{id}/publish|close 发布 / 关闭
 * DELETE /api/teaching/homeworks/{id}            删除
 * POST /api/teaching/submits/{id}/grade          AI 批改单份
 * POST /api/teaching/homeworks/{id}/grade-all    批量 AI 批改
 * POST /api/teaching/submits/{id}/review         教师复核
 * POST /api/teaching/homeworks/{id}/submit       学员提交（演示/学员端复用）
 * </pre>
 */
@RestController
@RequestMapping("/api/teaching")
@PreAuthorize("@ss.hasPerm('teach:all') or @ss.hasPerm('textbook:publish')")
public class TeachingController {

    private final TeachingService service;

    public TeachingController(TeachingService s) { this.service = s; }

    @GetMapping("/overview")
    public R<Map<String, Object>> overview() {
        return R.ok(service.overview(Ss.currentUserId()));
    }

    @GetMapping("/prep")
    public R<Map<String, Object>> prep() {
        return R.ok(service.prep(Ss.currentUserId()));
    }

    @PostMapping("/schedule")
    public R<Map<String, Object>> schedule(@RequestBody Map<String, Object> body) {
        return R.ok(service.schedule(Ss.currentUserId(), body));
    }

    @GetMapping("/sessions")
    public R<List<Map<String, Object>>> sessions(@RequestParam(required = false) String scope) {
        return R.ok(service.sessions(Ss.currentUserId(), scope));
    }

    @PostMapping("/sessions/{id}/start")
    public R<Void> start(@PathVariable long id) {
        service.startSession(Ss.currentUserId(), id);
        return R.ok(null);
    }

    @PostMapping("/sessions/{id}/finish")
    public R<Map<String, Object>> finish(@PathVariable long id, @RequestBody(required = false) Map<String, Object> body) {
        return R.ok(service.finishSession(Ss.currentUserId(), id, body == null ? Map.of() : body));
    }

    @GetMapping("/homeworks")
    public R<List<Map<String, Object>>> homeworks(@RequestParam(required = false) Long sessionId,
                                                  @RequestParam(required = false) String status) {
        return R.ok(service.homeworks(Ss.currentUserId(), sessionId, status));
    }

    @GetMapping("/homeworks/{id}")
    public R<Map<String, Object>> homeworkDetail(@PathVariable long id) {
        return R.ok(service.homeworkDetail(id, Ss.currentUserId()));
    }

    @PostMapping("/homeworks/generate")
    public R<Map<String, Object>> generate(@RequestBody Map<String, Object> body) {
        return R.ok(service.generateQuestions(Ss.currentUserId(), body));
    }

    @PostMapping("/homeworks")
    public R<Map<String, Long>> saveHomework(@RequestBody Map<String, Object> body) {
        return R.ok(Map.of("id", service.saveHomework(Ss.currentUserId(), body)));
    }

    @PostMapping("/homeworks/{id}/publish")
    public R<Void> publish(@PathVariable long id) {
        service.publishHomework(id, Ss.currentUserId());
        return R.ok(null);
    }

    @PostMapping("/homeworks/{id}/close")
    public R<Void> close(@PathVariable long id) {
        service.closeHomework(id, Ss.currentUserId());
        return R.ok(null);
    }

    @DeleteMapping("/homeworks/{id}")
    public R<Void> delete(@PathVariable long id) {
        service.deleteHomework(id, Ss.currentUserId());
        return R.ok(null);
    }

    @PostMapping("/homeworks/{id}/submit")
    public R<Map<String, Long>> submit(@PathVariable long id, @RequestBody Map<String, Object> body) {
        long userId = Ss.currentUserId();
        String name = body.get("userName") == null ? "我" : String.valueOf(body.get("userName"));
        return R.ok(Map.of("submitId", service.submitHomework(id, userId, name, body)));
    }

    @PostMapping("/submits/{id}/grade")
    public R<Map<String, Object>> grade(@PathVariable long id) {
        return R.ok(service.gradeSubmit(id, Ss.currentUserId()));
    }

    @PostMapping("/homeworks/{id}/grade-all")
    public R<Map<String, Object>> gradeAll(@PathVariable long id) {
        return R.ok(service.gradeAll(id, Ss.currentUserId()));
    }

    @PostMapping("/submits/{id}/review")
    public R<Map<String, Object>> review(@PathVariable long id, @RequestBody Map<String, Object> body) {
        return R.ok(service.reviewSubmit(id, Ss.currentUserId(), body));
    }

    // ==================== 备课课件（教师自传） ====================

    @PostMapping("/coursewares")
    public R<Map<String, Object>> uploadCourseware(
            @RequestParam("file") org.springframework.web.multipart.MultipartFile file,
            @RequestParam(value = "title", required = false) String title,
            @RequestParam(value = "chapterId", required = false) Long chapterId,
            @RequestParam(value = "textbookId", required = false) Long textbookId,
            @RequestParam(value = "remark", required = false) String remark) throws java.io.IOException {
        return R.ok(service.uploadCourseware(Ss.currentUserId(), file, title, chapterId, textbookId, remark));
    }

    @GetMapping("/coursewares")
    public R<List<Map<String, Object>>> coursewares(@RequestParam(required = false) String keyword) {
        return R.ok(service.coursewares(Ss.currentUserId(), keyword));
    }

    @PostMapping("/coursewares/{id}")
    public R<Void> updateCourseware(@PathVariable long id, @RequestBody Map<String, Object> body) {
        service.updateCourseware(Ss.currentUserId(), id, body);
        return R.ok(null);
    }

    @DeleteMapping("/coursewares/{id}")
    public R<Void> deleteCourseware(@PathVariable long id) {
        service.deleteCourseware(Ss.currentUserId(), id);
        return R.ok(null);
    }
}
