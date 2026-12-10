package com.campus.module.teaching;

import com.campus.module.ai.LlmClient;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.ArrayNode;
import com.fasterxml.jackson.databind.node.ObjectNode;
import org.springframework.stereotype.Component;

import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;

/**
 * 作业智能批改引擎：**大模型优先 + 规则兜底**双引擎。
 *
 * <p>大模型通道：把题目（含参考要点与满分）与学员答案一起交给模型，要求按 JSON schema 输出逐题得分、
 * 命中/缺失要点、逐题评语与建议；服务器端再做一次分数与结构的强校验（越界裁剪、题号对齐），
 * 保证前端结构稳定。模型不可用、超时、返回非法 JSON 时自动降级到内置规则引擎，并标注降级原因。</p>
 *
 * <p>规则引擎通道（原实现）：参考要点覆盖（45%）+ 充分度（30%）+ 结构（15%）+ 证据（10%），
 * 结论可追溯到「要点命中」，便于教师复核校准。</p>
 */
@Component
public class HomeworkAiGrader {

    private final ObjectMapper json = new ObjectMapper();
    private final LlmClient llm;

    public HomeworkAiGrader(LlmClient llm) {
        this.llm = llm;
    }

    /** 单题批改结果 */
    public record ItemResult(int no, String type, String stem, int fullScore, int score,
                             double coverage, List<String> hitPoints, List<String> missPoints,
                             String comment, String advice) {}

    /** 整份作业批改结果；engine = llm | rule，engineNote 说明降级原因 */
    public record GradeResult(int totalScore, String level, String levelLabel, String comment,
                              List<ItemResult> items, int wordCount, List<String> strengths,
                              List<String> weaknesses, List<String> nextSteps,
                              String engine, String engineNote) {}

    /**
     * 批改一份作业（对外入口）。
     *
     * @param questionsJson 题目 JSON：[{no,type,stem,refPoints:[],fullScore}]
     * @param answersJson   答案 JSON：[{no,text}]
     */
    public GradeResult grade(String questionsJson, String answersJson) {
        LlmClient.Config cfg = llm.config();
        if (cfg.usableForGrader()) {
            try {
                GradeResult r = gradeByLlm(cfg, questionsJson, answersJson);
                if (r != null) return r;
                return withNote(gradeByRules(questionsJson, answersJson), "模型返回格式异常，已用规则引擎");
            } catch (Exception e) {
                return withNote(gradeByRules(questionsJson, answersJson),
                        "模型调用异常（" + shortMsg(e) + "），已用规则引擎");
            }
        }
        String note = cfg.enabled() ? "未配置可用的模型 Key，使用规则引擎" : "大模型未启用，使用规则引擎";
        return withNote(gradeByRules(questionsJson, answersJson), note);
    }

    private GradeResult withNote(GradeResult r, String note) {
        return new GradeResult(r.totalScore(), r.level(), r.levelLabel(), r.comment(), r.items(),
                r.wordCount(), r.strengths(), r.weaknesses(), r.nextSteps(), r.engine(), note);
    }

    // ==================================================================
    // 大模型通道
    // ==================================================================

    private static final String GRADE_SYSTEM = """
            你是一位严谨的创业训练营助教，负责批改学员的课后作业。评分规则：
            1) 逐题评分，每题满分由题目给出（fullScore），不要超出 0～fullScore 区间。
            2) 评分维度权重：参考要点覆盖 45%、论述充分度 30%、结构清晰度 15%、证据/案例支撑 10%。
            3) 学员用自己的话表达，只要语义命中参考要点就算覆盖，不要因措辞不同而扣分。
            4) 评语要具体、可执行，指出「哪里好、缺什么、下一步怎么改」，不要空话。
            5) 只输出一个 JSON 对象，不要 markdown 代码块，不要任何解释性文字。

            输出 JSON 结构（严格照此）：
            {
              "items": [
                {"no": 1, "score": 20, "coverage": 0.8,
                 "hitPoints": ["命中的要点原文"], "missPoints": ["未覆盖的要点原文"],
                 "comment": "这一题的具体评价（40~80字）",
                 "advice": "这一题下一步怎么改（一句话）"}
              ],
              "strengths": ["整份作业的亮点，1~3 条"],
              "weaknesses": ["整份作业的主要问题，1~3 条"],
              "nextSteps": ["接下来可以做的具体动作，2~3 条"]
            }
            """;

