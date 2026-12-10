package com.campus.module.material;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * 六维分类字典（道 / 法 / 术 / 器 / 势 / 心）与三级难度（初级 / 中级 / 高级）。
 * 与教材库 TextbookService.ATTRS 保持一致的编码：dao/fa/shu/qi/shi/xin。
 * 关键词用于规则引擎打分，权重越高区分度越强。
 */
public final class SixDimTaxonomy {

    private SixDimTaxonomy() {}

    /** 维度定义：code / 中文名 / 一句话释义 / 关键词(词 -> 权重) */
    public record Dimension(String code, String name, String desc, Map<String, Integer> keywords) {}

    /** 级别定义：code / 中文名 / 说明 */
    public record Level(String code, String name, String desc) {}

    public static final List<Level> LEVELS = List.of(
            new Level("primary", "初级", "入门认知、概念普及、工具上手，适合零基础学员"),
            new Level("middle", "中级", "方法应用、流程落地、案例拆解，需要一定基础"),
            new Level("high", "高级", "体系设计、战略决策、复杂问题攻坚，面向负责人")
    );

    public static final Map<String, Level> LEVEL_MAP = new LinkedHashMap<>();
    static { LEVELS.forEach(l -> LEVEL_MAP.put(l.code(), l)); }

    public static final List<Dimension> DIMENSIONS = List.of(
            new Dimension("dao", "道", "底层认知、商业本质、价值观与第一性原理", kw(
                    "本质", 9, "认知", 8, "思维", 7, "哲学", 9, "价值观", 8, "第一性原理", 10,
                    "底层逻辑", 9, "商业本质", 10, "格局", 6, "洞察", 6, "初心", 7, "使命", 7,
                    "原理", 6, "心法", 7, "世界观", 8, "为什么", 4,
                    "创业", 5, "本质思考", 8, "用户需求本质", 9, "访谈", 5, "洞察用户", 7)),
            new Dimension("fa", "法", "方法论、制度流程、规则与框架", kw(
                    "方法论", 10, "框架", 8, "流程", 7, "制度", 8, "规范", 7, "标准", 6,
                    "SOP", 9, "模型", 7, "体系", 6, "规则", 7, "机制", 6, "指南", 6,
                    "清单", 6, "checklist", 8, "步骤", 5, "管理办法", 8, "画布", 7,
                    "融资", 6, "路演", 6, "计划书", 7, "商业计划", 8, "定价", 6, "期权", 7,
                    "股权", 7, "招募", 6, "招聘", 6, "申报", 7, "补贴", 7, "政策申报", 8)),
            new Dimension("shu", "术", "实操技巧、工具操作、话术与打法", kw(
                    "技巧", 9, "实操", 9, "操作", 8, "话术", 9, "打法", 8, "模板", 7,
                    "教程", 8, "演练", 7, "步骤详解", 8, "怎么用", 7, "攻略", 7, "套路", 7,
                    "实战", 8, "落地", 6, "示例", 6, "案例拆解", 7, "手把手", 9, "玩法", 7)),
            new Dimension("qi", "器", "工具、系统、设备等具象载体", kw(
                    "工具", 10, "系统", 8, "平台", 8, "软件", 9, "设备", 9, "小程序", 8,
                    "APP", 8, "插件", 8, "模板文件", 7, "表格", 6, "看板", 7, "报表", 6,
                    "数据库", 7, "仪器", 8, "硬件", 8, "钉钉", 6, "飞书", 6, "Excel", 7,
                    "三张表", 9, "资产负债表", 9, "利润表", 9, "现金流量表", 9, "ERP", 7, "OA", 5)),
            new Dimension("shi", "势", "行业趋势、市场机会、政策与环境", kw(
                    "趋势", 10, "行业", 8, "市场", 8, "政策", 9, "风口", 9, "赛道", 8,
                    "宏观", 8, "竞争格局", 9, "报告", 6, "洞察报告", 9, "白皮书", 8, "环境", 6,
                    "周期", 6, "红利", 8, "融资环境", 9, "增长", 5, "份额", 6, "出海", 7)),
            new Dimension("xin", "心", "心态、动机、团队心智与领导力", kw(
                    "心态", 10, "动机", 8, "情绪", 8, "领导力", 9, "团队", 7, "文化", 8,
                    "沟通", 7, "协作", 6, "激励", 8, "复盘", 6, "心力", 9, "坚持", 6, "信念", 8,
                    "成长", 6, "心理", 8, "韧性", 8, "共情", 8))
    );

