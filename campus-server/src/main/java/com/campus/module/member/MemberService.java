package com.campus.module.member;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.campus.common.BizCode;
import com.campus.common.BizException;
import com.campus.module.auth.PermissionService;
import com.campus.module.auth.SysUser;
import com.campus.module.auth.SysUserMapper;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.multipart.MultipartFile;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.nio.file.StandardCopyOption;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.*;

/**
 * 会员中心：五个团（教练/讲师/人才/流量/决策）的人员作为会员统一管理。
 * - 后台创建：管理员直接建账号 + 会员档案
 * - 自主注册：用户提交入会申请 → 管理员审批 → 自动建账号 + 档案
 * 会员与账号 1:1 关联（member.user_id ↔ sys_user.id），团别即主角色。
 */
@Service
public class MemberService {

    /** 五个团定义：code / 名称 / 侧（运营端 / 教学端 / 学员端）/ 说明 */
    public record Team(String code, String name, String side, String desc) {}

    public static final List<Team> TEAMS = List.of(
            new Team("coach", "教练团", "teach", "创业教练、导师，负责备课、授课与学员辅导"),
            new Team("teacher", "讲师团", "teach", "专业讲师，负责课程讲授与录课内容产出"),
            new Team("talent", "人才团", "learn", "创业者 / 学员，参与课程学习与项目孵化"),
            new Team("traffic", "流量团", "learn", "运营推广人员，负责招生、活动与传播"),
            new Team("decision", "决策团", "learn", "投资人与决策层，负责项目评审与资源对接")
    );

    public static final Map<String, String> TEAM_MAP = new LinkedHashMap<>();
    static { TEAMS.forEach(t -> TEAM_MAP.put(t.code(), t.name())); }

    public static final List<String> LEVELS = List.of("normal", "senior", "partner");
    public static final Map<String, String> LEVEL_NAMES = Map.of(
            "normal", "普通会员", "senior", "高级会员", "partner", "合伙人");

    private final MemberMapper memberMapper;
    private final MemberApplyMapper applyMapper;
    private final SysUserMapper userMapper;
    private final PermissionService permissionService;

    public MemberService(MemberMapper m, MemberApplyMapper a, SysUserMapper u, PermissionService p) {
        this.memberMapper = m; this.applyMapper = a; this.userMapper = u; this.permissionService = p;
    }

    // ---------------- 字典与概览 ----------------

    public Map<String, Object> teams() {
        List<Map<String, Object>> list = new ArrayList<>();
        for (Team t : TEAMS) {
            Map<String, Object> o = new LinkedHashMap<>();
            o.put("code", t.code());
            o.put("name", t.name());
            o.put("side", t.side());
            o.put("desc", t.desc());
            list.add(o);
        }
        Map<String, Object> res = new LinkedHashMap<>();
        res.put("teams", list);
        res.put("levels", LEVELS.stream().map(l -> Map.of("code", l, "name", LEVEL_NAMES.get(l))).toList());
        return res;
    }

    /** 会员总览：按团统计 + 来源统计 + 待审申请数 */
    public Map<String, Object> overview() {
        Map<String, Long> byTeam = new HashMap<>();
        Map<String, Long> activeByTeam = new HashMap<>();
        Map<String, Long> pointsByTeam = new HashMap<>();
        long total = 0, active = 0, points = 0;
        for (Map<String, Object> r : memberMapper.selectTeamStats()) {
            String code = (String) r.get("teamCode");
            long t = num(r.get("total")), a = num(r.get("active")), p = num(r.get("points"));
            byTeam.put(code, t);
            activeByTeam.put(code, a);
            pointsByTeam.put(code, p);
            total += t; active += a; points += p;
        }
        long selfCount = 0, adminCount = 0;
        for (Map<String, Object> r : memberMapper.selectSourceStats()) {
            if ("SELF".equals(r.get("source"))) selfCount = num(r.get("cnt"));
            else adminCount += num(r.get("cnt"));
        }
        long pendingApply = applyMapper.countWithJoin("PENDING", null);

        List<Map<String, Object>> teams = new ArrayList<>();
        for (Team t : TEAMS) {
            Map<String, Object> o = new LinkedHashMap<>();
            o.put("code", t.code());
            o.put("name", t.name());
            o.put("desc", t.desc());
            o.put("total", byTeam.getOrDefault(t.code(), 0L));
            o.put("active", activeByTeam.getOrDefault(t.code(), 0L));
            o.put("points", pointsByTeam.getOrDefault(t.code(), 0L));
            o.put("percent", total == 0 ? 0 : Math.round(byTeam.getOrDefault(t.code(), 0L) * 1000f / total) / 10f);
            teams.add(o);
        }
        Map<String, Object> res = new LinkedHashMap<>();
        res.put("total", total);
        res.put("active", active);
        res.put("points", points);
        res.put("selfRegistered", selfCount);
        res.put("adminCreated", adminCount);
        res.put("pendingApply", pendingApply);
        res.put("teams", teams);
        return res;
    }