    private GradeResult gradeByLlm(LlmClient.Config cfg, String questionsJson, String answersJson) throws Exception {
        List<JsonNode> questions = parseArray(questionsJson);
        if (questions.isEmpty()) return null;
        List<JsonNode> answers = parseArray(answersJson);

        StringBuilder user = new StringBuilder();
        user.append("【作业题目】\n");
        for (int i = 0; i < questions.size(); i++) {
            JsonNode q = questions.get(i);
            int no = q.path("no").asInt(i + 1);
            user.append("第").append(no).append("题（类型：").append(q.path("type").asText("简答"))
                    .append("，满分：").append(q.path("fullScore").asInt(25)).append("）\n题干：")
                    .append(q.path("stem").asText("")).append("\n参考要点：");
            List<String> pts = new ArrayList<>();
            q.path("refPoints").forEach(p -> pts.add(p.asText()));
            user.append(pts.isEmpty() ? "（无，按专业度自行判断）" : String.join("、", pts)).append("\n\n");
        }
        user.append("【学员作答】\n");
        int totalLen = 0;
        for (int i = 0; i < questions.size(); i++) {
            int no = questions.get(i).path("no").asInt(i + 1);
            String a = findAnswer(answers, no);
            totalLen += a.replaceAll("\\s", "").length();
            user.append("第").append(no).append("题：").append(a.isBlank() ? "（未作答）" : a).append("\n\n");
        }
        user.append("请按上述 JSON 结构输出批改结果。");

        LlmClient.Result res = llm.chatJson(cfg, GRADE_SYSTEM, user.toString(), 3000);
        if (!res.ok()) {
            return withNote(gradeByRules(questionsJson, answersJson),
                    "模型不可用（" + shortStr(res.error()) + "），已用规则引擎");
        }

        JsonNode root;
        try {
            root = json.readTree(LlmClient.extractJson(res.content()));
        } catch (Exception e) {
            return null;
        }
        if (root == null || !root.path("items").isArray() || root.path("items").isEmpty()) return null;

        // 以题目为基准对齐逐题结果，越界分数裁剪
        List<ItemResult> items = new ArrayList<>();
        int totalFull = 0, totalGot = 0;
        for (int i = 0; i < questions.size(); i++) {
            JsonNode q = questions.get(i);
            int no = q.path("no").asInt(i + 1);
            String type = q.path("type").asText("简答");
            String stem = q.path("stem").asText("");
            int full = q.path("fullScore").asInt(25);
            String answer = findAnswer(answers, no);

            JsonNode it = findByNo(root.path("items"), no);
            int score;
            double coverage;
            List<String> hit = new ArrayList<>();
            List<String> miss = new ArrayList<>();
            String comment, advice;

            if (it == null) {
                // 模型漏题：该题走规则单题分，避免整体失效
                ItemResult single = gradeOneByRules(q, answer, no, type, stem, full);
                score = single.score();
                coverage = single.coverage();
                hit = single.hitPoints();
                miss = single.missPoints();
                comment = single.comment();
                advice = single.advice();
            } else {
                score = it.path("score").asInt(0);
                if (answer.isBlank()) score = 0;
                score = Math.max(0, Math.min(full, score));
                coverage = it.path("coverage").asDouble(full == 0 ? 0 : (double) score / full);
                if (coverage > 1) coverage = coverage / 100.0;
                coverage = Math.max(0, Math.min(1, coverage));
                List<String> hit2 = new ArrayList<>();
                List<String> miss2 = new ArrayList<>();
                it.path("hitPoints").forEach(p -> { if (!p.asText().isBlank()) hit2.add(p.asText()); });
                it.path("missPoints").forEach(p -> { if (!p.asText().isBlank()) miss2.add(p.asText()); });
                comment = it.path("comment").asText("");
                advice = it.path("advice").asText("");
                if (comment.isBlank()) comment = "第 " + no + " 题得 " + score + "/" + full + " 分。";
                hit = hit2;
                miss = miss2;
            }

            totalFull += full;
            totalGot += score;
            items.add(new ItemResult(no, type, stem, full, score,
                    Math.round(coverage * 100) / 100.0, hit, miss, comment, advice));
        }

        int total = totalFull == 0 ? 0 : (int) Math.round(totalGot * 100.0 / totalFull);
        String level = total >= 85 ? "EXCELLENT" : total >= 68 ? "GOOD" : total >= 55 ? "PASS" : "WEAK";
        String levelLabel = switch (level) {
            case "EXCELLENT" -> "优秀";
            case "GOOD" -> "良好";
            case "PASS" -> "合格";
            default -> "待改进";
        };

        List<String> strengths = strList(root.path("strengths"));
        List<String> weaknesses = strList(root.path("weaknesses"));
        List<String> nextSteps = strList(root.path("nextSteps"));
        if (strengths.isEmpty()) strengths.add("已完成作答，具备继续打磨的基础");
        if (weaknesses.isEmpty()) weaknesses.add("整体较完整，可在案例细节与数据支撑上再深一层");
        if (nextSteps.isEmpty()) nextSteps.add("把每条结论改写为「观点 + 依据 + 做法」三段式");

        String comment = buildComment(total, levelLabel, items, totalLen, strengths, weaknesses, nextSteps);
        return new GradeResult(total, level, levelLabel, comment, items, totalLen,
                strengths, weaknesses, nextSteps, "llm", "由 " + cfg.model() + " 批改");
    }

