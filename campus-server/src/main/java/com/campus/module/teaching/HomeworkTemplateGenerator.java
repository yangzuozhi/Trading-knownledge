package com.campus.module.teaching;

import com.campus.module.ai.LlmClient;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.ArrayNode;
import com.fasterxml.jackson.databind.node.ObjectNode;
import org.springframework.stereotype.Component;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;

/**
 * 作业题目生成器：**大模型优先 + 模板兜底**。
 *
 * <p>大模型通道：把教材名、章节名、六维主属性、教材简介交给模型，要求生成「概念理解 → 问题诊断 →
 * 案例迁移 → 落地实践」四段式题目，每题带 3 个参考要点（供批改使用）。输出结构校验失败或模型不可用时，
 * 自动回落到内置模板（结构与大模型一致），并标注引擎来源。</p>
 */
@Component
public class HomeworkTemplateGenerator {

    private final ObjectMapper json = new ObjectMapper();
    private final LlmClient llm;

    public HomeworkTemplateGenerator(LlmClient llm) {
        this.llm = llm;
    }

    /** 生成结果：engine = llm | rule */
    public record GenResult(ArrayNode questions, String engine, String note) {}

    private static final Map<String, List<String>> DIM_WORDS = Map.of(
            "dao", List.of("底层逻辑", "认知偏差", "决策原则"),
            "fa", List.of("规则流程", "边界条件", "检查清单"),
            "shu", List.of("操作步骤", "关键动作", "常见误区"),
            "qi", List.of("工具选型", "模板复用", "数据看板"),
            "shi", List.of("趋势判断", "增长杠杆", "时机窗口"),
            "xin", List.of("心态调节", "团队共识", "复盘习惯")
    );

    private static final String GEN_SYSTEM = """
            你是一位创业训练营的教研老师，负责为教材章节出课后作业。要求：
            1) 生成 4 道简答题，覆盖四个类型：概念理解、问题诊断、案例迁移、落地实践。
            2) 题干要具体、可作答，能结合学员自己的项目；避免「谈谈你的理解」这类空泛提问。
            3) 每题 25 分，并给出 3 个参考要点（refPoints），用于后续批改打分。
            4) 只输出一个 JSON 对象，不要 markdown 代码块，不要任何解释。
            输出结构：
            {"questions":[{"no":1,"type":"概念理解","stem":"题干","refPoints":["要点1","要点2","要点3"],"fullScore":25}]}
            """;

    /** 生成题目（默认走配置选择：大模型可用则用大模型） */
    public GenResult generate(String textbookTitle, String chapterTitle, String mainAttr, String intro, int count) {
        int want = count <= 0 ? 4 : Math.min(6, count);
        LlmClient.Config cfg = llm.config();
        if (cfg.usableForGenerator()) {
            try {
                GenResult r = generateByLlm(cfg, textbookTitle, chapterTitle, mainAttr, intro, want);
                if (r != null) return r;
                return new GenResult(generateByTemplate(textbookTitle, chapterTitle, mainAttr, count),
                        "rule", "模型返回格式异常，已用模板出题");
            } catch (Exception e) {
                return new GenResult(generateByTemplate(textbookTitle, chapterTitle, mainAttr, count),
                        "rule", "模型调用异常，已用模板出题");
            }
        }
        return new GenResult(generateByTemplate(textbookTitle, chapterTitle, mainAttr, count),
                "rule", cfg.enabled() ? "未配置可用模型，使用模板出题" : "大模型未启用，使用模板出题");
    }

    // ---------------- 大模型通道 ----------------

