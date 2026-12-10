package com.campus.module.textbook;

import com.campus.common.BizCode;
import com.campus.common.BizException;
import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import org.springframework.amqp.rabbit.core.RabbitTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import java.util.Set;

/**
 * 教材库服务（PRD 4/6）：审核通过的原始素材 → 教材草稿 → 编辑六维分类(道法术器势心)与适配角色 → 上线。
 * 六维枚举: dao/fa/shu/qi/shi/xin（main_attr 唯一，attr 可多值辅助标签）。
 */
@Service
public class TextbookService {

    public static final Set<String> ATTRS = Set.of("dao", "fa", "shu", "qi", "shi", "xin");
    public static final Set<String> ROLES = Set.of("coach", "teacher", "talent", "traffic", "decision");

    private final TextbookMapper textbookMapper;
    private final RabbitTemplate mq;
    private final com.campus.module.auth.PermissionService permissionService;

    public TextbookService(TextbookMapper m, RabbitTemplate mq,
                           com.campus.module.auth.PermissionService permissionService) {
        this.textbookMapper = m; this.mq = mq; this.permissionService = permissionService;
    }

    /** 审核通过后自动生成教材草稿（下架态），等待教研编辑分类后上线 */
    @Transactional
    public long createDraftFromMaterial(long materialId, String title, String contentType,
                                        String fileUrl, long creator) {
        // 幂等：同源素材已有教材则跳过
        Long dup = textbookMapper.selectCount(new LambdaQueryWrapper<Textbook>()
                .eq(Textbook::getSourceMaterialId, materialId));
        if (dup > 0) return -1;
        Textbook tb = Textbook.builder()
                .title(title).contentType(contentType).fileUrl(fileUrl)
                .difficulty("middle").viewPermission("role")
                .sourceMaterialId(materialId).mainAttr("shi") // 默认主属性"势"，待教研修正
                .orgId(1L).creator(creator).isDeleted(0).status(0).build();
        textbookMapper.insert(tb);
        return tb.getId();
    }

    /** 编辑教材：标题/难度/六维分类/适配角色（全量替换关联表） */
    @Transactional
    public void edit(long operatorId, long tbId, Textbook patch,
                     java.util.List<String> roles, java.util.List<String> auxAttrs) {
        Textbook tb = require(tbId);
        if (patch.getTitle() != null) tb.setTitle(patch.getTitle());
        if (patch.getDescription() != null) tb.setDescription(patch.getDescription());
        if (patch.getDifficulty() != null) tb.setDifficulty(patch.getDifficulty());
        if (patch.getViewPermission() != null) tb.setViewPermission(patch.getViewPermission());
        if (patch.getAccessPassword() != null) tb.setAccessPassword(patch.getAccessPassword());
        if (patch.getDuration() != null) tb.setDuration(patch.getDuration());
        if (patch.getMainAttr() != null) {
            requireAttr(patch.getMainAttr());
            tb.setMainAttr(patch.getMainAttr());
        }
        tb.setUpdater(operatorId);
        textbookMapper.updateById(tb);
        if (roles != null) {
            roles.forEach(this::requireRole);
            textbookMapper.clearRoles(tbId);
            roles.forEach(r -> textbookMapper.insertRole(tbId, r));
        }
        if (auxAttrs != null) {
            auxAttrs.forEach(this::requireAttr);
            textbookMapper.clearAttrs(tbId);
            textbookMapper.insertAttr(tbId, tb.getMainAttr(), 0); // 主属性落 attr 首位
            auxAttrs.forEach(a -> textbookMapper.insertAttr(tbId, a, 1));
        }
    }

    /** 上线（发布）：必须已设置主属性与至少一个适配角色（PRD 6 分类完备性） */
    @Transactional
    public void publish(long operatorId, long tbId) {
        Textbook tb = require(tbId);
        if (textbookMapper.selectRoles(tbId).isEmpty())
            throw new BizException(BizCode.ILLEGAL_STATE, "发布前必须设置适配角色");
        tb.setStatus(1);
        tb.setUpdater(operatorId);
        textbookMapper.updateById(tb);
        mq.convertAndSend("campus.topic", "textbook.published", tbId); // 通知学员端/精准推送
    }

    /** 下架 */
    @Transactional
    public void offline(long operatorId, long tbId) {
        Textbook tb = require(tbId);
        tb.setStatus(0);
        tb.setUpdater(operatorId);
        textbookMapper.updateById(tb);
    }

