package com.campus.module.agent;

import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.ObjectMapper;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/** 分析结果 JSON 序列化工具（keyPoints / coverage / dims 三类结构） */
final class AnalysisJson {

    private static final ObjectMapper M = new ObjectMapper();

    private AnalysisJson() {}

    static String toJson(Object o) {
        try { return M.writeValueAsString(o); } catch (Exception e) { return "[]"; }
    }

    static List<String> toStringList(String s) {
        if (s == null || s.isBlank()) return List.of();
        try { return M.readValue(s, new TypeReference<List<String>>() {}); }
        catch (Exception e) { return List.of(); }
    }

    static Map<String, Object> toMap(String s) {
        if (s == null || s.isBlank()) return new LinkedHashMap<>();
        try { return M.readValue(s, new TypeReference<LinkedHashMap<String, Object>>() {}); }
        catch (Exception e) { return new LinkedHashMap<>(); }
    }

    /** dims 为对象数组，转成 Map 列表供前端直接渲染 */
    static List<Map<String, Object>> toMapList(String s) {
        if (s == null || s.isBlank()) return new ArrayList<>();
        try {
            return M.readValue(s, new TypeReference<List<Map<String, Object>>>() {});
        } catch (Exception e) { return new ArrayList<>(); }
    }
}