    // ---------------- 列表与详情 ----------------

    public Map<String, Object> page(String teamCode, String status, String level, String keyword,
                                    long page, long size) {
        long offset = Math.max(0, (page - 1) * size);
        List<Map<String, Object>> records = memberMapper.selectWithJoin(teamCode, status, level, keyword, offset, size);
        records.forEach(r -> {
            r.put("teamName", TEAM_MAP.get(r.get("teamCode")));
            r.put("levelName", LEVEL_NAMES.get(r.get("level")));
        });
        long total = memberMapper.countWithJoin(teamCode, status, level, keyword);
        Map<String, Object> res = new LinkedHashMap<>();
        res.put("records", records);
        res.put("total", total);
        res.put("page", page);
        res.put("size", size);
        return res;
    }

    /** 后台创建会员：同时建账号与档案 */
    @Transactional
    public Map<String, Object> createByAdmin(long operatorId, CreateReq req) {
        validateTeam(req.teamCode());
        if (req.username() == null || req.username().isBlank())
            throw new BizException(BizCode.PARAM_ERROR, "账号不能为空");
        if (req.password() == null || req.password().length() < 8)
            throw new BizException(BizCode.PARAM_ERROR, "初始密码不得少于 8 位");
        if (req.realName() == null || req.realName().isBlank())
            throw new BizException(BizCode.PARAM_ERROR, "姓名不能为空");
        Long dup = userMapper.selectCount(new LambdaQueryWrapper<SysUser>()
                .eq(SysUser::getUsername, req.username()));
        if (dup > 0) throw new BizException(BizCode.PARAM_ERROR, "账号已存在：" + req.username());

        SysUser u = SysUser.builder()
                .username(req.username())
                .password(new BCryptPasswordEncoder().encode(req.password()))
                .realName(req.realName()).mainRoleCode(req.teamCode())
                .orgId(1L).status(1).creator(operatorId).build();
        userMapper.insert(u);

        Member m = Member.builder()
                .memberNo(nextMemberNo())
                .userId(u.getId())
                .teamCode(req.teamCode())
                .realName(req.realName())
                .phone(req.phone()).email(req.email())
                .company(req.company()).position(req.position()).city(req.city())
                .level(req.level() == null || req.level().isBlank() ? "normal" : req.level())
                .points(0).status("ACTIVE").source("ADMIN")
                .joinDate(LocalDate.now()).remark(req.remark())
                .creator(operatorId).isDeleted(0).build();
        memberMapper.insert(m);

        Map<String, Object> res = new LinkedHashMap<>();
        res.put("memberId", m.getId());
        res.put("userId", u.getId());
        res.put("memberNo", m.getMemberNo());
        return res;
    }

    public record CreateReq(String username, String password, String realName, String teamCode,
                            String phone, String email, String company, String position, String city,
                            String level, String remark) {}

    /** 编辑会员资料（不改账号与团别，团别变更需走「调整团别」） */
    @Transactional
    public void update(long operatorId, long id, Map<String, Object> body) {
        Member m = require(id);
        if (body.get("realName") != null) m.setRealName(str(body.get("realName")));
        if (body.get("phone") != null) m.setPhone(str(body.get("phone")));
        if (body.get("email") != null) m.setEmail(str(body.get("email")));
        if (body.get("company") != null) m.setCompany(str(body.get("company")));
        if (body.get("position") != null) m.setPosition(str(body.get("position")));
        if (body.get("city") != null) m.setCity(str(body.get("city")));
        if (body.get("level") != null) m.setLevel(str(body.get("level")));
        if (body.get("remark") != null) m.setRemark(str(body.get("remark")));
        m.setUpdater(operatorId);
        memberMapper.updateById(m);
    }

