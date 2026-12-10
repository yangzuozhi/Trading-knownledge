package com.campus.module.learn;

import com.campus.common.R;
import com.campus.module.auth.Ss;
import com.campus.module.learning.LearningService;
import com.campus.module.member.Member;
import com.campus.module.member.MemberMapper;
import com.campus.module.points.PointService;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;

import java.util.List;
import java.util.Map;

/**
 * 学习端（学员）接口：
 *
 * <pre>
 * GET  /api/learn/overview                学习总览（进度 / 积分 / 待做作业 / 继续学习）
 * GET  /api/learn/textbooks               我的课程（已上线教材 + 我的进度）
 * GET  /api/learn/textbooks/{id}          教材学习页（章节 + 逐章进度）
 * POST /api/learn/chapters/{id}/finish    章节打卡完成（+积分）
 * GET  /api/learn/homeworks               我的作业（待做 / 已交 / 已批改）
 * GET  /api/learn/homeworks/{id}          作业详情（题目不含答案 + 我的提交）
 * POST /api/learn/homeworks/{id}/submit   提交作业（自动 AI 批改）
 * GET  /api/learn/grades                  我的成绩（作业分 / 均分 / 排名）
 * GET  /api/learn/me                      我的资料 + 积分 + 排行榜
 * </pre>
 */
@RestController
@RequestMapping("/api/learn")
@PreAuthorize("@ss.hasPerm('learn:study')")
public class LearnController {

    private final LearnService service;
    private final LearningService learningService;
    private final PointService pointService;
    private final MemberMapper memberMapper;

    public LearnController(LearnService s, LearningService l, PointService p, MemberMapper m) {
        this.service = s; this.learningService = l; this.pointService = p; this.memberMapper = m;
    }

    @GetMapping("/overview")
    public R<Map<String, Object>> overview() {
        return R.ok(service.overview(Ss.currentUserId()));
    }

    @GetMapping("/textbooks")
    public R<List<Map<String, Object>>> textbooks(@RequestParam(required = false) String keyword) {
        return R.ok(service.textbooks(Ss.currentUserId(), keyword));
    }

    @GetMapping("/textbooks/{id}")
    public R<Map<String, Object>> textbookDetail(@PathVariable long id) {
        return R.ok(service.textbookDetail(Ss.currentUserId(), id));
    }

    public record FinishReq(Long textbookId, Integer durationSec) {}

    @PostMapping("/chapters/{id}/finish")
    public R<Map<String, Object>> finishChapter(@PathVariable long id,
                                                @RequestBody(required = false) FinishReq req) {
        long tbId = req == null || req.textbookId() == null ? 0 : req.textbookId();
        int dur = req == null || req.durationSec() == null ? 0 : req.durationSec();
        return R.ok(service.finishChapter(Ss.currentUserId(), tbId, id, dur));
    }

    @GetMapping("/homeworks")
    public R<List<Map<String, Object>>> homeworks() {
        return R.ok(service.homeworks(Ss.currentUserId()));
    }

    @GetMapping("/homeworks/{id}")
    public R<Map<String, Object>> homeworkDetail(@PathVariable long id) {
        return R.ok(service.homeworkDetail(Ss.currentUserId(), id));
    }

    public record SubmitReq(List<Map<String, Object>> answers) {}

    @PostMapping("/homeworks/{id}/submit")
    public R<Map<String, Object>> submit(@PathVariable long id, @RequestBody SubmitReq req) {
        long uid = Ss.currentUserId();
        Member m = memberMapper.selectOne(new com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper<Member>()
                .eq(Member::getUserId, uid).last("LIMIT 1"));
        String name = m == null || m.getRealName() == null ? "我" : m.getRealName();
        return R.ok(service.submitHomework(uid, id, name,
                req.answers() == null ? List.of() : req.answers()));
    }

    @GetMapping("/grades")
    public R<Map<String, Object>> grades() {
        return R.ok(service.grades(Ss.currentUserId()));
    }

    // ---------------- 作业草稿（自动保存） ----------------

    @GetMapping("/homeworks/{id}/draft")
    public R<Map<String, Object>> draft(@PathVariable long id) {
        return R.ok(service.getDraft(Ss.currentUserId(), id));
    }

    public record DraftReq(List<Map<String, Object>> answers, Integer elapsedSec) {}

    @PostMapping("/homeworks/{id}/draft")
    public R<Map<String, Object>> saveDraft(@PathVariable long id,
                                            @RequestBody(required = false) DraftReq req) {
        List<Map<String, Object>> ans = req == null || req.answers() == null ? List.of() : req.answers();
        int sec = req == null || req.elapsedSec() == null ? 0 : req.elapsedSec();
        return R.ok(service.saveDraft(Ss.currentUserId(), id, ans, sec));
    }

    @DeleteMapping("/homeworks/{id}/draft")
    public R<Void> clearDraft(@PathVariable long id) {
        service.clearDraft(Ss.currentUserId(), id);
        return R.ok(null);
    }

    /** 我的资料 + 积分 + 排行榜 + 下一关建议 */
    @GetMapping("/me")
    public R<Map<String, Object>> me() {
        long uid = Ss.currentUserId();
        Map<String, Object> out = new java.util.LinkedHashMap<>();
        Member m = memberMapper.selectOne(new com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper<Member>()
                .eq(Member::getUserId, uid).last("LIMIT 1"));
        if (m != null) {
            out.put("realName", m.getRealName());
            out.put("nickname", m.getNickname());
            out.put("teamCode", m.getTeamCode());
            out.put("company", m.getCompany());
            out.put("position", m.getPosition());
            out.put("headline", m.getHeadline());
            out.put("memberId", m.getId());
        }
        out.put("points", pointService.total(uid));
        out.put("rank", pointService.topN(50).stream()
                .filter(x -> x.get("userId") != null && ((Number) x.get("userId")).longValue() == uid)
                .findFirst().map(x -> pointService.topN(50).indexOf(x) + 1).orElse(0));
        out.put("leaderboard", pointService.topN(10));
        out.put("nextStage", learningService.nextStage(uid, "talent"));
        return R.ok(out);
    }
}
