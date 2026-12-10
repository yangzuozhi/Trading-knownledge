package com.campus.module.member;

import com.campus.common.BizCode;
import com.campus.common.BizException;
import com.campus.module.auth.PermissionService;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;

import java.time.LocalDate;
import java.time.temporal.ChronoUnit;
import java.util.*;

/**
 * 会员中心三大页面：会员主页（名片墙）、会员简介（对外名片）、会员详情（完整档案）。
 * 数据源统一为 member 表结构化档案字段，自定义扩展字段仍由 member_field_value 承担。
 */
@Service
public class MemberProfileService {

    /** 创业阶段字典 */
    public static final Map<String, String> STAGES = new LinkedHashMap<>();
    static {
        STAGES.put("idea", "构想期");
        STAGES.put("seed", "种子期");
        STAGES.put("pre_a", "Pre-A 轮");
        STAGES.put("series_a", "A 轮及以后");
        STAGES.put("growth", "成长期");
        STAGES.put("mature", "成熟期");
    }

    /** 允许会员自助维护的档案字段（编辑白名单） */
    private static final Set<String> EDITABLE = Set.of(
            "avatar", "photo", "nickname", "gender", "birthday", "workYears", "title",
            "industry", "startupStage", "company", "position", "companyIntro", "school", "city",
            "headline", "intro", "expertise", "offer", "need", "tags", "wechat", "website",
            "phone", "email");

    private final MemberProfileMapper profileMapper;
    private final MemberMapper memberMapper;
    private final MemberFieldService fieldService;
    private final PermissionService permissionService;
    private final JdbcTemplate jdbc;

    public MemberProfileService(MemberProfileMapper p, MemberMapper m,
                                MemberFieldService f, PermissionService perm,
                                JdbcTemplate jdbc) {
        this.profileMapper = p;
        this.memberMapper = m;
        this.fieldService = f;
        this.permissionService = perm;
        this.jdbc = jdbc;
    }

    // ---------------- 字典 ----------------

    public Map<String, Object> filters() {
        Map<String, Object> o = new LinkedHashMap<>();
        o.put("teams", MemberService.TEAMS.stream().map(t -> {
            Map<String, Object> m = new LinkedHashMap<>();
            m.put("code", t.code());
            m.put("name", t.name());
            m.put("side", t.side());
            m.put("desc", t.desc());
            return m;
        }).toList());
        o.put("levels", MemberService.LEVELS.stream()
                .map(l -> Map.of("code", l, "name", MemberService.LEVEL_NAMES.get(l))).toList());
        o.put("stages", STAGES.entrySet().stream()
                .map(e -> Map.of("code", e.getKey(), "name", e.getValue())).toList());
        o.put("industries", profileMapper.selectIndustries());
        return o;
    }

    // ---------------- 会员主页 ----------------

    public Map<String, Object> home() {
        Map<String, Object> stats = new LinkedHashMap<>(profileMapper.selectHomeStats());
        List<Map<String, Object>> featured = profileMapper.selectCards(null, null, null, null, null, 1, 0, 8);
        List<Map<String, Object>> newest = profileMapper.selectCards(null, null, null, null, null, null, 0, 24);
        newest.forEach(this::decorateCard);
        // 最新入会：按入会时间倒序取前 8
        List<Map<String, Object>> latest = newest.stream()
                .sorted((a, b) -> String.valueOf(b.get("joinDate")).compareTo(String.valueOf(a.get("joinDate"))))
                .limit(8).toList();

        Map<String, Object> res = new LinkedHashMap<>();
        res.put("stats", stats);
        res.put("teamDistribution", profileMapper.selectTeamDistribution().stream().map(r -> {
            Map<String, Object> m = new LinkedHashMap<>(r);
            m.put("teamName", MemberService.TEAM_MAP.get(String.valueOf(r.get("teamCode"))));
            return m;
        }).toList());
        res.put("featured", featured);
        res.put("latest", latest);
        res.put("total", profileMapper.countCards(null, null, null, null, null, null));
        return res;
    }

    /** 名片墙分页 */
    public Map<String, Object> page(String keyword, String teamCode, String industry,
                                    String stage, String level, long page, long size) {
        long offset = Math.max(0, (page - 1) * size);
        List<Map<String, Object>> records =
                profileMapper.selectCards(keyword, teamCode, industry, stage, level, null, offset, size);
        records.forEach(this::decorateCard);
        long total = profileMapper.countCards(keyword, teamCode, industry, stage, level, null);
        Map<String, Object> res = new LinkedHashMap<>();
        res.put("records", records);
        res.put("total", total);
        res.put("page", page);
        res.put("size", size);
        return res;
    }

