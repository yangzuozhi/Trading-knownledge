package com.campus.module.material;

import com.campus.common.BizCode;
import com.campus.common.BizException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.*;

/**
 * 素材六维分类服务：自动分类（规则引擎）/ 手动校正 / 分类总览统计。
 * 六维: dao 道 / fa 法 / shu 术 / qi 器 / shi 势 / xin 心，三级: primary/middle/high。
 */
@Service
public class MaterialClassifyManager {

    private final RawMaterialMapper mapper;
    private final MaterialClassifyService engine;

    public MaterialClassifyManager(RawMaterialMapper mapper, MaterialClassifyService engine) {
        this.mapper = mapper;
        this.engine = engine;
    }

    /** 字典：维度 / 级别 */
    public Map<String, Object> taxonomy() {
        Map<String, Object> m = new LinkedHashMap<>();
        m.put("dimensions", SixDimTaxonomy.dimensionOptions());
        m.put("levels", SixDimTaxonomy.levelOptions());
        return m;
    }

    /** 单条素材自动分类 */
    @Transactional
    public Map<String, Object> classifyOne(long id) {
        Map<String, Object> row = mapper.selectDetailById(id);
        if (row == null) throw new BizException(BizCode.NOT_FOUND, "素材不存在");
        String title = (String) row.get("title");
        String remark = (String) row.get("remark");
        String fileType = (String) row.get("fileType");
        MaterialClassifyService.Result r = engine.classify(title, remark, fileType);
        mapper.updateClassify(id, r.mainAttr(), r.subAttr(), r.level(), "AUTO", r.score());
        return toMap(id, r);
    }

    /**
     * 批量分类：只处理未分类（onlyNone=true）或全量重算。
     * 已人工校正（MANUAL）的素材默认跳过，避免覆盖人的判断。
     */
    @Transactional
    public Map<String, Object> classifyBatch(Long libraryId, boolean onlyNone, boolean overwriteManual) {
        List<Map<String, Object>> rows = mapper.selectForClassify(libraryId, onlyNone);
        int done = 0, skipped = 0;
        List<Map<String, Object>> details = new ArrayList<>();
        for (Map<String, Object> row : rows) {
            String status = (String) row.get("classifyStatus");
            if ("MANUAL".equals(status) && !overwriteManual) { skipped++; continue; }
            long id = ((Number) row.get("id")).longValue();
            MaterialClassifyService.Result r = engine.classify(
                    (String) row.get("title"), (String) row.get("remark"), (String) row.get("fileType"));
            mapper.updateClassify(id, r.mainAttr(), r.subAttr(), r.level(), "AUTO", r.score());
            done++;
            if (details.size() < 20) details.add(toMap(id, r));
        }
        Map<String, Object> res = new LinkedHashMap<>();
        res.put("total", rows.size());
        res.put("classified", done);
        res.put("skippedManual", skipped);
        res.put("samples", details);
        return res;
    }

    /** 人工校正：状态记为 MANUAL，置信度 100 */
    @Transactional
    public void manualClassify(long id, String mainAttr, String subAttr, String level) {
        if (mainAttr == null || !SixDimTaxonomy.DIM_MAP.containsKey(mainAttr)) {
            throw new BizException(BizCode.PARAM_ERROR, "主维度非法，应为 dao/fa/shu/qi/shi/xin");
        }
        if (level == null || !SixDimTaxonomy.LEVEL_MAP.containsKey(level)) {
            throw new BizException(BizCode.PARAM_ERROR, "级别非法，应为 primary/middle/high");
        }
        if (subAttr != null && !subAttr.isBlank()) {
            for (String s : subAttr.split(",")) {
                if (!SixDimTaxonomy.DIM_MAP.containsKey(s.trim())) {
                    throw new BizException(BizCode.PARAM_ERROR, "辅助维度非法：" + s);
                }
            }
        }
        Map<String, Object> row = mapper.selectDetailById(id);
        if (row == null) throw new BizException(BizCode.NOT_FOUND, "素材不存在");
        mapper.updateClassify(id, mainAttr, subAttr, level, "MANUAL", 100);
    }

    /**
     * 分类总览矩阵：6 维度 × 3 级别 + 未分类。
     * 返回结构便于前端直接渲染热力矩阵。
     */
    public Map<String, Object> matrix(Long libraryId, Long creator) {
        List<Map<String, Object>> rows = mapper.selectMatrix(libraryId, creator);
        Map<String, Long> cell = new HashMap<>();
        long unclassified = 0, total = 0;
        for (Map<String, Object> r : rows) {
            String dim = (String) r.get("mainAttr");
            String lv = (String) r.get("level");
            long cnt = ((Number) r.get("cnt")).longValue();
            total += cnt;
            if (dim == null || lv == null) { unclassified += cnt; continue; }
            cell.merge(dim + "|" + lv, cnt, Long::sum);
        }
        List<Map<String, Object>> dims = new ArrayList<>();
        for (SixDimTaxonomy.Dimension d : SixDimTaxonomy.DIMENSIONS) {
            Map<String, Object> o = new LinkedHashMap<>();
            o.put("code", d.code());
            o.put("name", d.name());
            o.put("desc", d.desc());
            long dimTotal = 0;
            List<Map<String, Object>> lvs = new ArrayList<>();
            for (SixDimTaxonomy.Level l : SixDimTaxonomy.LEVELS) {
                long c = cell.getOrDefault(d.code() + "|" + l.code(), 0L);
                dimTotal += c;
                Map<String, Object> lo = new LinkedHashMap<>();
                lo.put("code", l.code());
                lo.put("name", l.name());
                lo.put("count", c);
                lvs.add(lo);
            }
            o.put("levels", lvs);
            o.put("total", dimTotal);
            o.put("percent", total == 0 ? 0 : Math.round(dimTotal * 1000f / total) / 10f);
            dims.add(o);
        }
        Map<String, Object> res = new LinkedHashMap<>();
        res.put("total", total);
        res.put("unclassified", unclassified);
        res.put("dimensions", dims);
        res.put("levelTotals", SixDimTaxonomy.LEVELS.stream().map(l -> {
            Map<String, Object> m = new LinkedHashMap<>();
            m.put("code", l.code());
            m.put("name", l.name());
            m.put("count", SixDimTaxonomy.DIMENSIONS.stream()
                    .mapToLong(d -> cell.getOrDefault(d.code() + "|" + l.code(), 0L)).sum());
            return m;
        }).toList());
        return res;
    }

    private Map<String, Object> toMap(long id, MaterialClassifyService.Result r) {
        Map<String, Object> m = new LinkedHashMap<>();
        m.put("id", id);
        m.put("mainAttr", r.mainAttr());
        m.put("mainAttrName", SixDimTaxonomy.DIM_MAP.get(r.mainAttr()).name());
        m.put("subAttr", r.subAttr());
        m.put("level", r.level());
        m.put("levelName", SixDimTaxonomy.LEVEL_MAP.get(r.level()).name());
        m.put("score", r.score());
        m.put("dimScores", r.dimScores());
        m.put("levelScores", r.levelScores());
        return m;
    }
}
