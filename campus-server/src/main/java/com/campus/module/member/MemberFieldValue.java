package com.campus.module.member;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.time.LocalDateTime;

/** 会员扩展字段值：member 动态档案 */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
@TableName("member_field_value")
public class MemberFieldValue {
    @TableId(type = IdType.AUTO)
    private Long id;
    private Long memberId;
    private Long fieldId;
    private String fieldKey;
    private String value;
    private LocalDateTime updateTime;
}
