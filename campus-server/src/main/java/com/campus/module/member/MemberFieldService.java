package com.campus.module.member;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.campus.common.BizCode;
import com.campus.common.BizException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.*;
import java.util.stream.Collectors;

/**
 * 会员字段管理（系统设置）：字段定义的增删改查 + 会员扩展档案值的读写。
 * 字段类型：text / textarea / select / number / date / image。
 */
@Service
public class MemberFieldService {

    public static final Set<String> TYPES = Set.of("text", "textarea", "select", "number", "date", "image");
    public static final Set<String> TYPE_NAMES = Set.of(); // 占位，前端维护类型文案

    private final MemberFieldDefMapper defMapper;
    private final MemberFieldValueMapper valueMapper;
    private final MemberMapper memberMapper;

    public MemberFieldService(MemberFieldDefMapper d, MemberFieldValueMapper v, MemberMapper m) {
        this.defMapper = d; this.valueMapper = v; this.memberMapper = m;
    }

    // ---------------- 字段定义 CRUD ----------------

    public List<MemberFieldDef> listAll() {
        return defMapper.selectList(new LambdaQueryWrapper<MemberFieldDef>()
                .orderByAsc(MemberFieldDef::getSortNo).orderByAsc(MemberFieldDef::getId));
    }

    /** 启用中的字段（会员表单 / 注册页渲染用），可选只看注册可见项 */
    public List<MemberFieldDef> listEnabled(boolean registerOnly) {
        return listAll().stream()
                .filter(f -> f.getEnabled() != null && f.getEnabled() == 1)
                .filter(f -> !registerOnly || (f.getShowRegister() != null && f.getShowRegister() == 1))
                .toList();
    }

    @Transactional
    public MemberFieldDef create(Map<String, Object> body) {
        String key = str(body.get("fieldKey"));
        String name = str(body.get("fieldName"));
        String type = str(body.get("fieldType"));
        if (key == null || key.isBlank()) throw new BizException(BizCode.PARAM_ERROR, "字段键不能为空");
        if (!key.matches("[a-z][a-z0-9_]{1,31}"))
            throw new BizException(BizCode.PARAM_ERROR, "字段键需为小写字母开头的 2-32 位字母数字下划线");
        if (name == null || name.isBlank()) throw new BizException(BizCode.PARAM_ERROR, "字段名不能为空");
        if (type == null || !TYPES.contains(type)) throw new BizException(BizCode.PARAM_ERROR, "字段类型非法");
        Long dup = defMapper.selectCount(new LambdaQueryWrapper<MemberFieldDef>().eq(MemberFieldDef::getFieldKey, key));
        if (dup > 0) throw new BizException(BizCode.PARAM_ERROR, "字段键已存在：" + key);
        if ("select".equals(type) && isBlank(str(body.get("options"))))
            throw new BizException(BizCode.PARAM_ERROR, "下拉字段必须提供选项（逗号分隔）");

        MemberFieldDef def = MemberFieldDef.builder()
                .fieldKey(key).fieldName(name).fieldType(type)
                .options(str(body.get("options"))).placeholder(str(body.get("placeholder")))
                .required(intOf(body.get("required"), 0))
                .showRegister(intOf(body.get("showRegister"), 1))
                .enabled(intOf(body.get("enabled"), 1))
                .sortNo(intOf(body.get("sortNo"), nextSort()))
                .system(0).remark(str(body.get("remark")))
                .build();
        defMapper.insert(def);
        return def;
    }

    @Transactional
    public void update(long id, Map<String, Object> body) {
        MemberFieldDef def = require(id);
        if (body.containsKey("fieldName")) def.setFieldName(str(body.get("fieldName")));
        if (body.containsKey("fieldType")) {
            String type = str(body.get("fieldType"));
            if (!TYPES.contains(type)) throw new BizException(BizCode.PARAM_ERROR, "字段类型非法");
            def.setFieldType(type);
        }
        if (body.containsKey("options")) def.setOptions(str(body.get("options")));
        if (body.containsKey("placeholder")) def.setPlaceholder(str(body.get("placeholder")));
        if (body.containsKey("required")) def.setRequired(intOf(body.get("required"), def.getRequired()));
        if (body.containsKey("showRegister")) def.setShowRegister(intOf(body.get("showRegister"), def.getShowRegister()));
        if (body.containsKey("enabled")) def.setEnabled(intOf(body.get("enabled"), def.getEnabled()));
        if (body.containsKey("sortNo")) def.setSortNo(intOf(body.get("sortNo"), def.getSortNo()));
        if (body.containsKey("remark")) def.setRemark(str(body.get("remark")));
        if ("select".equals(def.getFieldType()) && isBlank(def.getOptions()))
            throw new BizException(BizCode.PARAM_ERROR, "下拉字段必须提供选项（逗号分隔）");
        defMapper.updateById(def);
    }