    public Page<Textbook> page(long page, long size, String mainAttr, String roleCode,
                               String difficulty, Integer status) {
        Page<Textbook> result = textbookMapper.selectPage(new Page<>(page, size),
                new LambdaQueryWrapper<Textbook>()
                        .eq(status != null, Textbook::getStatus, status)
                        .eq(mainAttr != null && !mainAttr.isBlank(), Textbook::getMainAttr, mainAttr)
                        .eq(difficulty != null && !difficulty.isBlank(), Textbook::getDifficulty, difficulty)
                        .orderByDesc(Textbook::getId));
        // 角色过滤（多值关联）：无匹配角色的教材剔除
        if (roleCode != null && !roleCode.isBlank()) {
            result.getRecords().removeIf(tb ->
                    !textbookMapper.selectRoles(tb.getId()).contains(roleCode));
        }
        return result;
    }

    public java.util.Map<String, Object> detail(long tbId) {
        Textbook tb = require(tbId);
        return java.util.Map.of(
                "textbook", tb,
                "roles", textbookMapper.selectRoles(tbId),
                "attrs", textbookMapper.selectAttrs(tbId));
    }

    // ---------------- 备课中心（教练/讲师备课视角） ----------------

    /** 备课台：我的教材（含草稿）+ 来源素材 + 章节，可按上线状态过滤 */
    public java.util.Map<String, Object> workbench(long userId, boolean mineOnly, Integer status,
                                                  long page, long size) {
        Long creator = mineOnly ? userId : null;
        long offset = Math.max(0, (page - 1) * size);
        java.util.List<java.util.Map<String, Object>> records =
                textbookMapper.selectWorkbench(creator, status, offset, size);
        for (java.util.Map<String, Object> r : records) {
            long id = ((Number) r.get("id")).longValue();
            r.put("roles", textbookMapper.selectRoles(id));
            r.put("attrs", textbookMapper.selectAttrs(id));
            r.put("chapterCount", textbookMapper.selectChapters(id).size());
        }
        return java.util.Map.of(
                "records", records,
                "total", textbookMapper.countWorkbench(creator, status),
                "draftCount", textbookMapper.countWorkbench(creator, 0),
                "onlineCount", textbookMapper.countWorkbench(creator, 1));
    }

    /** 备课详情：教材 + 角色 + 属性 + 章节明细 */
    public java.util.Map<String, Object> outline(long tbId) {
        Textbook tb = require(tbId);
        java.util.Map<String, Object> data = new java.util.LinkedHashMap<>();
        data.put("textbook", tb);
        data.put("roles", textbookMapper.selectRoles(tbId));
        data.put("attrs", textbookMapper.selectAttrs(tbId));
        data.put("chapters", textbookMapper.selectChapters(tbId));
        return data;
    }

    /**
     * 备课保存：教材元信息 + 适配角色 + 辅助属性 + 章节大纲一次性保存。
     * 权限：教材创建人本人，或具备 textbook:publish（教研/管理员）。
     */
    @Transactional
    public void saveLesson(long operatorId, long tbId, Textbook patch,
                           java.util.List<String> roles, java.util.List<String> auxAttrs,
                           java.util.List<java.util.Map<String, Object>> chapters) {
        Textbook tb = require(tbId);
        boolean canPublish = permissionService.hasPerm(operatorId, "textbook:publish");
        if (!canPublish && !java.util.Objects.equals(tb.getCreator(), operatorId)) {
            throw new BizException(BizCode.FORBIDDEN, "只能编辑自己备课的教材");
        }
        edit(operatorId, tbId, patch, roles, auxAttrs);

        if (chapters != null) {
            textbookMapper.clearChapters(tbId);
            int no = 1;
            for (java.util.Map<String, Object> c : chapters) {
                Object title = c.get("title");
                if (title == null || String.valueOf(title).isBlank()) continue;
                Object dur = c.get("duration");
                Integer duration = dur == null || String.valueOf(dur).isBlank()
                        ? null : Integer.valueOf(String.valueOf(dur).split("\\.")[0]);
                textbookMapper.insertChapter(tbId, String.valueOf(title).trim(), no++, duration);
            }
        }
    }

    private Textbook require(long id) {
        Textbook tb = textbookMapper.selectById(id);
        if (tb == null || tb.getIsDeleted() == 1) throw new BizException(BizCode.NOT_FOUND, "教材不存在");
        return tb;
    }

    private void requireAttr(String attr) {
        if (!ATTRS.contains(attr)) throw new BizException(BizCode.PARAM_ERROR, "非法属性: " + attr);
    }

    private void requireRole(String role) {
        if (!ROLES.contains(role)) throw new BizException(BizCode.PARAM_ERROR, "非法角色: " + role);
    }
}
