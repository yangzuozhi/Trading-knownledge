package com.campus.module.auth;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.campus.common.BizCode;
import com.campus.common.BizException;
import com.campus.module.member.Member;
import com.campus.module.member.MemberMapper;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** 用户管理（PRD 8.1 账号体系）：admin 专属，user:manage 权限 */
@Service
public class UserService {

    private final SysUserMapper userMapper;
    private final PermissionMapper permissionMapper;
    private final PermissionService permissionService;
    /** 会员档案（账号与会员 1:1 联动；此处仅用 Mapper，避免与 MemberService 形成循环依赖） */
    private final MemberMapper memberMapper;
    private final UserAccountMapper accountMapper;

    public UserService(SysUserMapper u, PermissionMapper p, PermissionService ps,
                       MemberMapper mm, UserAccountMapper am) {
        this.userMapper = u; this.permissionMapper = p; this.permissionService = ps;
        this.memberMapper = mm; this.accountMapper = am;
    }

    /** 账号列表（联表带出会员档案：会员编号 / 所属团 / 会员状态） */
    public java.util.Map<String, Object> pageWithMember(long page, long size, String roleCode, String keyword) {
        long offset = Math.max(0, (page - 1) * size);
        java.util.List<java.util.Map<String, Object>> records =
                accountMapper.selectPage(roleCode, keyword, offset, size);
        long total = accountMapper.countPage(roleCode, keyword);
        java.util.Map<String, Object> res = new java.util.LinkedHashMap<>();
        res.put("records", records);
        res.put("total", total);
        res.put("page", page);
        res.put("size", size);
        return res;
    }

    public Page<SysUser> page(long page, long size, String roleCode, String keyword) {
        var w = new com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper<SysUser>()
                .eq(roleCode != null && !roleCode.isBlank(), SysUser::getMainRoleCode, roleCode)
                .and(keyword != null && !keyword.isBlank(),
                        x -> x.like(SysUser::getUsername, keyword).or().like(SysUser::getRealName, keyword))
                .orderByDesc(SysUser::getId);
        Page<SysUser> result = userMapper.selectPage(new Page<>(page, size), w);
        result.getRecords().forEach(u -> u.setPassword(null)); // 脱敏
        return result;
    }

    @Transactional
    public long create(long operatorId, String username, String password,
                       String realName, String mainRoleCode, Long orgId) {
        if (password == null || password.length() < 8)
            throw new BizException(BizCode.PARAM_ERROR, "密码不得少于 8 位");
        Long dup = userMapper.selectCount(new com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper<SysUser>()
                .eq(SysUser::getUsername, username));
        if (dup > 0) throw new BizException(BizCode.PARAM_ERROR, "用户名已存在");
        SysUser u = SysUser.builder()
                .username(username)
                .password(new BCryptPasswordEncoder().encode(password))
                .realName(realName).mainRoleCode(mainRoleCode)
                .orgId(orgId == null ? 1L : orgId).status(1).creator(operatorId).build();
        userMapper.insert(u);
        return u.getId();
    }

    /** 锁定/解锁（PRD 12.2 连续失败锁定策略的管理端入口）；同步会员档案状态 */
    @Transactional
    public void changeStatus(long operatorId, long userId, int status) {
        SysUser u = userMapper.selectById(userId);
        if (u == null) throw new BizException(BizCode.NOT_FOUND, "用户不存在");
        u.setStatus(status);
        u.setUpdater(operatorId);
        userMapper.updateById(u);
        permissionService.evict(userId);

        // 账号与会员档案联动：锁定 → 会员停用，解锁 → 会员恢复在册
        Member m = memberMapper.selectOne(new LambdaQueryWrapper<Member>()
                .eq(Member::getUserId, userId)
                .eq(Member::getIsDeleted, 0));
        if (m != null) {
            Member upd = new Member();
            upd.setId(m.getId());
            upd.setStatus(status == 1 ? "ACTIVE" : "DISABLED");
            upd.setUpdater(operatorId);
            memberMapper.updateById(upd);
        }
    }

    /** 重置密码（管理员兜底通道） */
    @Transactional
    public void resetPassword(long operatorId, long userId, String newPassword) {
        if (newPassword == null || newPassword.length() < 8)
            throw new BizException(BizCode.PARAM_ERROR, "密码不得少于 8 位");
        SysUser u = userMapper.selectById(userId);
        if (u == null) throw new BizException(BizCode.NOT_FOUND, "用户不存在");
        u.setPassword(new BCryptPasswordEncoder().encode(newPassword));
        u.setUpdater(operatorId);
        userMapper.updateById(u);
    }
}