    /** 调整团别：同步更新账号主角色，权限即时生效 */
    @Transactional
    public void changeTeam(long operatorId, long id, String teamCode) {
        validateTeam(teamCode);
        Member m = require(id);
        SysUser u = userMapper.selectById(m.getUserId());
        if (u == null) throw new BizException(BizCode.NOT_FOUND, "关联账号不存在");
        m.setTeamCode(teamCode);
        m.setUpdater(operatorId);
        memberMapper.updateById(m);
        u.setMainRoleCode(teamCode);
        u.setUpdater(operatorId);
        userMapper.updateById(u);
        permissionService.evict(m.getUserId());
    }

    /** 启用/停用：同步锁定账号 */
    @Transactional
    public void changeStatus(long operatorId, long id, String status) {
        if (!Set.of("ACTIVE", "DISABLED").contains(status))
            throw new BizException(BizCode.PARAM_ERROR, "状态非法");
        Member m = require(id);
        m.setStatus(status);
        m.setUpdater(operatorId);
        memberMapper.updateById(m);
        SysUser u = userMapper.selectById(m.getUserId());
        if (u != null) {
            u.setStatus("ACTIVE".equals(status) ? 1 : 0);
            u.setUpdater(operatorId);
            userMapper.updateById(u);
            permissionService.evict(m.getUserId());
        }
    }

    /** 删除会员：软删会员档案，账号同步软删 */
    @Transactional
    public void delete(long operatorId, long id) {
        Member m = require(id);
        m.setIsDeleted(1);
        m.setUpdater(operatorId);
        memberMapper.updateById(m);
        SysUser u = userMapper.selectById(m.getUserId());
        if (u != null) {
            u.setStatus(0);
            userMapper.updateById(u);
            permissionService.evict(m.getUserId());
        }
    }

    /** 批量删除（软删除 + 同步禁用账号），返回成功条数 */
    @Transactional
    public int batchDelete(long operatorId, List<Long> ids) {
        if (ids == null || ids.isEmpty()) return 0;
        int n = 0;
        for (Long id : ids) {
            if (id == null) continue;
            Member m = memberMapper.selectById(id);
            if (m == null || Objects.equals(m.getIsDeleted(), 1)) continue;
            m.setIsDeleted(1);
            m.setUpdater(operatorId);
            memberMapper.updateById(m);
            SysUser u = userMapper.selectById(m.getUserId());
            if (u != null) {
                u.setStatus(0);
                userMapper.updateById(u);
                permissionService.evict(m.getUserId());
            }
            n++;
        }
        return n;
    }

    /** 头像/形象照上传目录（前端 public 目录，构建后由 Nginx 直出） */
    @Value("${app.upload.avatar-dir:/workspace/campus-platform/campus-web/admin-web/public/uploads/avatar}")
    private String avatarDir;

    /**
     * 上传会员头像。本人或管理员可操作。
     * 文件落到前端 public/uploads/avatar，返回可直接访问的相对 URL。
     */
    public Map<String, Object> uploadAvatar(long operatorId, long id, MultipartFile file, boolean admin) {
        Member m = require(id);
        if (!admin && !Objects.equals(m.getUserId(), operatorId))
            throw new BizException(BizCode.FORBIDDEN, "只能修改自己的头像");
        if (file == null || file.isEmpty())
            throw new BizException(BizCode.PARAM_ERROR, "请选择图片文件");

        String original = Optional.ofNullable(file.getOriginalFilename()).orElse("avatar.jpg");
        String ext = original.contains(".")
                ? original.substring(original.lastIndexOf('.') + 1).toLowerCase(Locale.ROOT) : "jpg";
        if (!List.of("jpg", "jpeg", "png", "webp", "gif").contains(ext))
            throw new BizException(BizCode.PARAM_ERROR, "仅支持 jpg / png / webp / gif 图片");
        if (file.getSize() > 5L * 1024 * 1024)
            throw new BizException(BizCode.PARAM_ERROR, "图片不得超过 5MB");

        try {
            Path dir = Paths.get(avatarDir);
            Files.createDirectories(dir);
            String name = "m" + id + "-" + System.currentTimeMillis() + "." + ext;
            Files.copy(file.getInputStream(), dir.resolve(name), StandardCopyOption.REPLACE_EXISTING);

            String url = "/uploads/avatar/" + name;
            Member upd = new Member();
            upd.setId(id);
            upd.setAvatar(url);
            // 形象照缺省时同步一份，名片墙与详情页都能看到
            if (m.getPhoto() == null || m.getPhoto().isBlank()) upd.setPhoto(url);
            upd.setUpdater(operatorId);
            memberMapper.updateById(upd);

            Map<String, Object> res = new LinkedHashMap<>();
            res.put("url", url);
            res.put("size", file.getSize());
            return res;
        } catch (IOException e) {
            throw new BizException(BizCode.ILLEGAL_STATE, "头像保存失败：" + e.getMessage());
        }
    }

