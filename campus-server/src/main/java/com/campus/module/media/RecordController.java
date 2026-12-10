package com.campus.module.media;

import com.campus.common.R;
import com.campus.module.auth.Ss;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;

import java.util.List;
import java.util.Map;

/**
 * 录课系统（讲师/教练端）：
 * GET  /api/record/workbench        录制台（统计+录制记录+数字人形象）
 * POST /api/record/start            开始录制（创建会话）
 * POST /api/record/{id}/heartbeat   录制中心跳（分片数/时长）
 * POST /api/record/{id}/complete    结束并提交产物
 * POST /api/record/video/{id}/transcode  触发转码
 * POST /api/record/video/{id}/archive    归档为素材（进入审核→备课链路）
 */
@RestController
@RequestMapping("/api/record")
@PreAuthorize("@ss.hasPerm('teach:all') or @ss.hasPerm('textbook:publish')")
public class RecordController {

    private final RecordService recordService;

    public RecordController(RecordService r) { this.recordService = r; }

    @GetMapping("/workbench")
    public R<Map<String, Object>> workbench(@RequestParam(defaultValue = "true") boolean mine,
                                            @RequestParam(required = false) String status) {
        return R.ok(recordService.workbench(Ss.currentUserId(), mine, status));
    }

    @PostMapping("/start")
    public R<Map<String, Object>> start(@RequestBody Map<String, Object> body) {
        return R.ok(recordService.start(Ss.currentUserId(), body));
    }

    @PostMapping("/{id}/heartbeat")
    public R<Void> heartbeat(@PathVariable long id, @RequestBody Map<String, Object> body) {
        Long chunk = RecordService.num(body.get("chunkCount"));
        Long dur = RecordService.num(body.get("duration"));
        recordService.heartbeat(Ss.currentUserId(), id,
                chunk == null ? null : chunk.intValue(),
                dur == null ? null : dur.intValue(),
                RecordService.str(body.get("state")));
        return R.ok(null);
    }

    @PostMapping("/{id}/complete")
    public R<Map<String, Object>> complete(@PathVariable long id, @RequestBody Map<String, Object> body) {
        return R.ok(recordService.complete(Ss.currentUserId(), id, body));
    }

    @PostMapping("/video/{id}/transcode")
    public R<Void> transcode(@PathVariable long id) {
        recordService.transcode(Ss.currentUserId(), id);
        return R.ok(null);
    }

    @PostMapping("/video/{id}/archive")
    public R<Map<String, Object>> archive(@PathVariable long id) {
        return R.ok(recordService.archive(Ss.currentUserId(), id));
    }

    @DeleteMapping("/{id}")
    public R<Void> delete(@PathVariable long id) {
        recordService.delete(Ss.currentUserId(), id);
        return R.ok(null);
    }

    /** 我的录课产物（授课结课时可选择对应回放） */
    @GetMapping("/videos")
    public R<List<Map<String, Object>>> videos() {
        return R.ok(recordService.myRecords(Ss.currentUserId()));
    }
}
