package com.campus.module.member;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.time.LocalDateTime;

/**
 * 入会申请：用户自主注册后提交，管理员审核通过后自动建账号 + 会员档案。
 */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
@TableName("member_apply")
public class MemberApply {
    @TableId(type = IdType.AUTO)
    private Long id;
    private Long userId;
    private String username;
    private String realName;
    private String phone;
    private String email;
    private String teamCode;
    private String company;
    private String position;
    private String city;
    private String reason;
    /** PENDING/APPROVED/REJECTED */
    private String status;
    private Long auditBy;
    private LocalDateTime auditTime;
    private String auditNote;
    private Long memberId;
}
