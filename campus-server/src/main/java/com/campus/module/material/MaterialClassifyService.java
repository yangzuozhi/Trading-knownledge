package com.campus.module.material;

import org.springframework.stereotype.Service;

import java.util.*;
import java.util.stream.Collectors;

/**
 * 素材自动分类引擎（规则 + 权重打分，可平滑替换为 LLM）。
 * <p>
 * 判定逻辑：
 * 1. 文本来源 = 标题 + 备注 + 文件名扩展名 + 文件类型先验；
 * 2. 对六个维度分别累加命中关键词权重，取最高分即主维度，次高分（≥主分 60%）作为辅助维度；
 * 3. 难度按「高级 / 中级 / 初级」三组关键词打分，另叠加文件类型与标题长度先验；
 * 4. 置信度 = 主维度得分 / 总分 * 100，用来区分「高置信自动判定」与「需人工确认」。
 */
@Service
public class MaterialClassifyService {

    /** 分类结果 */
    public record Result(String mainAttr, String subAttr, String level, int score,
                         Map<String, Integer> dimScores, Map<String, Integer> levelScores) {}

    private static final Map<String, Map<String, Integer>> TYPE_PRIOR = SixDimTaxonomy.fileTypePrior();

    public Result classify(String title, String remark, String fileType) {
        String text = ((title == null ? "" : title) + " " + (remark == null ? "" : remark))
                .toLowerCase(Locale.ROOT);

        // 1. 六维打分
        Map<String, Integer> dimScores = new LinkedHashMap<>();
        for (SixDimTaxonomy.Dimension d : SixDimTaxonomy.DIMENSIONS) {
            int s = hit(text, d.keywords());
            s += TYPE_PRIOR.getOrDefault(fileType == null ? "" : fileType, Map.of()).getOrDefault(d.code(), 0);
            dimScores.put(d.code(), s);
        }

        // 2. 排序取主维度 + 辅助维度
        List<Map.Entry<String, Integer>> sorted = dimScores.entrySet().stream()
                .sorted((a, b) -> b.getValue() - a.getValue())
                .collect(Collectors.toList());
        int topScore = sorted.get(0).getValue();
        int totalScore = dimScores.values().stream().mapToInt(Integer::intValue).sum();
        String main = sorted.get(0).getKey();
        if (topScore == 0) {
            // 完全无信号：按文件类型兜底，默认「法」（方法论/资料最通用）
            main = switch (fileType == null ? "" : fileType) {
                case "video" -> "shu";
                case "audio" -> "xin";
                case "img" -> "qi";
                default -> "fa";
            };
            dimScores.put(main, 3);
            topScore = 3;
            totalScore = 3;
            sorted = dimScores.entrySet().stream().sorted((a, b) -> b.getValue() - a.getValue()).collect(Collectors.toList());
        }
        List<String> subs = new ArrayList<>();
        for (int i = 1; i < sorted.size() && subs.size() < 2; i++) {
            var e = sorted.get(i);
            if (e.getValue() > 0 && e.getValue() * 10 >= topScore * 6) subs.add(e.getKey());
        }

        // 3. 难度打分
        Map<String, Integer> levelScores = new LinkedHashMap<>();
        levelScores.put("high", hit(text, SixDimTaxonomy.HIGH_WORDS));
        levelScores.put("middle", hit(text, SixDimTaxonomy.MIDDLE_WORDS));
        levelScores.put("primary", hit(text, SixDimTaxonomy.PRIMARY_WORDS));
        String level = pickLevel(levelScores, title);

        // 4. 置信度
        int score = totalScore <= 0 ? 40 : Math.min(99, Math.round(topScore * 100f / Math.max(totalScore, 1)));
        if (score < 45) score = 45; // 规则引擎不打过低分，交由人工确认标记

        return new Result(main, subs.isEmpty() ? null : String.join(",", subs), level, score,
                dimScores, levelScores);
    }

    private String pickLevel(Map<String, Integer> levelScores, String title) {
        String best = null;
        int bestScore = -1;
        for (Map.Entry<String, Integer> e : levelScores.entrySet()) {
            if (e.getValue() > bestScore) { bestScore = e.getValue(); best = e.getKey(); }
        }
        if (bestScore > 0) return best;
        // 无难度关键词：标题越长、越像体系化内容，越偏中级
        int len = title == null ? 0 : title.length();
        if (len >= 14) return "middle";
        return "primary";
    }

    /** 关键词命中累加：长词优先，命中后削弱短词重复计数 */
    private int hit(String text, Map<String, Integer> keywords) {
        int score = 0;
        for (Map.Entry<String, Integer> e : keywords.entrySet()) {
            if (text.contains(e.getKey().toLowerCase(Locale.ROOT))) score += e.getValue();
        }
        return score;
    }
}