    /** 本人上传自己的头像（我的中心用） */
    public Map<String, Object> uploadMyAvatar(long userId, MultipartFile file) {
        Member m = memberMapper.selectOne(new LambdaQueryWrapper<Member>()
                .eq(Member::getUserId, userId)
                .eq(Member::getIsDeleted, 0)
                .last("LIMIT 1"));
        if (m == null) throw new BizException(BizCode.NOT_FOUND, "当前账号尚未建立会员档案");
        return uploadAvatar(userId, m.getId(), file, true);
    }

    /** 可将已有账号（五团角色但无会员档案）直接吸纳为会员 */
    @Transactional
    public Map<String, Object> bindExisting(long operatorId, long userId, String level, String remark) {
        SysUser u = userMapper.selectById(userId);
        if (u == null) throw new BizException(BizCode.NOT_FOUND, "账号不存在");
        if (!TEAM_MAP.containsKey(u.getMainRoleCode()))
            throw new BizException(BizCode.PARAM_ERROR, "该账号角色不属于五个团");
        Long dup = memberMapper.selectCount(new LambdaQueryWrapper<Member>()
                .eq(Member::getUserId, userId).eq(Member::getIsDeleted, 0));
        if (dup > 0) throw new BizException(BizCode.PARAM_ERROR, "该账号已是会员");
        Member m = Member.builder()
                .memberNo(nextMemberNo()).userId(userId).teamCode(u.getMainRoleCode())
                .realName(u.getRealName() == null ? u.getUsername() : u.getRealName())
                .level(level == null ? "normal" : level).points(0).status("ACTIVE").source("ADMIN")
                .joinDate(LocalDate.now()).remark(remark).creator(operatorId).isDeleted(0).build();
        memberMapper.insert(m);
        return Map.of("memberId", m.getId(), "memberNo", m.getMemberNo());
    }

    public List<Map<String, Object>> candidateUsers() {
        return memberMapper.selectCandidateUsers();
    }

    // ---------------- 自助注册与审批 ----------------

    public record RegisterReq(String username, String password, String realName, String phone,
                              String email, String teamCode, String company, String position,
                              String city, String reason) {}

    /** 用户自助注册：提交入会申请（账号在审批通过后创建，避免无效账号堆积） */
    @Transactional
    public Map<String, Object> selfRegister(RegisterReq req) {
        validateTeam(req.teamCode());
        if (req.username() == null || req.username().isBlank())
            throw new BizException(BizCode.PARAM_ERROR, "账号不能为空");
        if (req.password() == null || req.password().length() < 8)
            throw new BizException(BizCode.PARAM_ERROR, "密码不得少于 8 位");
        if (req.realName() == null || req.realName().isBlank())
            throw new BizException(BizCode.PARAM_ERROR, "姓名不能为空");
        if (req.phone() == null || req.phone().isBlank())
            throw new BizException(BizCode.PARAM_ERROR, "手机号不能为空");

        Long dupUser = userMapper.selectCount(new LambdaQueryWrapper<SysUser>()
                .eq(SysUser::getUsername, req.username()));
        if (dupUser > 0) throw new BizException(BizCode.PARAM_ERROR, "账号已被占用，请换一个");
        Long dupApply = applyMapper.selectCount(new LambdaQueryWrapper<MemberApply>()
                .eq(MemberApply::getUsername, req.username).eq(MemberApply::getStatus, "PENDING"));
        if (dupApply > 0) throw new BizException(BizCode.PARAM_ERROR, "该账号已有待审批的申请，请耐心等待");

        MemberApply a = MemberApply.builder()
                .username(req.username()).realName(req.realName())
                .phone(req.phone()).email(req.email())
                .teamCode(req.teamCode()).company(req.company()).position(req.position()).city(req.city())
                .reason(req.reason()).status("PENDING").build();
        applyMapper.insert(a);

        // 注册即创建锁定账号（status=0），审批通过后激活；密码 BCrypt 落库，避免二次操作丢失
        SysUser u = SysUser.builder()
                .username(req.username())
                .password(new BCryptPasswordEncoder().encode(req.password()))
                .realName(req.realName()).mainRoleCode(req.teamCode())
                .orgId(1L).status(0).creator(0L).build();
        userMapper.insert(u);
        a.setUserId(u.getId());
        applyMapper.updateById(a);

        Map<String, Object> res = new LinkedHashMap<>();
        res.put("applyId", a.getId());
        res.put("status", "PENDING");
        res.put("message", "申请已提交，管理员审批通过后即可登录");
        return res;
    }