    public static final Map<String, Dimension> DIM_MAP = new LinkedHashMap<>();
    static { DIMENSIONS.forEach(d -> DIM_MAP.put(d.code(), d)); }

    // ---------------- 难度关键词 ----------------
    public static final Map<String, Integer> HIGH_WORDS = kw(
            "战略", 10, "顶层", 9, "体系设计", 10, "决策", 8, "架构", 8, "操盘", 9, "规模化", 9,
            "商业模式设计", 10, "组织变革", 9, "投融资", 9, "资本", 8, "高级", 9, "进阶", 7,
            "复杂", 6, "生态", 7, "治理", 7, "增长引擎", 8, "IPO", 9, "并购", 9);

    public static final Map<String, Integer> MIDDLE_WORDS = kw(
            "方法", 8, "应用", 7, "落地", 7, "拆解", 7, "案例", 6, "进阶", 7, "流程", 7,
            "诊断", 7, "优化", 6, "提升", 5, "实战", 7, "中级", 9, "工作坊", 7, "训练", 5,
            "演练", 6, "复盘", 6, "量表", 6);

    public static final Map<String, Integer> PRIMARY_WORDS = kw(
            "入门", 10, "基础", 9, "概念", 8, "什么是", 9, "科普", 8, "普及", 8, "初识", 9,
            "新手", 9, "第一讲", 7, "导论", 9, "概述", 8, "介绍", 7, "初级", 9, "零基础", 10,
            "常识", 7, "认知地图", 7);

    /** 文件类型先验：视频/图片更偏实操(术)，ppt 更偏方法(法)，pdf/doc 更偏体系(道/法) */
    public static Map<String, Map<String, Integer>> fileTypePrior() {
        Map<String, Map<String, Integer>> m = new LinkedHashMap<>();
        m.put("video", kw("shu", 4, "qi", 2));
        m.put("img", kw("qi", 3, "shu", 2));
        m.put("ppt", kw("fa", 3, "shi", 2));
        m.put("pdf", kw("dao", 2, "fa", 2, "shi", 2));
        m.put("doc", kw("fa", 3, "dao", 2));
        m.put("audio", kw("xin", 3, "dao", 2));
        return m;
    }

    private static Map<String, Integer> kw(Object... kv) {
        Map<String, Integer> m = new LinkedHashMap<>();
        for (int i = 0; i + 1 < kv.length; i += 2) {
            m.put((String) kv[i], ((Number) kv[i + 1]).intValue());
        }
        return m;
    }

    /** 维度选项（供前端下拉） */
    public static List<Map<String, Object>> dimensionOptions() {
        List<Map<String, Object>> list = new ArrayList<>();
        for (Dimension d : DIMENSIONS) {
            Map<String, Object> o = new LinkedHashMap<>();
            o.put("code", d.code());
            o.put("name", d.name());
            o.put("desc", d.desc());
            list.add(o);
        }
        return list;
    }

    public static List<Map<String, Object>> levelOptions() {
        List<Map<String, Object>> list = new ArrayList<>();
        for (Level l : LEVELS) {
            Map<String, Object> o = new LinkedHashMap<>();
            o.put("code", l.code());
            o.put("name", l.name());
            o.put("desc", l.desc());
            list.add(o);
        }
        return list;
    }
}