    // ---------------- 会员简介 ----------------

    /** 对外名片（脱敏联系方式，供全员浏览） */
    public Map<String, Object> profile(long id, long viewerId) {
        Map<String, Object> m = profileMapper.selectProfile(id);
        if (m == null) throw new BizException(BizCode.NOT_FOUND, "会员不存在");
        boolean self = Objects.equals(asLong(m.get("userId")), viewerId);
        boolean manager = permissionService.hasPerm(viewerId, "member:manage");
        decorateCard(m);
        Map<String, Object> stats = profileMapper.selectContribution(asLong(m.get("userId")));
        m.put("contribution", stats);
        m.put("completeness", completeness(m));
        m.put("joinDays", joinDays(m.get("joinDate")));
        m.put("self", self);
        m.put("canEdit", self || manager);
        if (!self && !manager) {
            m.put("phone", maskPhone(str(m.get("phone"))));
            m.put("email", maskEmail(str(m.get("email"))));
        }
        return m;
    }

    /** 我的名片：按当前登录账号取会员档案 */
    public Map<String, Object> myProfile(long userId) {
        Map<String, Object> m = profileMapper.selectByUserId(userId);
        if (m == null) {
            Map<String, Object> res = new LinkedHashMap<>();
            res.put("member", null);
            res.put("message", "当前账号还没有会员档案，请联系管理员建档或提交入会申请");
            return res;
        }
        Map<String, Object> res = new LinkedHashMap<>();
        res.put("member", profile(asLong(m.get("id")), userId));
        return res;
    }

    // ---------------- 会员详情 ----------------

    public Map<String, Object> detail(long id, long viewerId) {
        Map<String, Object> m = profileMapper.selectProfile(id);
        if (m == null) throw new BizException(BizCode.NOT_FOUND, "会员不存在");
        boolean self = Objects.equals(asLong(m.get("userId")), viewerId);
        boolean manager = permissionService.hasPerm(viewerId, "member:manage");
        if (!self && !manager) throw new BizException(BizCode.FORBIDDEN, "仅本人或管理员可查看完整档案");

        decorateCard(m);
        long userId = asLong(m.get("userId"));
        Map<String, Object> res = new LinkedHashMap<>(m);
        res.put("contribution", profileMapper.selectContribution(userId));
        res.put("recentMaterials", profileMapper.selectRecentMaterials(userId));
        res.put("customFields", fieldService.valuesOf(id));
        res.put("completeness", completeness(m));
        res.put("joinDays", joinDays(m.get("joinDate")));
        res.put("self", self);
        res.put("canEdit", true);
        return res;
    }

    // ---------------- 用户中心（管理员代为浏览） ----------------

