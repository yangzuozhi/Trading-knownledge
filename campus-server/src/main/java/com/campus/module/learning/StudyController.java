package com.campus.module.learning;

import com.campus.common.R;
import com.campus.module.auth.Ss;
import com.campus.module.points.PointService;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;
import java.util.List;
import java.util.Map;

/** 学员端：进度心跳 + 考试验证 + 闯关解锁 + 积分排行榜（PRD 5.4 / 9） */
@RestController
@RequestMapping("/api/study")
public class StudyController {

    private final LearningService learningService;
    private final PointService pointService;

    public StudyController(LearningService l, PointService p) {
        this.learningService = l; this.pointService = p;
    }

    public record HeartbeatReq(Long textbookId, Long chapterId, Integer progress, Integer durationSec) {}

    /** 视频每 10 秒心跳上报进度（进度单调递增，前端离开页面自动暂停） */
    @PostMapping("/heartbeat")
    @PreAuthorize("@ss.hasPerm('learn:study')")
    public R<Void> heartbeat(@RequestBody HeartbeatReq req) {
        learningService.heartbeat(Ss.currentUserId(), req.textbookId(),
                req.chapterId(), req.progress(), req.durationSec() == null ? 0 : req.durationSec());
        return R.ok(null);
    }

    /** 拉取关卡试题（不含答案） */
    @GetMapping("/{textbookId}/questions")
    @PreAuthorize("@ss.hasPerm('learn:study')")
    public R<List<Map<String, Object>>> questions(@PathVariable long textbookId) {
        return R.ok(learningService.questions(textbookId));
    }

    /** 交卷：qId -> 用户答案 */
    public record SubmitReq(Map<Long, String> answers) {}

    @PostMapping("/{textbookId}/submit")
    @PreAuthorize("@ss.hasPerm('learn:study')")
    public R<Map<String, Object>> submit(@PathVariable long textbookId, @RequestBody SubmitReq req) {
        return R.ok(learningService.submitExam(Ss.currentUserId(), textbookId, req.answers()));
    }

    /** 下一关（闯关解锁） */
    @GetMapping("/next-stage")
    @PreAuthorize("@ss.hasPerm('learn:study')")
    public R<Map<String, Object>> nextStage(@RequestParam String roleCode) {
        return R.ok(learningService.nextStage(Ss.currentUserId(), roleCode));
    }

    /** 我的积分 + 月度排行榜 top 20 */
    @GetMapping("/points")
    @PreAuthorize("@ss.hasPerm('learn:study')")
    public R<Map<String, Object>> points() {
        return R.ok(Map.of("mine", pointService.total(Ss.currentUserId()),
                "top", pointService.topN(20)));
    }
}
