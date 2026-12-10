package com.campus.module.member;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.time.LocalDate;

/**
 * 会员：五个团（教练/讲师/人才/流量/决策）的人员统一档案，与 sys_user 账号 1:1 关联。
 */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
@TableName("member")
public class Member {
    @TableId(type = IdType.AUTO)
    private Long id;
    /** 会员编号 MBR-YYYY-NNNN */
    private String memberNo;
    /** 关联账号 */
    private Long userId;
    /** 所属团 coach/teacher/talent/traffic/decision */
    private String teamCode;
    private String realName;
    private String phone;
    private String email;
    private String company;
    private String position;
    private String city;
    /** 会员等级 normal/senior/partner */
    private String level;
    private Integer points;
    /** ACTIVE/DISABLED/PENDING */
    private String status;
    /** 来源 ADMIN/SELF */
    private String source;
    private LocalDate joinDate;
    private String remark;

    // ---------------- 会员中心档案（主页 / 简介 / 详情） ----------------
    /** 头像 URL */
    private String avatar;
    /** 形象照 / 项目图 */
    private String photo;
    /** 昵称/花名 */
    private String nickname;
    /** 性别 unknown/male/female */
    private String gender;
    private LocalDate birthday;
    /** 从业年限 */
    private Integer workYears;
    /** 对外头衔，如 商业模式教练·连续创业者 */
    private String title;
    /** 所属行业 */
    private String industry;
    /** 创业阶段 idea/seed/pre_a/series_a/growth/mature */
    private String startupStage;
    /** 公司/项目简介 */
    private String companyIntro;
    /** 毕业院校 */
    private String school;
    /** 一句话介绍（名片标语） */
    private String headline;
    /** 个人详细介绍 */
    private String intro;
    /** 擅长领域，逗号分隔 */
    private String expertise;
    /** 可提供的资源 */
    private String offer;
    /** 需要的资源/诉求 */
    private String need;
    /** 个人标签，逗号分隔 */
    private String tags;
    /** 微信 */
    private String wechat;
    /** 个人主页/公众号 */
    private String website;
    /** 名片访问量 */
    private Integer viewCount;
    /** 是否推荐到会员主页 */
    private Integer featured;

    private Long creator;
    private Long updater;
    private Integer isDeleted;
}
