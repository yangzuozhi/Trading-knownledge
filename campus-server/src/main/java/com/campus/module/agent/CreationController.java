package com.campus.module.agent;

import com.campus.common.R;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;

import java.util.List;
import java.util.Map;

/**
 * 创作中心（运营用户用智能体把素材创作成教材）：
 * POST /api/creation/compose        触发智能体创作（选素材 → 生成建议）
 * GET  /api/creation/tasks          我的创作任务列表
 * POST /api/creation/{taskId}/confirm  编辑确认 → 生成教材草稿
 * POST /api/creation/{taskId}/reject   放弃建议
 */
@RestController
@RequestMapping("/api/creation")
@PreAuthorize("@ss.hasPerm('teach:all') or @ss.hasPerm('textbook:publish')")
public class CreationController {

    private final CreationService creationService;

    public CreationController(CreationService creationService) {
        this.creationService = creationService;
    }

    public record ComposeReq(Long materialId) {}
    public record ConfirmReq(CreationService.Suggestion suggestion) {}

    @PostMapping("/compose")
    public R<Map<String, Object>> compose(@RequestBody ComposeReq req) {
        long uid = com.campus.module.auth.Ss.currentUserId();
        long taskId = creationService.compose(uid, req.materialId());
        return R.ok(Map.of("taskId", taskId));
    }

    @GetMapping("/tasks")
    public R<List<Map<String, Object>>> tasks() {
        return R.ok(creationService.listTasks(com.campus.module.auth.Ss.currentUserId()));
    }

    @PostMapping("/{taskId}/confirm")
    public R<Map<String, Object>> confirm(@PathVariable long taskId, @RequestBody ConfirmReq req) {
        long uid = com.campus.module.auth.Ss.currentUserId();
        long textbookId = creationService.confirm(uid, taskId, req.suggestion());
        return R.ok(Map.of("textbookId", textbookId));
    }

    @PostMapping("/{taskId}/reject")
    public R<Void> reject(@PathVariable long taskId) {
        creationService.reject(com.campus.module.auth.Ss.currentUserId(), taskId);
        return R.ok(null);
    }
}
