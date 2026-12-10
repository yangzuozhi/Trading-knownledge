package com.campus.module.agent;

import com.campus.module.material.SixDimTaxonomy;
import org.springframework.stereotype.Service;

import java.util.*;

/**
 * 素材学习与六维拆解引擎（rule-v2）。
 *
 * <p>三段式：
 * <ol>
 *   <li><b>学习</b>：提取标题/备注/文件类型/体量，产出摘要、关键要点、适用人群、课堂用法与学习时长；</li>
 *   <li><b>分析</b>：按六维词典逐维打分（含文件类型先验），给出覆盖度画像与主导维度组合；</li>
 *   <li><b>拆解</b>：对每个维度输出「本素材是否涉及 / 拆解要点 / 可提取的教学片段」，供创作教材直接复用。</li>
 * </ol>
 *
 * <p>说明：当前为规则引擎（不依赖外部 LLM，稳定可离线运行）。后续接入真实 LLM 时，
 * 只需替换 {@link #analyze} 内部实现，对外数据结构（{@link Result}）保持不变。
 */
@Service
public class MaterialAnalysisService {

    /** 六维拆解模板：每维给出「判断该维是否涉及的信号」与「可提取的教学片段描述」 */
    private static final Map<String, String[]> DIM_PATTERNS = new LinkedHashMap<>();
    private static final Map<String, String> DIM_ACTION = new LinkedHashMap<>();
    private static final Map<String, String> DIM_DELIVERABLE = new LinkedHashMap<>();

    static {
        DIM_PATTERNS.put("dao", new String[]{"本质", "认知", "思维", "逻辑", "原理", "价值观", "初心", "使命", "洞察", "为什么"});
        DIM_PATTERNS.put("fa", new String[]{"方法", "框架", "流程", "制度", "标准", "SOP", "模型", "体系", "画布", "清单", "指南"});
        DIM_PATTERNS.put("shu", new String[]{"技巧", "实操", "话术", "模板", "教程", "演练", "攻略", "案例", "拆解", "演示"});
        DIM_PATTERNS.put("qi", new String[]{"工具", "系统", "平台", "软件", "表格", "报表", "看板", "AI", "Excel", "APP"});
        DIM_PATTERNS.put("shi", new String[]{"趋势", "行业", "市场", "政策", "风口", "赛道", "格局", "红利", "报告", "增长"});
        DIM_PATTERNS.put("xin", new String[]{"心态", "情绪", "领导力", "团队", "文化", "沟通", "激励", "复盘", "心力", "韧性"});

        DIM_ACTION.put("dao", "提炼背后的第一性原理，回答「为什么这样做」");
        DIM_ACTION.put("fa", "还原可复用的方法框架与流程步骤，形成 SOP");
        DIM_ACTION.put("shu", "抽取可照做的操作动作与话术模板，做成演练脚本");
        DIM_ACTION.put("qi", "盘点工具/系统/表单，给出选型与使用路径");
        DIM_ACTION.put("shi", "梳理行业趋势与竞争格局，判断时机与机会窗口");
        DIM_ACTION.put("xin", "识别心态与团队协作难点，设计激励与共识机制");

        DIM_DELIVERABLE.put("dao", "认知导入章节（讲清楚底层逻辑）");
        DIM_DELIVERABLE.put("fa", "方法框架章节（配框架图与步骤表）");
        DIM_DELIVERABLE.put("shu", "实操演练章节（配动作清单与话术卡）");
        DIM_DELIVERABLE.put("qi", "工具实操章节（配工具清单与截图）");
        DIM_DELIVERABLE.put("shi", "趋势研判章节（配数据图表与案例）");
        DIM_DELIVERABLE.put("xin", "心力建设章节（配复盘表与自评量表）");
    }

    private static final Map<String, String> FILE_TYPE_NAME = Map.of(
            "pdf", "PDF 文档", "doc", "Word 文档", "ppt", "演示文稿",
            "video", "视频", "audio", "音频", "img", "图片", "xlsx", "表格"
    );

    // ---------------- 对外数据结构 ----------------

