package com.campus.module.agent;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.campus.common.BizCode;
import com.campus.common.BizException;
import com.campus.module.material.RawMaterial;
import com.campus.module.material.RawMaterialMapper;
import com.campus.module.textbook.Textbook;
import com.campus.module.textbook.TextbookMapper;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * 创作中心（PRD 7 智能体创作教材）：
 * 运营用户选择已过审素材 → 智能体引擎生成教材创作建议（标题/简介/六维分类/难度/角色适配/章节大纲）
 * → WAIT_CONFIRM → 人工编辑确认 → 一键创建教材草稿（textbook + 关联表 + 章节骨架）→ CONFIRMED。
 *
 * 创作引擎当前为内置规则版（关键词 → 六维/难度/章节模板）；
 * 预留 LLM 升级点：replace 引擎实现或经 campus-agent 异步回调 acceptResult 即可，流程不变。
 */
@Service
public class CreationService {

    private static final Set<String> VALID_ATTRS = Set.of("dao", "fa", "shu", "qi", "shi", "xin");
    private static final Set<String> VALID_ROLES = Set.of("coach", "teacher", "talent", "traffic", "decision");

    private final AgentTaskService agentTaskService;
    private final ProcessTaskMapper taskMapper;
    private final RawMaterialMapper materialMapper;
    private final TextbookMapper textbookMapper;

    public CreationService(AgentTaskService agentTaskService, ProcessTaskMapper taskMapper,
                           RawMaterialMapper materialMapper, TextbookMapper textbookMapper) {
        this.agentTaskService = agentTaskService;
        this.taskMapper = taskMapper;
        this.materialMapper = materialMapper;
        this.textbookMapper = textbookMapper;
    }

    // ---------------- 触发创作 ----------------

    /**
     * 触发智能体创作：创建 compose 任务并同步执行内置引擎。
     * @return taskId（状态已为 WAIT_CONFIRM，含创作建议 JSON）
     */
    @Transactional
    public long compose(long operatorId, long materialId) {
        RawMaterial m = materialMapper.selectById(materialId);
        if (m == null) throw new BizException(BizCode.PARAM_ERROR, "素材不存在");
        if (!"PASSED".equals(m.getAuditStatus()))
            throw new BizException(BizCode.PARAM_ERROR, "仅审核通过的素材可以创作教材");

        // 幂等：该素材已有教材（含历史创作）则拒绝重复创作
        Long dup = textbookMapper.selectCount(new LambdaQueryWrapper<Textbook>()
                .eq(Textbook::getSourceMaterialId, materialId));
        if (dup > 0) throw new BizException(BizCode.PARAM_ERROR, "该素材已生成过教材，请到教材库编辑");

        long taskId = agentTaskService.create(operatorId, materialId, "compose");
        // 同步执行内置创作引擎（替代异步 agent 回调，保证演示链路稳定；LLM 版经 MQ 异步回调 acceptResult）
        String resultJson = engineCompose(m);
        agentTaskService.acceptInternal(taskId, resultJson);
        return taskId;
    }

    // ---------------- 确认/驳回 ----------------

    /** 人工确认：按（可能被编辑过的）建议创建教材草稿 + 章节骨架 */
    @Transactional
    public long confirm(long operatorId, long taskId, Suggestion sug) {
        ProcessTask t = agentTaskService.confirm(operatorId, taskId); // 状态机校验并置 CONFIRMED
        if (!"compose".equals(t.getTaskType()))
            throw new BizException(BizCode.PARAM_ERROR, "该任务不是教材创作任务");

        // 幂等：建议中已带 textbookId 说明已创建过
        if (sug.getTextbookId() != null && sug.getTextbookId() > 0) return sug.getTextbookId();

        RawMaterial m = materialMapper.selectById(t.getMaterialId());
        Textbook tb = Textbook.builder()
                .title(sug.getTitle())
                .description(sug.getDescription())
                .contentType(m != null ? m.getFileType() : "doc")
                .difficulty(VALID_DIFF(sug.getDifficulty()))
                .viewPermission("role")
                .fileUrl(m != null ? m.getFileUrl() : null)
                .duration(sug.getDuration())
                .sourceMaterialId(t.getMaterialId())
                .sourceLoc(null)
                .mainAttr(VALID_ATTR(sug.getMainAttr()))
                .orgId(1L).creator(operatorId).isDeleted(0).status(0)
                .build();
        textbookMapper.insert(tb);

        if (sug.getRoles() != null) {
            for (String r : sug.getRoles()) {
                if (VALID_ROLES.contains(r)) textbookMapper.insertRole(tb.getId(), r);
            }
        }
        textbookMapper.insertAttr(tb.getId(), tb.getMainAttr(), 0);
        if (sug.getAuxAttrs() != null) {
            for (String a : sug.getAuxAttrs()) {
                if (VALID_ATTRS.contains(a) && !a.equals(tb.getMainAttr()))
                    textbookMapper.insertAttr(tb.getId(), a, 1);
            }
        }
        if (sug.getChapters() != null) {
            int no = 1;
            for (Chapter c : sug.getChapters()) {
                if (c.getTitle() == null || c.getTitle().isBlank()) continue;
                textbookMapper.insertChapter(tb.getId(), c.getTitle().trim(), no++, c.getDuration());
            }
        }
        // 回写建议，记录教材 ID 便于追溯
        sug.setTextbookId(tb.getId());
        t.setResultJson(Json.toJson(sug));
        taskMapper.updateById(t);
        return tb.getId();
    }