    private JsonNode findByNo(JsonNode items, int no) {
        for (JsonNode it : items) {
            if (it.path("no").asInt(-1) == no) return it;
        }
        return null;
    }

    private List<String> strList(JsonNode arr) {
        List<String> out = new ArrayList<>();
        if (arr != null && arr.isArray()) {
            arr.forEach(x -> { if (!x.asText().isBlank()) out.add(x.asText()); });
        }
        return out;
    }

    private static String shortStr(String s) {
        if (s == null) return "";
        s = s.replaceAll("\\s+", " ").trim();
        return s.length() <= 80 ? s : s.substring(0, 80) + "…";
    }

    private static String shortMsg(Exception e) {
        String m = e.getMessage();
        return e.getClass().getSimpleName() + (m == null ? "" : " " + shortStr(m));
    }

    // ==================================================================
    // 规则引擎通道
    // ==================================================================

    /** 批改一份作业（规则引擎） */
    public GradeResult gradeByRules(String questionsJson, String answersJson) {
        List<JsonNode> questions = parseArray(questionsJson);
        List<JsonNode> answers = parseArray(answersJson);

        List<ItemResult> items = new ArrayList<>();
        int totalFull = 0;
        int totalGot = 0;
        int words = 0;

        for (int i = 0; i < questions.size(); i++) {
            JsonNode q = questions.get(i);
            int no = q.path("no").asInt(i + 1);
            String type = q.path("type").asText("简答");
            String stem = q.path("stem").asText("");
            int full = q.path("fullScore").asInt(25);
            String answer = findAnswer(answers, no);
            words += answer.replaceAll("\\s", "").length();

            ItemResult one = gradeOneByRules(q, answer, no, type, stem, full);
            totalFull += full;
            totalGot += one.score();
            items.add(one);
        }

        int total = totalFull == 0 ? 0 : (int) Math.round(totalGot * 100.0 / totalFull);
        String level = total >= 85 ? "EXCELLENT" : total >= 68 ? "GOOD" : total >= 55 ? "PASS" : "WEAK";
        String levelLabel = switch (level) {
            case "EXCELLENT" -> "优秀";
            case "GOOD" -> "良好";
            case "PASS" -> "合格";
            default -> "待改进";
        };

        List<String> strengths = new ArrayList<>();
        List<String> weaknesses = new ArrayList<>();
        List<String> nextSteps = new ArrayList<>();

        items.stream().filter(i -> i.score() >= i.fullScore() * 0.8).limit(2).forEach(i ->
                strengths.add("第 " + i.no() + " 题要点覆盖到位（命中 " + i.hitPoints().size() + " 个关键点），表述清楚"));
        if (words >= 200) strengths.add("答题量充分（约 " + words + " 字），能看出认真拆解过问题");
        if (strengths.isEmpty()) strengths.add("已完成作答，具备继续打磨的基础");

        items.stream().filter(i -> i.score() < i.fullScore() * 0.6).limit(2).forEach(i -> {
            String missTxt = i.missPoints().isEmpty() ? "论证与例证偏薄" : String.join("、", i.missPoints());
            weaknesses.add("第 " + i.no() + " 题缺少：" + missTxt);
        });
        if (words < 80) weaknesses.add("整体篇幅偏短（约 " + words + " 字），关键结论缺少支撑");
        if (weaknesses.isEmpty()) weaknesses.add("整体较完整，可在案例细节与数据支撑上再深一层");

        if (!items.isEmpty()) {
            ItemResult worst = items.stream().min((a, b) ->
                    Double.compare((double) a.score() / a.fullScore(), (double) b.score() / b.fullScore())).orElse(null);
            if (worst != null && !worst.missPoints().isEmpty()) {
                nextSteps.add("针对第 " + worst.no() + " 题，补齐「" + String.join("、", worst.missPoints()) + "」后再答一遍");
            }
        }
        nextSteps.add("把每条结论改写为「观点 + 依据（数据/案例） + 做法」三段式，避免只写结论");
        nextSteps.add("结合自己项目写一份不超过 5 条的本周落地清单，下次课前提交");

        String comment = buildComment(total, levelLabel, items, words, strengths, weaknesses, nextSteps);
        return new GradeResult(total, level, levelLabel, comment, items, words,
                strengths, weaknesses, nextSteps, "rule", null);
    }