    /** 单维拆解结果 */
    public record DimBreakdown(
            String code,          // dao/fa/shu/qi/shi/xin
            String name,          // 道/法/术/器/势/心
            String desc,          // 维度释义
            int score,            // 本素材在该维的强度 0-100
            boolean involved,     // 是否涉及
            List<String> hits,    // 命中的信号词
            String what,          // 本素材中该维讲的是什么
            String action,        // 教学动作建议
            String deliverable    // 可产出内容
    ) {}

    /** 完整分析结果 */
    public record Result(
            String engine,
            String summary,
            List<String> keyPoints,
            String audience,
            String useScene,
            String mainAttr,
            List<String> auxAttrs,
            String level,
            Map<String, Integer> coverage,
            List<DimBreakdown> dims,
            List<String> tags,
            int teachable,
            String textbookHint,
            int readTime
    ) {}

    // ---------------- 核心：分析 ----------------

    public Result analyze(String title, String remark, String fileType, Long fileSize, String existingMainAttr) {
        String t = nvl(title);
        String r = nvl(remark);
        String text = (t + " " + r + " " + t + " " + t).trim(); // 标题加权：重复两次提高区分度
        String ft = nvl(fileType);

        // 1) 六维打分
        Map<String, Integer> raw = new LinkedHashMap<>();
        Map<String, List<String>> hitsMap = new LinkedHashMap<>();
        for (SixDimTaxonomy.Dimension d : SixDimTaxonomy.DIMENSIONS) {
            int score = 0;
            List<String> hits = new ArrayList<>();
            for (var e : d.keywords().entrySet()) {
                if (text.contains(e.getKey())) {
                    score += e.getValue();
                    hits.add(e.getKey());
                }
            }
            raw.put(d.code(), score);
            hitsMap.put(d.code(), hits);
        }
        // 文件类型先验加权
        Map<String, Integer> prior = SixDimTaxonomy.fileTypePrior().getOrDefault(ft, Map.of());
        prior.forEach((k, v) -> raw.merge(k, v * 2, Integer::sum));

        int max = raw.values().stream().mapToInt(Integer::intValue).max().orElse(0);
        Map<String, Integer> coverage = new LinkedHashMap<>();
        raw.forEach((k, v) -> coverage.put(k, max <= 0 ? 0 : Math.min(100, Math.round(v * 100f / max))));

        // 主维：取最高分；若最高分过低（<6）则尊重人工/自动分类结果
        String mainAttr = raw.entrySet().stream()
                .max(Map.Entry.comparingByValue()).map(Map.Entry::getKey).orElse("fa");
        if (max < 6 && existingMainAttr != null && SixDimTaxonomy.DIM_MAP.containsKey(existingMainAttr)) {
            mainAttr = existingMainAttr;
        }
        final String chosen = mainAttr;
        List<String> aux = raw.entrySet().stream()
                .filter(e -> !e.getKey().equals(chosen) && e.getValue() > 0)
                .sorted((a, b) -> b.getValue() - a.getValue())
                .limit(2).map(Map.Entry::getKey).toList();

        // 2) 难度
        String level = inferLevel(text);

        // 3) 每维拆解明细
        List<DimBreakdown> dims = new ArrayList<>();
        for (SixDimTaxonomy.Dimension d : SixDimTaxonomy.DIMENSIONS) {
            List<String> hits = hitsMap.getOrDefault(d.code(), List.of());
            int sc = coverage.getOrDefault(d.code(), 0);
            boolean involved = d.code().equals(chosen) || (sc >= 25 && !hits.isEmpty());
            dims.add(new DimBreakdown(
                    d.code(), d.name(), d.desc(), sc, involved, hits,
                    involved ? describe(d.code(), t, d.name()) : "本素材未涉及此维度",
                    DIM_ACTION.get(d.code()),
                    DIM_DELIVERABLE.get(d.code())
            ));
        }

        // 4) 学习结论
        String ftName = FILE_TYPE_NAME.getOrDefault(ft, "学习资料");
        String mainName = SixDimTaxonomy.DIM_MAP.get(chosen).name();
        int readTime = estimateReadTime(ft, fileSize);
        List<String> keyPoints = buildKeyPoints(t, r, dims, aux, ftName, mainName);
        String summary = "这是一份「" + mainName + "」维主导的" + ftName
                + (aux.isEmpty() ? "" : "，兼及" + aux.stream().map(a -> SixDimTaxonomy.DIM_MAP.get(a).name()).reduce((a, b) -> a + "、" + b).orElse(""))
                + "，难度为" + SixDimTaxonomy.LEVEL_MAP.get(level).name()
                + "。" + (r.isBlank() ? "素材本身未附说明，建议补充来源与使用场景。" : shorten(r, 60));

        String audience = audienceOf(chosen, level);
        String useScene = useSceneOf(ft, chosen);
        List<String> tags = tagsOf(t, r, chosen, aux, ftName);
        int teachable = teachableScore(t, r, coverage, ft, fileSize);
        String hint = "可拆成 1 份「" + DIM_DELIVERABLE.get(chosen).replaceAll("[（(].*", "")
                + "」教材，建议章节：" + outlineOf(chosen);

        return new Result("rule-v2", summary, keyPoints, audience, useScene, chosen, aux, level,
                coverage, dims, tags, teachable, hint, readTime);
    }