    /** 驳回创作建议 */
    @Transactional
    public void reject(long operatorId, long taskId) {
        agentTaskService.reject(operatorId, taskId);
    }

    // ---------------- 查询 ----------------

    /** 创作任务列表（带素材标题） */
    public List<Map<String, Object>> listTasks(long operatorId) {
        List<ProcessTask> tasks = taskMapper.selectList(new LambdaQueryWrapper<ProcessTask>()
                .eq(ProcessTask::getTaskType, "compose")
                .orderByDesc(ProcessTask::getId)
                .last("LIMIT 50"));
        List<Map<String, Object>> out = new ArrayList<>();
        for (ProcessTask t : tasks) {
            Map<String, Object> row = new LinkedHashMap<>();
            row.put("id", t.getId());
            row.put("materialId", t.getMaterialId());
            row.put("status", t.getStatus());
            RawMaterial m = materialMapper.selectById(t.getMaterialId());
            row.put("materialTitle", m == null ? "(素材已删除)" : m.getTitle());
            row.put("fileType", m == null ? null : m.getFileType());
            row.put("result", t.getResultJson() == null ? null : Json.parse(t.getResultJson()));
            out.add(row);
        }
        return out;
    }

    // ---------------- 内置创作引擎（规则版） ----------------

    /** 关键词 → 六维属性映射表（道法术器势心） */
    private static final Map<String, String[]> ATTR_KEYWORDS = Map.of(
            "dao", new String[]{"方法论", "底层逻辑", "思维", "认知", "哲学", "商业模式", "画布", "战略"},
            "fa", new String[]{"方法", "体系", "制度", "股权", "激励", "流程", "标准", "法"},
            "shu", new String[]{"技巧", "实操", "话术", "路演", "表", "财务", "报表", "入门", "技能"},
            "qi", new String[]{"工具", "AI", "软件", "平台", "模板", "系统", "应用", "器"},
            "shi", new String[]{"趋势", "增长", "市场", "用户", "风口", "行业", "竞争", "势"},
            "xin", new String[]{"心力", "心态", "情绪", "压力", "领导力", "团队", "沟通", "心"}
    );