    /**
     * 以会员视角还原「我的中心」整页数据：账号卡 + 我的资料 + 我的权限 + 个人数据。
     * 与 PersonalCenter 前端页面字段一一对应，仅管理员可调用。
     */
    public Map<String, Object> workspace(long memberId, long viewerId) {
        if (!permissionService.hasPerm(viewerId, "member:manage")) {
            throw new BizException(BizCode.FORBIDDEN, "仅会员管理员可浏览他人用户中心");
        }
        Map<String, Object> m = detail(memberId, viewerId);
        long userId = asLong(m.get("userId"));

        Map<String, Object> account = new LinkedHashMap<>();
        account.put("userId", userId);
        account.put("username", m.get("username"));
        account.put("realName", m.get("realName"));
        account.put("avatar", m.get("avatar"));
        account.put("roleCode", m.get("roleCode"));
        account.put("memberNo", m.get("memberNo"));
        account.put("teamName", m.get("teamName"));
        account.put("levelName", m.get("levelName"));
        account.put("title", m.get("title"));
        account.put("accountStatus", m.get("accountStatus"));

        if (userId > 0) {
            List<Map<String, Object>> rows = jdbc.queryForList(
                    "SELECT u.username, u.real_name AS realName, u.status, u.main_role_code AS roleCode, " +
                    "       r.role_name AS roleName, DATE_FORMAT(u.create_time,'%Y-%m-%d') AS createTime " +
                    "FROM sys_user u LEFT JOIN sys_role r ON r.role_code = u.main_role_code WHERE u.id = ?", userId);
            if (!rows.isEmpty()) {
                Map<String, Object> u = rows.get(0);
                account.putAll(u);
                int st = Integer.parseInt(String.valueOf(u.getOrDefault("status", 1)));
                account.put("statusText", st == 1 ? "正常" : "已停用");
            }
        }

        List<Map<String, Object>> perms = userId > 0
                ? jdbc.queryForList(
                    "SELECT p.perm_code AS code, p.perm_name AS name FROM sys_user_role ur " +
                    "JOIN sys_role_permission rp ON rp.role_id = ur.role_id " +
                    "JOIN sys_permission p ON p.id = rp.perm_id WHERE ur.user_id = ? ORDER BY p.id", userId)
                : List.of();

        Map<String, Object> stats = new LinkedHashMap<>();
        if (userId > 0) {
            long points = jdbc.queryForObject(
                    "SELECT COALESCE(SUM(`change`),0) FROM point_record WHERE user_id = ?", Long.class, userId);
            long rank = jdbc.queryForObject(
                    "SELECT COUNT(*)+1 FROM (SELECT user_id, SUM(`change`) s FROM point_record GROUP BY user_id) t " +
                    "WHERE t.s > ?", Long.class, points);
            stats.put("points", points);
            stats.put("rank", rank);
            stats.put("materialTotal", cnt(userId, "SELECT COUNT(*) FROM raw_material WHERE is_deleted=0 AND creator=?"));
            stats.put("materialPassed", cnt(userId, "SELECT COUNT(*) FROM raw_material WHERE is_deleted=0 AND creator=? AND audit_status='PASSED'"));
            stats.put("materialPending", cnt(userId, "SELECT COUNT(*) FROM raw_material WHERE is_deleted=0 AND creator=? AND audit_status IN ('PENDING','AUDITING')"));
            stats.put("studyCount", cnt(userId, "SELECT COUNT(*) FROM study_record WHERE user_id=?"));
            stats.put("studyFinished", cnt(userId, "SELECT COUNT(*) FROM study_record WHERE user_id=? AND finished=1"));
            stats.put("examCount", cnt(userId, "SELECT COUNT(*) FROM exam_result WHERE user_id=?"));
            stats.put("examPassed", cnt(userId, "SELECT COUNT(*) FROM exam_result WHERE user_id=? AND passed=1"));
        }

        Map<String, Object> res = new LinkedHashMap<>();
        res.put("account", account);
        res.put("member", m);
        res.put("perms", perms);
        res.put("stats", stats);
        return res;
    }

    private long cnt(long uid, String sql) {
        try {
            Long v = jdbc.queryForObject(sql, Long.class, uid);
            return v == null ? 0 : v;
        } catch (Exception e) {
            return 0;
        }
    }

    // ---------------- 编辑与访问量 ----------------

    @SuppressWarnings("unchecked")
    public void updateProfile(long id, Map<String, Object> body, long operatorId) {
        Member m = memberMapper.selectById(id);
        if (m == null || (m.getIsDeleted() != null && m.getIsDeleted() == 1))
            throw new BizException(BizCode.NOT_FOUND, "会员不存在");
        boolean self = Objects.equals(m.getUserId(), operatorId);
        boolean manager = permissionService.hasPerm(operatorId, "member:manage");
        if (!self && !manager) throw new BizException(BizCode.FORBIDDEN, "只能编辑自己的会员档案");

        Member update = new Member();
        update.setId(id);
        for (Map.Entry<String, Object> e : body.entrySet()) {
            if (!EDITABLE.contains(e.getKey())) continue;
            Object v = e.getValue();
            String sv = v == null ? null : String.valueOf(v).trim();
            switch (e.getKey()) {
                case "avatar" -> update.setAvatar(sv);
                case "photo" -> update.setPhoto(sv);
                case "nickname" -> update.setNickname(sv);
                case "gender" -> update.setGender(sv);
                case "birthday" -> update.setBirthday(sv == null || sv.isEmpty() ? null : LocalDate.parse(sv));
                case "workYears" -> update.setWorkYears(sv == null || sv.isEmpty() ? null : Integer.valueOf(sv));
                case "title" -> update.setTitle(sv);
                case "industry" -> update.setIndustry(sv);
                case "startupStage" -> update.setStartupStage(sv);
                case "company" -> update.setCompany(sv);
                case "position" -> update.setPosition(sv);
                case "companyIntro" -> update.setCompanyIntro(sv);
                case "school" -> update.setSchool(sv);
                case "city" -> update.setCity(sv);
                case "headline" -> update.setHeadline(sv);
                case "intro" -> update.setIntro(sv);
                case "expertise" -> update.setExpertise(sv);
                case "offer" -> update.setOffer(sv);
                case "need" -> update.setNeed(sv);
                case "tags" -> update.setTags(sv);
                case "wechat" -> update.setWechat(sv);
                case "website" -> update.setWebsite(sv);
                case "phone" -> update.setPhone(sv);
                case "email" -> update.setEmail(sv);
                default -> { }
            }
        }
        update.setUpdater(operatorId);
        memberMapper.updateById(update);
    }

