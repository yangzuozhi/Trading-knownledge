package com.campus.module.member;

import com.campus.common.R;
import com.campus.module.auth.Ss;
import org.springframework.web.bind.annotation.*;

import java.util.Map;

/**
 * 会员中心：会员主页 / 会员简介 / 会员详情。
 * 浏览对全体登录用户开放；档案编辑限本人或具备 member:manage 的管理员。
 */
@RestController
@RequestMapping("/api/member-center")
public class MemberProfileController {

    private final MemberProfileService service;

    public MemberProfileController(MemberProfileService service) {
        this.service = service;
    }

    /** 筛选字典：团 / 等级 / 创业阶段 / 行业 */
    @GetMapping("/filters")
    public R<Map<String, Object>> filters() {
        return R.ok(service.filters());
    }

    /** 会员主页概览：统计 + 五团分布 + 推荐会员 + 最新入会 */
    @GetMapping("/home")
    public R<Map<String, Object>> home() {
        return R.ok(service.home());
    }

    /** 名片墙（分页 + 筛选） */
    @GetMapping("/members")
    public R<Map<String, Object>> members(@RequestParam(required = false) String keyword,
                                          @RequestParam(required = false) String teamCode,
                                          @RequestParam(required = false) String industry,
                                          @RequestParam(required = false) String stage,
                                          @RequestParam(required = false) String level,
                                          @RequestParam(defaultValue = "1") long page,
                                          @RequestParam(defaultValue = "12") long size) {
        return R.ok(service.page(keyword, teamCode, industry, stage, level, page, size));
    }

    /** 会员简介（对外名片，联系方式脱敏） */
    @GetMapping("/members/{id}")
    public R<Map<String, Object>> profile(@PathVariable long id) {
        return R.ok(service.profile(id, Ss.currentUserId()));
    }

    /** 会员详情（完整档案 + 贡献统计 + 最近动态 + 自定义字段） */
    @GetMapping("/members/{id}/detail")
    public R<Map<String, Object>> detail(@PathVariable long id) {
        return R.ok(service.detail(id, Ss.currentUserId()));
    }

    /** 我的名片 */
    @GetMapping("/me")
    public R<Map<String, Object>> me() {
        return R.ok(service.myProfile(Ss.currentUserId()));
    }

    /** 以会员视角浏览其「我的中心」：账号卡 + 资料 + 权限 + 个人数据（仅管理员） */
    @GetMapping("/members/{id}/workspace")
    public R<Map<String, Object>> workspace(@PathVariable long id) {
        return R.ok(service.workspace(id, Ss.currentUserId()));
    }

    /** 编辑档案（本人或管理员） */
    @PutMapping("/members/{id}/profile")
    public R<Void> update(@PathVariable long id, @RequestBody Map<String, Object> body) {
        service.updateProfile(id, body, Ss.currentUserId());
        return R.ok(null);
    }

    /** 名片访问量 +1 */
    @PostMapping("/members/{id}/view")
    public R<Void> view(@PathVariable long id) {
        service.incrView(id, Ss.currentUserId());
        return R.ok(null);
    }
}