    private String engineCompose(RawMaterial m) {
        String title = m.getTitle() == null ? "" : m.getTitle();
        String text = title + " " + (m.getRemark() == null ? "" : m.getRemark());

        // 1) 六维主属性：关键词计分
        String mainAttr = "shi";
        int best = 0;
        for (var e : ATTR_KEYWORDS.entrySet()) {
            int score = 0;
            for (String kw : e.getValue()) {
                if (text.contains(kw)) score++;
            }
            if (score > best) { best = score; mainAttr = e.getKey(); }
        }
        // 辅助属性：得分次高的 1-2 个
        List<String> aux = new ArrayList<>();
        final String chosen = mainAttr;
        ATTR_KEYWORDS.entrySet().stream()
                .filter(e -> !e.getKey().equals(chosen))
                .sorted((a, b) -> scoreOf(b.getValue(), text) - scoreOf(a.getValue(), text))
                .limit(2).forEach(e -> { if (scoreOf(e.getValue(), text) > 0) aux.add(e.getKey()); });

        // 2) 难度推断
        String difficulty = text.contains("入门") || text.contains("快速") || text.contains("基础") ? "primary"
                : text.contains("高阶") || text.contains("深入") || text.contains("实务") ? "high" : "middle";

        // 3) 适配角色推断
        List<String> roles = new ArrayList<>();
        if (text.contains("路演") || text.contains("BP") || text.contains("商业计划") || text.contains("画布")) { roles.add("coach"); roles.add("talent"); }
        if (text.contains("财务") || text.contains("报表") || text.contains("股权")) roles.add("decision");
        if (text.contains("增长") || text.contains("用户") || text.contains("直播") || text.contains("流量")) roles.add("traffic");
        if (text.contains("团队") || text.contains("招聘") || text.contains("面试")) roles.add("coach");
        if (roles.isEmpty()) { roles.add("coach"); roles.add("talent"); }

        // 4) 章节大纲（按内容类型给模板）
        boolean isVideo = "video".equals(m.getFileType()) || "audio".equals(m.getFileType());
        List<Map<String, Object>> chapters = new ArrayList<>();
        String[] outline = isVideo
                ? new String[]{"课程导入与本节目标", "核心概念讲解", "案例拆解与演示", "常见误区与避坑", "课后练习与小结"}
                : new String[]{"为什么要学（背景与价值）", "核心框架总览", "分步拆解与要点", "真实案例复盘", "实践清单与工具包"};
        int no = 1;
        for (String c : outline) {
            Map<String, Object> ch = new LinkedHashMap<>();
            ch.put("title", "第" + no + "章 " + c);
            ch.put("duration", 15 + (no % 3) * 5);
            no++;
            chapters.add(ch);
        }

        // 5) 组装建议
        Map<String, Object> sug = new LinkedHashMap<>();
        sug.put("title", engineTitle(title));
        sug.put("description", engineDescription(title, text, mainAttr));
        sug.put("mainAttr", mainAttr);
        sug.put("auxAttrs", aux);
        sug.put("difficulty", difficulty);
        sug.put("roles", roles);
        sug.put("duration", isVideo ? 45 : 30);
        sug.put("chapters", chapters);
        sug.put("engine", "rule-v1");
        sug.put("sourceMaterialId", m.getId());
        return Json.toJson(sug);
    }

    private int scoreOf(String[] kws, String text) {
        int s = 0;
        for (String k : kws) if (text.contains(k)) s++;
        return s;
    }

    /** 标题规整：去扩展名/序号，加「实战」后缀风格 */
    private String engineTitle(String raw) {
        String t = raw.replaceAll("\\.(pdf|docx?|pptx?|mp4|m4a|xlsx|zip)$", "").trim();
        if (t.length() > 40) t = t.substring(0, 40);
        return t;
    }

    private String engineDescription(String title, String text, String mainAttr) {
        String dim = switch (mainAttr) {
            case "dao" -> "商业底层逻辑（道）";
            case "fa" -> "方法与制度体系（法）";
            case "shu" -> "实操技巧（术）";
            case "qi" -> "工具与应用（器）";
            case "shi" -> "趋势与增长（势）";
            default -> "心力与团队（心）";
        };
        String remark = text.length() > 90 ? text.substring(0, 90) : text;
        return "由素材《" + title + "》智能创作。本教材聚焦" + dim + "，" +
               "适合创业者系统学习。素材备注：" + remark;
    }

    private String VALID_ATTR(String a) { return VALID_ATTRS.contains(a) ? a : "shi"; }
    private String VALID_DIFF(String d) { return Set.of("primary", "middle", "high").contains(d) ? d : "middle"; }

    // ---------------- DTO ----------------

    @lombok.Data
    public static class Suggestion {
        public String title;
        public String description;
        public String mainAttr;
        public List<String> auxAttrs;
        public String difficulty;
        public List<String> roles;
        public Integer duration;
        public List<Chapter> chapters;
        public String engine;
        public Long sourceMaterialId;
        public Long textbookId; // 确认后回写
    }

    @lombok.Data
    public static class Chapter {
        public String title;
        public Integer duration;
    }

    /** 轻量 JSON 工具（避免引入额外依赖，走 Jackson ObjectMapper） */
    public static class Json {
        private static final com.fasterxml.jackson.databind.ObjectMapper M =
                new com.fasterxml.jackson.databind.ObjectMapper();
        static String toJson(Object o) {
            try { return M.writeValueAsString(o); } catch (Exception e) { return "{}"; }
        }
        static <T> T parse(String s, Class<T> c) {
            try { return M.readValue(s, c); } catch (Exception e) { return null; }
        }
        static Map<String, Object> parse(String s) {
            try { return M.readValue(s, new com.fasterxml.jackson.core.type.TypeReference<Map<String, Object>>() {}); }
            catch (Exception e) { return null; }
        }
    }
}
