package com.campus.module.learn;

import com.campus.common.R;
import com.campus.module.auth.Ss;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;

import java.util.List;
import java.util.Map;

/**
 * 学员端 V2 接口（五中心）。
 *
 * <pre>
 * 学习中心
 *   GET  /api/learn/center?tab=&keyword=&type=   应学/在学/已学 三组任务 + 统计
 *   GET  /api/learn/homework-center              作业中心（KPI + 作业 + 分组 + 走势）
 *   GET  /api/learn/goals                        我的学习目标
 *   POST /api/learn/goals                        新建目标
 *   POST /api/learn/goals/{id}                   更新目标
 *   POST /api/learn/goals/{id}/done              完成目标（+3 积分）
 *   DELETE /api/learn/goals/{id}                 删除目标
 *
 * 数据中心
 *   GET  /api/learn/data?days=14                 总览 + 趋势 + 能力 + 成绩 + 日历 + 流水
 *
 * 会员中心
 *   GET  /api/learn/member                       等级 / 权益 / 商城 / 成长任务 / 榜单
 *
 * 设置中心
 *   GET  /api/learn/settings                     资料 + 偏好 + 安全
 *   POST /api/learn/settings                     保存偏好
 *   POST /api/learn/settings/profile             更新个人资料
 *
 * 笔记 & 收藏
 *   GET  /api/learn/notes?textbookId=
 *   POST /api/learn/notes
 *   DELETE /api/learn/notes/{id}
 *   GET  /api/learn/favorites
 *   POST /api/learn/favorites/toggle
 * </pre>
 */
@RestController
@RequestMapping("/api/learn")
@PreAuthorize("@ss.hasPerm('learn:study')")
public class LearnCenterController {

    private final LearnCenterService service;

    public LearnCenterController(LearnCenterService s) {
        this.service = s;
    }

    // ---------------- 学习中心 ----------------

    @GetMapping("/center")
    public R<Map<String, Object>> center(@RequestParam(required = false) String tab,
                                         @RequestParam(required = false) String keyword,
                                         @RequestParam(required = false) String type) {
        return R.ok(service.learnCenter(Ss.currentUserId(), tab, keyword, type));
    }

    /**
     * 作业中心：KPI + 全部作业 + 按类型/教材分组 + 成绩走势 + 临近截止。
     */
    @GetMapping("/homework-center")
    public R<Map<String, Object>> homeworkCenter() {
        return R.ok(service.homeworkCenter(Ss.currentUserId()));
    }

    @GetMapping("/goals")
    public R<List<Map<String, Object>>> goals() {
        return R.ok(service.myGoals(Ss.currentUserId()));
    }

    @PostMapping("/goals")
    public R<LearnGoal> createGoal(@RequestBody LearnGoal body) {
        return R.ok(service.createGoal(Ss.currentUserId(), body));
    }

    @PostMapping("/goals/{id}")
    public R<Void> updateGoal(@PathVariable long id, @RequestBody LearnGoal body) {
        service.updateGoal(Ss.currentUserId(), id, body);
        return R.ok(null);
    }

    @PostMapping("/goals/{id}/done")
    public R<Map<String, Object>> doneGoal(@PathVariable long id) {
        return R.ok(service.doneGoal(Ss.currentUserId(), id));
    }

    @DeleteMapping("/goals/{id}")
    public R<Void> deleteGoal(@PathVariable long id) {
        service.deleteGoal(Ss.currentUserId(), id);
        return R.ok(null);
    }

    // ---------------- 数据中心 ----------------

    @GetMapping("/data")
    public R<Map<String, Object>> data(@RequestParam(defaultValue = "14") int days) {
        return R.ok(service.dataCenter(Ss.currentUserId(), days));
    }

    // ---------------- 会员中心 ----------------

    @GetMapping("/member")
    public R<Map<String, Object>> member() {
        return R.ok(service.memberCenter(Ss.currentUserId()));
    }

    // ---------------- 设置中心 ----------------

    @GetMapping("/settings")
    public R<Map<String, Object>> settings() {
        return R.ok(service.settings(Ss.currentUserId()));
    }

    @PostMapping("/settings")
    public R<LearnSetting> saveSettings(@RequestBody LearnSetting body) {
        return R.ok(service.saveSetting(Ss.currentUserId(), body));
    }

    @PostMapping("/settings/profile")
    public R<Void> updateProfile(@RequestBody Map<String, Object> body) {
        service.updateProfile(Ss.currentUserId(), body);
        return R.ok(null);
    }

    // ---------------- 笔记 ----------------

    @GetMapping("/notes")
    public R<List<LearnNote>> notes(@RequestParam(required = false) Long textbookId) {
        return R.ok(service.myNotes(Ss.currentUserId(), textbookId));
    }

    @PostMapping("/notes")
    public R<LearnNote> saveNote(@RequestBody LearnNote body) {
        return R.ok(service.saveNote(Ss.currentUserId(), body));
    }

    @DeleteMapping("/notes/{id}")
    public R<Void> deleteNote(@PathVariable long id) {
        service.deleteNote(Ss.currentUserId(), id);
        return R.ok(null);
    }

    // ---------------- 收藏 ----------------

    @GetMapping("/favorites")
    public R<List<LearnFavorite>> favorites() {
        return R.ok(service.myFavorites(Ss.currentUserId()));
    }

    public record FavReq(String bizType, Long bizId, String title) {}

    @PostMapping("/favorites/toggle")
    public R<Map<String, Object>> toggleFav(@RequestBody FavReq req) {
        return R.ok(service.toggleFavorite(Ss.currentUserId(),
                req.bizType() == null ? "TEXTBOOK" : req.bizType(),
                req.bizId() == null ? 0 : req.bizId(), req.title()));
    }
}