    /** 名片访问量 +1（本人访问不计） */
    public void incrView(long id, long viewerId) {
        Map<String, Object> m = profileMapper.selectProfile(id);
        if (m == null) return;
        if (Objects.equals(asLong(m.get("userId")), viewerId)) return;
        Member u = new Member();
        u.setId(id);
        u.setViewCount((m.get("viewCount") == null ? 0 : asLong(m.get("viewCount")).intValue()) + 1);
        memberMapper.updateById(u);
    }

    // ---------------- 内部工具 ----------------

    private void decorateCard(Map<String, Object> m) {
        if (m == null) return;
        String team = str(m.get("teamCode"));
        m.put("teamName", MemberService.TEAM_MAP.getOrDefault(team, team));
        m.put("levelName", MemberService.LEVEL_NAMES.getOrDefault(str(m.get("level")), str(m.get("level"))));
        String stage = str(m.get("startupStage"));
        m.put("stageName", stage == null ? null : STAGES.get(stage));
        m.put("expertiseList", splitCsv(str(m.get("expertise"))));
        m.put("tagsList", splitCsv(str(m.get("tags"))));
        m.put("offerList", splitCsv(str(m.get("offer"))));
        m.put("needList", splitCsv(str(m.get("need"))));
    }

    /** 档案完整度：12 个关键字段非空占比 */
    private Map<String, Object> completeness(Map<String, Object> m) {
        String[] keys = {"avatar", "nickname", "title", "industry", "startupStage", "headline",
                "intro", "expertise", "offer", "tags", "city", "wechat"};
        int filled = 0;
        List<String> missing = new ArrayList<>();
        for (String k : keys) {
            if (str(m.get(k)) != null) filled++;
            else missing.add(k);
        }
        Map<String, Object> r = new LinkedHashMap<>();
        r.put("percent", Math.round(filled * 100f / keys.length));
        r.put("filled", filled);
        r.put("total", keys.length);
        r.put("missing", missing);
        return r;
    }

    private long joinDays(Object joinDate) {
        if (joinDate == null) return 0;
        try {
            LocalDate d = joinDate instanceof LocalDate ld ? ld : LocalDate.parse(String.valueOf(joinDate));
            return Math.max(0, ChronoUnit.DAYS.between(d, LocalDate.now()));
        } catch (Exception e) {
            return 0;
        }
    }

    private static List<String> splitCsv(String s) {
        if (s == null || s.isBlank()) return List.of();
        return Arrays.stream(s.split("[,，;；]"))
                .map(String::trim).filter(x -> !x.isEmpty()).toList();
    }

    private static String maskPhone(String phone) {
        if (phone == null || phone.length() < 7) return phone;
        return phone.substring(0, 3) + "****" + phone.substring(phone.length() - 4);
    }

    private static String maskEmail(String email) {
        if (email == null || !email.contains("@")) return email;
        int at = email.indexOf('@');
        String name = email.substring(0, at);
        return (name.length() <= 2 ? name.charAt(0) + "*" : name.charAt(0) + "***") + email.substring(at);
    }

    private static String str(Object o) {
        if (o == null) return null;
        String s = String.valueOf(o).trim();
        return s.isEmpty() ? null : s;
    }

    private static Long asLong(Object o) {
        if (o == null) return 0L;
        if (o instanceof Number n) return n.longValue();
        try { return Long.parseLong(String.valueOf(o)); } catch (Exception e) { return 0L; }
    }
}