    // ---------------- 内部工具 ----------------

    private String inferLevel(String text) {
        int hi = score(SixDimTaxonomy.HIGH_WORDS, text);
        int mi = score(SixDimTaxonomy.MIDDLE_WORDS, text);
        int pri = score(SixDimTaxonomy.PRIMARY_WORDS, text);
        if (hi > mi && hi > pri) return "high";
        if (pri > mi && pri > hi) return "primary";
        return "middle";
    }

    private int score(Map<String, Integer> words, String text) {
        int s = 0;
        for (var e : words.entrySet()) if (text.contains(e.getKey())) s += e.getValue();
        return s;
    }

    private int estimateReadTime(String ft, Long size) {
        long mb = size == null ? 0 : size / (1024 * 1024);
        return switch (ft) {
            case "video" -> (int) Math.max(15, mb * 6);
            case "audio" -> (int) Math.max(10, mb * 8);
            case "pdf", "doc" -> (int) Math.max(8, Math.min(90, 10 + mb * 3));
            case "ppt" -> (int) Math.max(6, Math.min(60, 8 + mb * 2));
            default -> 10;
        };
    }

    private List<String> buildKeyPoints(String t, String r, List<DimBreakdown> dims,
                                        List<String> aux, String ftName, String mainName) {
        List<String> pts = new ArrayList<>();
        pts.add("素材类型：" + ftName + "，主导维度「" + mainName + "」，可直接作为该维度的教学素材");
        if (!r.isBlank()) pts.add("作者说明：" + shorten(r, 80));
        else pts.add("缺少作者说明：建议补充来源、适用场景与使用前提");
        for (DimBreakdown d : dims) {
            if (!d.involved()) continue;
            if (d.hits().isEmpty()) continue;
            pts.add("「" + d.name() + "」维信号：" + String.join("、", d.hits().subList(0, Math.min(4, d.hits().size())))
                    + " → " + d.action());
        }
        if (aux.size() >= 2) pts.add("可作为综合案例：同时承载「" + mainName + "」与辅助维度，适合跨维串联教学");
        if (pts.size() < 4) pts.add("内容信息较少：建议补充正文转写或课件正文后再深度拆解");
        return pts;
    }

    private String audienceOf(String main, String level) {
        String lv = switch (level) {
            case "primary" -> "零基础学员";
            case "high" -> "项目负责人 / 创始人";
            default -> "有一定基础的创业者";
        };
        String role = switch (main) {
            case "dao" -> "需要建立商业认知的早期创业者";
            case "fa" -> "需要搭建流程体系的团队管理者";
            case "shu" -> "需要立即上手的执行岗（运营 / 销售）";
            case "qi" -> "需要选型与落地工具的实操者";
            case "shi" -> "需要判断赛道与时机决策者";
            default -> "需要团队协同与心态建设的创始人";
        };
        return lv + "，" + role;
    }