    /** 单题规则评分（LLM 漏题时兜底复用） */
    private ItemResult gradeOneByRules(JsonNode q, String answer, int no, String type, String stem, int full) {
        List<String> refPoints = new ArrayList<>();
        q.path("refPoints").forEach(p -> refPoints.add(p.asText()));

        Set<String> hit = new LinkedHashSet<>();
        Set<String> miss = new LinkedHashSet<>();
        double hitWeight = 0;
        for (String p : refPoints) {
            double c = coverage(answer, p);
            if (c >= 0.3) {
                hit.add(p);
                hitWeight += Math.min(1.0, c + 0.25);
            } else {
                miss.add(p);
            }
        }
        double rate = refPoints.isEmpty() ? 0 : (double) hit.size() / refPoints.size();
        double cov = refPoints.isEmpty()
                ? Math.min(1.0, answer.replaceAll("\\s", "").length() / 120.0)
                : rate >= 0.66 ? 1.0 : rate >= 0.4 ? 0.8 : rate > 0 ? 0.55 : (lenHint(answer) ? 0.3 : 0.1);

        int len = answer.replaceAll("\\s", "").length();
        double richness = len >= 160 ? 1.0 : len >= 100 ? 0.85 : len >= 60 ? 0.65 : len >= 25 ? 0.4 : 0.15;

        double structure = 0.3;
        if (hasEnumeration(answer)) structure += 0.35;
        if (hasEvidence(answer)) structure += 0.35;
        structure = Math.min(1.0, structure);

        double evidence = hasEvidence(answer) ? 1.0 : 0.3;
        double raw = 0.45 * cov + 0.30 * richness + 0.15 * structure + 0.10 * evidence;
        int score = (int) Math.round(raw * full);
        if (answer.isBlank()) score = 0;

        return new ItemResult(no, type, stem, full, score,
                Math.round(cov * 100) / 100.0,
                new ArrayList<>(hit), new ArrayList<>(miss),
                itemComment(score, full, hit, miss, answer),
                itemAdvice(miss, answer, cov, len));
    }

    /** 把批改结果转成前端用的 JSON 结构 */
    public ObjectNode toJson(GradeResult r) {
        ObjectNode root = json.createObjectNode();
        root.put("totalScore", r.totalScore());
        root.put("level", r.level());
        root.put("levelLabel", r.levelLabel());
        root.put("comment", r.comment());
        root.put("wordCount", r.wordCount());
        root.put("engine", r.engine());
        if (r.engineNote() != null) root.put("engineNote", r.engineNote());
        ArrayNode items = root.putArray("items");
        for (ItemResult i : r.items()) {
            ObjectNode o = items.addObject();
            o.put("no", i.no());
            o.put("type", i.type());
            o.put("stem", i.stem());
            o.put("fullScore", i.fullScore());
            o.put("score", i.score());
            o.put("coverage", i.coverage());
            o.put("comment", i.comment());
            o.put("advice", i.advice());
            ArrayNode hit = o.putArray("hitPoints");
            i.hitPoints().forEach(hit::add);
            ArrayNode miss = o.putArray("missPoints");
            i.missPoints().forEach(miss::add);
        }
        r.strengths().forEach(root.putArray("strengths")::add);
        r.weaknesses().forEach(root.putArray("weaknesses")::add);
        r.nextSteps().forEach(root.putArray("nextSteps")::add);
        return root;
    }

    // ---------------- 内部算法 ----------------