    @Transactional
    public void delete(long id) {
        MemberFieldDef def = require(id);
        if (def.getSystem() != null && def.getSystem() == 1)
            throw new BizException(BizCode.ILLEGAL_STATE, "内置字段不可删除，可停用");
        // 同步清理已填的值
        valueMapper.delete(new LambdaQueryWrapper<MemberFieldValue>().eq(MemberFieldValue::getFieldId, id));
        defMapper.deleteById(id);
    }

    // ---------------- 会员扩展档案值 ----------------

    /** 某会员的全部扩展字段值：[{ fieldId, fieldKey, fieldName, fieldType, options, value }] */
    public List<Map<String, Object>> valuesOf(long memberId) {
        Map<Long, MemberFieldDef> defs = listAll().stream()
                .collect(Collectors.toMap(MemberFieldDef::getId, f -> f));
        Map<Long, MemberFieldValue> values = valueMapper.selectList(
                        new LambdaQueryWrapper<MemberFieldValue>().eq(MemberFieldValue::getMemberId, memberId))
                .stream().collect(Collectors.toMap(MemberFieldValue::getFieldId, v -> v));
        List<Map<String, Object>> res = new ArrayList<>();
        for (MemberFieldDef def : listAll()) {
            // 已停用的字段（如已并入会员核心档案的内置字段）不再返回，避免重复展示
            if (def.getEnabled() != null && def.getEnabled() == 0) continue;
            MemberFieldValue v = values.get(def.getId());
            Map<String, Object> o = new LinkedHashMap<>();
            o.put("fieldId", def.getId());
            o.put("fieldKey", def.getFieldKey());
            o.put("fieldName", def.getFieldName());
            o.put("fieldType", def.getFieldType());
            o.put("options", def.getOptions());
            o.put("placeholder", def.getPlaceholder());
            o.put("required", def.getRequired());
            o.put("value", v == null ? null : v.getValue());
            res.add(o);
        }
        return res;
    }

    /** 保存某会员的扩展字段值（键值对全量提交） */
    @Transactional
    public int saveValues(long memberId, Map<String, String> values) {
        Member m = memberMapper.selectById(memberId);
        if (m == null || (m.getIsDeleted() != null && m.getIsDeleted() == 1))
            throw new BizException(BizCode.NOT_FOUND, "会员不存在");
        Map<Long, MemberFieldDef> defs = listAll().stream()
                .collect(Collectors.toMap(MemberFieldDef::getId, f -> f));
        int saved = 0;
        for (Map.Entry<String, String> e : values.entrySet()) {
            MemberFieldDef def = null;
            for (MemberFieldDef d : defs.values()) if (d.getFieldKey().equals(e.getKey())) { def = d; break; }
            if (def == null) continue; // 字段已删除则忽略
            String val = e.getValue();
            if (def.getRequired() != null && def.getRequired() == 1 && (val == null || val.isBlank()))
                throw new BizException(BizCode.PARAM_ERROR, def.getFieldName() + " 为必填项");
            MemberFieldValue existing = valueMapper.selectOne(new LambdaQueryWrapper<MemberFieldValue>()
                    .eq(MemberFieldValue::getMemberId, memberId)
                    .eq(MemberFieldValue::getFieldId, def.getId()));
            if (existing == null) {
                if (val == null || val.isBlank()) continue;
                valueMapper.insert(MemberFieldValue.builder()
                        .memberId(memberId).fieldId(def.getId()).fieldKey(def.getFieldKey())
                        .value(val).build());
            } else {
                existing.setValue(val);
                valueMapper.updateById(existing);
            }
            saved++;
        }
        return saved;
    }

    private MemberFieldDef require(long id) {
        MemberFieldDef def = defMapper.selectById(id);
        if (def == null) throw new BizException(BizCode.NOT_FOUND, "字段不存在");
        return def;
    }

    private int nextSort() {
        return listAll().stream().mapToInt(f -> f.getSortNo() == null ? 0 : f.getSortNo()).max().orElse(0) + 10;
    }

    private int intOf(Object o, int dft) {
        if (o == null) return dft;
        if (o instanceof Boolean b) return b ? 1 : 0;
        if (o instanceof Number n) return n.intValue();
        try { return Integer.parseInt(o.toString()); } catch (Exception e) { return dft; }
    }

    private boolean isBlank(String s) { return s == null || s.isBlank(); }

    private String str(Object o) { return o == null ? null : o.toString(); }
}