    private String useSceneOf(String ft, String main) {
        String form = switch (ft) {
            case "video" -> "可作为课前预习或录播正课，配合课堂讨论";
            case "audio" -> "适合通勤式学习与课后回顾，建议配转写稿";
            case "ppt" -> "适合课堂投屏讲解，可直接作为课件骨架";
            case "img" -> "作为案例图 / 封面使用，配合口头讲解";
            default -> "可作为讲义或阅读材料，配合练习与作业";
        };
        String dim = switch (main) {
            case "dao" -> "，建议放在课程开头建立认知";
            case "fa" -> "，建议放在方法传授环节";
            case "shu" -> "，建议放在演练与实操环节";
            case "qi" -> "，建议放在工具工作坊";
            case "shi" -> "，建议放在趋势研判或案例研判环节";
            default -> "，建议放在复盘与团队共创环节";
        };
        return form + dim;
    }

    private List<String> tagsOf(String t, String r, String main, List<String> aux, String ftName) {
        List<String> tags = new ArrayList<>();
        tags.add(SixDimTaxonomy.DIM_MAP.get(main).name() + "维");
        aux.forEach(a -> tags.add(SixDimTaxonomy.DIM_MAP.get(a).name() + "维"));
        tags.add(ftName);
        List<String> pool = List.of("商业模式", "融资", "增长", "财务", "团队", "工具", "政策", "案例",
                "话术", "框架", "实操", "复盘", "访谈", "直播", "私域", "股权", "招聘");
        for (String p : pool) {
            if ((t + r).contains(p) && tags.size() < 6) tags.add(p);
        }
        return tags;
    }

    /**
     * 可教性评分（0-100）：材料是否容易被讲成一堂课。
     * 四要素加权，避免全部素材都接近满分而失去区分度：
     *  - 信息完整度 40：有无说明、文件名是否具体（"第3讲 xxx"优于"录音"）
     *  - 主导维度突出度 30：主维强度越高越聚焦，越容易设计成单主题教材
     *  - 载体适配度 20：视频/PPT/PDF 天然适合直接授课，录音/图片需二次加工
     *  - 体量适配度 10：过小（<200KB）内容单薄，过大（>200MB）需拆分
     */
    private int teachableScore(String title, String remark, Map<String, Integer> coverage,
                               String ft, Long size) {
        // 1) 信息完整度
        int info = 12;
        if (remark != null && !remark.isBlank()) info += 10 + Math.min(8, remark.length() / 8);
        if (title != null) {
            if (title.length() >= 8) info += 4;
            if (title.matches(".*(指南|实战|方法|拆解|工具|模板|复盘|要点|题库|入门|策略|方案|案例).*")) info += 6;
        }
        info = Math.min(40, info);

        // 2) 主导维度突出度
        int top = coverage.values().stream().mapToInt(Integer::intValue).max().orElse(0);
        int focus = Math.round(top * 30f / 100);

        // 3) 载体适配度
        int media = switch (ft == null ? "" : ft) {
            case "video", "ppt" -> 20;
            case "pdf", "doc" -> 16;
            case "xlsx" -> 12;
            case "audio", "img" -> 7;
            default -> 10;
        };

        // 4) 体量适配度
        long kb = size == null ? 0 : size / 1024;
        int bulk = kb < 200 ? 2 : kb > 200L * 1024 ? 6 : 10;

        int total = info + focus + media + bulk;
        return Math.max(30, Math.min(97, total));
    }

    private String outlineOf(String main) {
        return switch (main) {
            case "dao" -> "为什么（背景痛点）→ 底层逻辑 → 常见误区 → 自检清单";
            case "fa" -> "框架总览 → 分步拆解 → 模板演示 → 落地检查表";
            case "shu" -> "场景导入 → 动作分解 → 话术演练 → 实战复盘";
            case "qi" -> "工具盘点 → 选型对比 → 上手指引 → 组合用法";
            case "shi" -> "趋势数据 → 格局分析 → 机会判断 → 应对策略";
            default -> "团队现状 → 心态诊断 → 激励设计 → 共创复盘";
        };
    }

    private String describe(String code, String title, String name) {
        return "本素材从「" + name + "」维切入，围绕《" + shorten(title, 28) + "》展开，"
                + DIM_ACTION.get(code) + "。";
    }

    private String shorten(String s, int n) {
        if (s == null) return "";
        String x = s.replaceAll("\\s+", " ").trim();
        return x.length() <= n ? x : x.substring(0, n) + "…";
    }

    private String nvl(String s) { return s == null ? "" : s; }
}
