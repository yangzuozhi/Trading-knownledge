package com.campus.module.member;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableField;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.time.LocalDateTime;

/**
 * 会员扩展字段定义（系统设置 → 会员字段管理）：支持增删改查、启停、排序。
 * 类型：text / textarea / select / number / date / image。
 */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
@TableName("member_field_def")
public class MemberFieldDef {
    @TableId(type = IdType.AUTO)
    private Long id;
    /** 字段键（唯一），存取值用 */
    private String fieldKey;
    private String fieldName;
    private String fieldType;
    /** select 类型的选项，逗号分隔 */
    private String options;
    private String placeholder;
    private Integer required;
    /** 是否出现在注册表单 */
    private Integer showRegister;
    private Integer enabled;
    private Integer sortNo;
    /** 内置字段不可删，可停用 */
    @TableField("`system`")
    private Integer system;
    private String remark;
    private LocalDateTime createTime;
    private LocalDateTime updateTime;
}