    private GenResult generateByLlm(LlmClient.Config cfg, String tb, String ch, String mainAttr,
                                    String intro, int want) throws Exception {
        String chClean = blank(ch) ? "本章" : ch.replaceFirst("^第\\d+章\\s*", "").trim();
        StringBuilder user = new StringBuilder();
        user.append("教材：《").append(blank(tb) ? "未命名教材" : tb).append("》\n");
        user.append("章节：").append(chClean).append("\n");
        user.append("六维主属性：").append(dimLabel(mainAttr)).append("\n");
        if (!blank(intro)) user.append("教材简介：").append(intro.length() > 500 ? intro.substring(0, 500) : intro).append("\n");
        user.append("请生成 ").append(want).append(" 道题，按上述 JSON 结构输出。");

        LlmClient.Result res = llm.chatJson(cfg, GEN_SYSTEM, user.toString(), 2500);
        if (!res.ok()) return null;

        JsonNode root;
        try {
            root = json.readTree(LlmClient.extractJson(res.content()));
        } catch (Exception e) {
            return null;
        }
        JsonNode arr = root == null ? null : root.path("questions");
        if (arr == null || !arr.isArray() || arr.isEmpty()) return null;

        ArrayNode out = json.createArrayNode();
        int no = 1;
        for (JsonNode q : arr) {
            String stem = q.path("stem").asText("").trim();
            if (stem.isEmpty()) continue;
            List<String> pts = new ArrayList<>();
            q.path("refPoints").forEach(p -> { if (!p.asText().isBlank()) pts.add(p.asText().trim()); });
            if (pts.size() < 2) continue;   // 要点太少会影响批改，丢弃该题

            ObjectNode o = out.addObject();
            o.put("no", no++);
            o.put("type", q.path("type").asText("简答"));
            o.put("stem", stem);
            ArrayNode pa = o.putArray("refPoints");
            pts.stream().limit(5).forEach(pa::add);
            o.put("fullScore", q.path("fullScore").asInt(pts.isEmpty() ? 25 : 25));
        }
        if (out.size() < Math.min(2, want)) return null;

        // 超出目标数量的裁剪
        while (out.size() > want) out.remove(out.size() - 1);
        return new GenResult(out, "llm", "由 " + cfg.model() + " 生成");
    }

    private String dimLabel(String mainAttr) {
        return switch (mainAttr == null ? "" : mainAttr) {
            case "dao" -> "道 · 底层逻辑与认知";
            case "fa" -> "法 · 规则流程与边界";
            case "shu" -> "术 · 操作步骤与动作";
            case "qi" -> "器 · 工具与模板";
            case "shi" -> "势 · 趋势与时机";
            case "xin" -> "心 · 心态与团队";
            default -> "通识";
        };
    }

    // ---------------- 模板通道 ----------------

    /** 模板生成：4 道题（25 分/题），返回题目 JSON 数组 */
    public ArrayNode generateByTemplate(String textbookTitle, String chapterTitle, String mainAttr, int count) {
        String tb = blank(textbookTitle) ? "本教材" : textbookTitle;
        // 去掉「第N章」前缀，题干读起来更自然
        String ch = blank(chapterTitle) ? "本章" : chapterTitle.replaceFirst("^第\\d+章\\s*", "").trim();
        List<String> dims = DIM_WORDS.getOrDefault(mainAttr == null ? "" : mainAttr, List.of("核心概念", "关键步骤", "落地方法"));

        ArrayNode arr = json.createArrayNode();
        arr.add(item(1, "概念理解",
                "请用自己的话说清「" + ch + "」要解决的核心问题，并说明它与「" + tb + "」整体框架的关系。",
                List.of("核心问题", "整体框架", "方向"), 25));
        arr.add(item(2, "问题诊断",
                "如果一名创业者忽略了「" + ch + "」里的方法，他的项目最可能出现哪三类问题？请分别说明原因。",
                List.of("原因", "后果", "三类问题"), 25));
        arr.add(item(3, "案例迁移",
                "结合你参与过的真实项目（或熟悉的企业），举一个可以应用「" + ch + "」的场景：说明当时的情况、你的具体做法、以及预期结果。",
                List.of("真实场景", "具体做法", "预期结果"), 25));
        arr.add(item(4, "落地实践",
                "基于「" + ch + "」，给出一份本周就能执行的落地清单（不少于 3 条），并标注每条优先级与完成标准。",
                List.of("落地清单", "优先级", "完成标准"), 25));

        if (count > 0 && count < arr.size()) {
            ArrayNode cut = json.createArrayNode();
            for (int i = 0; i < count; i++) cut.add(arr.get(i));
            return cut;
        }
        return arr;
    }

    private ObjectNode item(int no, String type, String stem, List<String> refPoints, int fullScore) {
        ObjectNode o = json.createObjectNode();
        o.put("no", no);
        o.put("type", type);
        o.put("stem", stem);
        ArrayNode pts = o.putArray("refPoints");
        refPoints.forEach(pts::add);
        o.put("fullScore", fullScore);
        return o;
    }

    private boolean blank(String s) {
        return s == null || s.isBlank();
    }
}