    /** 要点覆盖度：把要点切成中文 2-gram，看答案命中了多少 */
    private double coverage(String answer, String point) {
        String a = normalize(answer);
        if (a.isEmpty()) return 0;
        Set<String> grams = ngrams(normalize(point));
        if (grams.isEmpty()) return 0;
        int hit = 0;
        for (String g : grams) {
            if (a.contains(g)) hit++;
        }
        return (double) hit / grams.size();
    }

    private Set<String> ngrams(String s) {
        Set<String> out = new LinkedHashSet<>();
        if (s.length() <= 2) {
            if (!s.isEmpty()) out.add(s);
            return out;
        }
        for (int i = 0; i + 2 <= s.length(); i++) {
            out.add(s.substring(i, i + 2));
        }
        return out;
    }

    private String normalize(String s) {
        if (s == null) return "";
        return s.toLowerCase()
                .replaceAll("[\\s，。、；：！？,.;:!?\"'“”‘’（）()\\[\\]【】<>《》\\-—_/\\\\|]+", "");
    }

    /** 答案是否有实质内容（用于给"表达不同但认真作答"的兜底分） */
    private boolean lenHint(String a) {
        return a != null && a.replaceAll("\\s", "").length() >= 40;
    }

    private boolean hasEnumeration(String a) {
        return a.matches("(?s).*(1[.、)）]|①|②|③|第一|其一|首先).*");
    }

    private boolean hasEvidence(String a) {
        return a.matches("(?s).*(\\d+%|\\d+\\s*(个|条|天|周|月|万|千)|案例|例如|比如|举例|我们项目|实测).*");
    }

    private String itemComment(int score, int full, Set<String> hit, Set<String> miss, String answer) {
        if (answer.isBlank()) return "未作答。";
        double rate = full == 0 ? 0 : (double) score / full;
        StringBuilder sb = new StringBuilder();
        sb.append(rate >= 0.85 ? "答得很扎实，要点基本齐全"
                : rate >= 0.7 ? "整体思路正确，个别要点还可以再补"
                : rate >= 0.5 ? "方向对，但关键要点覆盖不足"
                : "答案偏薄，尚未答到核心");
        if (!hit.isEmpty()) sb.append("；已覆盖：").append(String.join("、", hit));
        if (!miss.isEmpty()) sb.append("；缺少：").append(String.join("、", miss));
        sb.append("。");
        return sb.toString();
    }

    private String itemAdvice(Set<String> miss, String answer, double coverage, int len) {
        if (answer.isBlank()) return "先写出你的第一版答案，哪怕只有三条要点。";
        List<String> tips = new ArrayList<>();
        if (!miss.isEmpty()) tips.add("补充「" + String.join("、", miss) + "」");
        if (len < 80) tips.add("把结论展开成 2~3 句，说明为什么");
        if (!hasEvidence(answer)) tips.add("加一个具体数字或真实案例作为依据");
        if (!hasEnumeration(answer)) tips.add("用 1./2./3. 分点，让结构更清晰");
        if (tips.isEmpty()) tips.add("再补一个反面案例，说明边界条件");
        return String.join("；", tips) + "。";
    }

    private String buildComment(int total, String levelLabel, List<ItemResult> items, int words,
                                List<String> strengths, List<String> weaknesses, List<String> nextSteps) {
        StringBuilder sb = new StringBuilder();
        sb.append("【总评】").append(levelLabel).append("（").append(total).append(" 分，约 ")
                .append(words).append(" 字）\n");
        sb.append("【做得好的】").append(String.join("；", strengths)).append("。\n");
        sb.append("【需要改进】").append(String.join("；", weaknesses)).append("。\n");
        sb.append("【下一步】").append(String.join("；", nextSteps)).append("。");
        return sb.toString();
    }

    private List<JsonNode> parseArray(String raw) {
        List<JsonNode> out = new ArrayList<>();
        if (raw == null || raw.isBlank()) return out;
        try {
            JsonNode node = json.readTree(raw);
            if (node.isArray()) node.forEach(out::add);
        } catch (Exception ignored) {
            // 非法 JSON 视为未作答
        }
        return out;
    }

    private String findAnswer(List<JsonNode> answers, int no) {
        for (JsonNode a : answers) {
            if (a.path("no").asInt(-1) == no) return a.path("text").asText("");
        }
        // 兼容按顺序提交（无 no 字段）
        if (no - 1 < answers.size()) return answers.get(no - 1).path("text").asText("");
        return "";
    }
}