    public Map<String, Object> applyPage(String status, String teamCode, long page, long size) {
        long offset = Math.max(0, (page - 1) * size);
        List<Map<String, Object>> records = applyMapper.selectWithJoin(status, teamCode, offset, size);
        records.forEach(r -> r.put("teamName", TEAM_MAP.get(r.get("teamCode"))));
        long total = applyMapper.countWithJoin(status, teamCode);
        Map<String, Object> res = new LinkedHashMap<>();
        res.put("records", records);
        res.put("total", total);
        res.put("page", page);
        res.put("size", size);
        return res;
    }

    /** 审批入会申请：通过则激活账号 + 建会员档案 */
    @Transactional
    public Map<String, Object> auditApply(long operatorId, long applyId, boolean approved, String note) {
        MemberApply a = applyMapper.selectById(applyId);
        if (a == null) throw new BizException(BizCode.NOT_FOUND, "申请不存在");
        if (!"PENDING".equals(a.getStatus()))
            throw new BizException(BizCode.ILLEGAL_STATE, "该申请已处理");
        a.setAuditBy(operatorId);
        a.setAuditTime(LocalDateTime.now());
        a.setAuditNote(note);
        if (!approved) {
            a.setStatus("REJECTED");
            applyMapper.updateById(a);
            if (a.getUserId() != null) {
                SysUser u = userMapper.selectById(a.getUserId());
                if (u != null) { u.setStatus(0); userMapper.updateById(u); }
            }
            return Map.of("status", "REJECTED");
        }

        a.setStatus("APPROVED");
        SysUser u = a.getUserId() == null ? null : userMapper.selectById(a.getUserId());
        if (u == null) throw new BizException(BizCode.NOT_FOUND, "账号不存在");
        u.setStatus(1); // 激活
        u.setUpdater(operatorId);
        userMapper.updateById(u);

        Member m = Member.builder()
                .memberNo(nextMemberNo()).userId(u.getId()).teamCode(a.getTeamCode())
                .realName(a.getRealName()).phone(a.getPhone()).email(a.getEmail())
                .company(a.getCompany()).position(a.getPosition()).city(a.getCity())
                .level("normal").points(0).status("ACTIVE").source("SELF")
                .joinDate(LocalDate.now()).remark("自主注册，申请理由：" + (a.getReason() == null ? "" : a.getReason()))
                .creator(operatorId).isDeleted(0).build();
        memberMapper.insert(m);
        a.setMemberId(m.getId());
        applyMapper.updateById(a);
        permissionService.evict(u.getId());

        Map<String, Object> res = new LinkedHashMap<>();
        res.put("status", "APPROVED");
        res.put("memberId", m.getId());
        res.put("memberNo", m.getMemberNo());
        return res;
    }

    // ---------------- 内部 ----------------

    private Member require(long id) {
        Member m = memberMapper.selectById(id);
        if (m == null || (m.getIsDeleted() != null && m.getIsDeleted() == 1))
            throw new BizException(BizCode.NOT_FOUND, "会员不存在");
        return m;
    }

    private void validateTeam(String code) {
        if (code == null || !TEAM_MAP.containsKey(code))
            throw new BizException(BizCode.PARAM_ERROR, "团别非法，应为 coach/teacher/talent/traffic/decision");
    }

    /** 会员编号 MBR-YYYY-NNNN */
    private synchronized String nextMemberNo() {
        String year = LocalDate.now().format(DateTimeFormatter.ofPattern("yyyy"));
        long n = memberMapper.countByYear(year) + 1;
        String no;
        do {
            no = String.format("MBR-%s-%04d", year, n++);
        } while (memberMapper.selectCount(new LambdaQueryWrapper<Member>().eq(Member::getMemberNo, no)) > 0);
        return no;
    }

    private long num(Object o) {
        return o == null ? 0L : ((Number) o).longValue();
    }

    private String str(Object o) {
        return o == null ? null : o.toString();
    }
}
