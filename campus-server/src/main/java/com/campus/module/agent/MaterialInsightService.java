package com.campus.module.agent;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.campus.common.BizCode;
import com.campus.common.BizException;
import com.campus.module.material.RawMaterial;
import com.campus.module.material.RawMaterialMapper;
import com.campus.module.material.SixDimTaxonomy;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.*;

/**
 * 创作中心 - 素材学习与拆解编排：
 * 调用 {@link MaterialAnalysisService} 生成结果并落库，提供单条/批量/全库画像查询。
 */
@Service
public class MaterialInsightService {

    private final MaterialAnalysisMapper analysisMapper;
    private final RawMaterialMapper materialMapper;
    private final MaterialAnalysisService engine;

    public MaterialInsightService(MaterialAnalysisMapper analysisMapper, RawMaterialMapper materialMapper,
                                  MaterialAnalysisService engine) {
        this.analysisMapper = analysisMapper;
        this.materialMapper = materialMapper;
        this.engine = engine;
    }

    // ---------------- 学习 & 分析 ----------------

    /** 分析单份素材（幂等：已有结果则覆盖更新） */
    @Transactional
    public Map<String, Object> analyze(long operatorId, long materialId, boolean force) {
        RawMaterial m = materialMapper.selectById(materialId);
        if (m == null)
            throw new BizException(BizCode.NOT_FOUND, "素材不存在");

        MaterialAnalysis exist = analysisMapper.selectOne(new LambdaQueryWrapper<MaterialAnalysis>()
                .eq(MaterialAnalysis::getMaterialId, materialId).last("LIMIT 1"));
        if (exist != null && !force) return toView(exist, m);

        MaterialAnalysisService.Result r = engine.analyze(
                m.getTitle(), m.getRemark(), m.getFileType(), m.getFileSize(), m.getMainAttr());

        MaterialAnalysis a = exist == null ? new MaterialAnalysis() : exist;
        a.setMaterialId(materialId);
        a.setStatus("DONE");
        a.setEngine(r.engine());
        a.setSummary(r.summary());
        a.setKeyPoints(AnalysisJson.toJson(r.keyPoints()));
        a.setAudience(r.audience());
        a.setUseScene(r.useScene());
        a.setMainAttr(r.mainAttr());
        a.setAuxAttrs(String.join(",", r.auxAttrs()));
        a.setLevel(r.level());
        a.setCoverage(AnalysisJson.toJson(r.coverage()));
        a.setDims(AnalysisJson.toJson(r.dims()));
        a.setTags(String.join(",", r.tags()));
        a.setTeachable(r.teachable());
        a.setTextbookHint(r.textbookHint());
        a.setReadTime(r.readTime());
        a.setCreator(operatorId);

        if (exist == null) analysisMapper.insert(a);
        else analysisMapper.updateById(a);
        return toView(a, m);
    }

    /** 批量分析：按库/审核状态筛选，跳过已分析的（force 时全部重算） */
    @Transactional
    public Map<String, Object> analyzeBatch(long operatorId, Long libraryId, boolean force) {
        List<RawMaterial> list = materialMapper.selectList(new LambdaQueryWrapper<RawMaterial>()
                .eq(libraryId != null, RawMaterial::getLibraryId, libraryId)
                .orderByDesc(RawMaterial::getId));
        Set<Long> done = new HashSet<>();
        for (MaterialAnalysis a : analysisMapper.selectList(
                new LambdaQueryWrapper<MaterialAnalysis>().eq(MaterialAnalysis::getIsDeleted, 0))) {
            done.add(a.getMaterialId());
        }
        int ok = 0, skip = 0;
        for (RawMaterial m : list) {
            if (!force && done.contains(m.getId())) { skip++; continue; }
            MaterialAnalysisService.Result r = engine.analyze(
                    m.getTitle(), m.getRemark(), m.getFileType(), m.getFileSize(), m.getMainAttr());
            MaterialAnalysis exist = analysisMapper.selectOne(new LambdaQueryWrapper<MaterialAnalysis>()
                    .eq(MaterialAnalysis::getMaterialId, m.getId()).last("LIMIT 1"));
            MaterialAnalysis a = exist == null ? new MaterialAnalysis() : exist;
            a.setMaterialId(m.getId());
            a.setStatus("DONE");
            a.setEngine(r.engine());
            a.setSummary(r.summary());
            a.setKeyPoints(AnalysisJson.toJson(r.keyPoints()));
            a.setAudience(r.audience());
            a.setUseScene(r.useScene());
            a.setMainAttr(r.mainAttr());
            a.setAuxAttrs(String.join(",", r.auxAttrs()));
            a.setLevel(r.level());
            a.setCoverage(AnalysisJson.toJson(r.coverage()));
            a.setDims(AnalysisJson.toJson(r.dims()));
            a.setTags(String.join(",", r.tags()));
            a.setTeachable(r.teachable());
            a.setTextbookHint(r.textbookHint());
            a.setReadTime(r.readTime());
            a.setCreator(operatorId);
            if (exist == null) analysisMapper.insert(a); else analysisMapper.updateById(a);
            ok++;
        }
        Map<String, Object> res = new LinkedHashMap<>();
        res.put("analyzed", ok);
        res.put("skipped", skip);
        res.put("total", list.size());
        return res;
    }

    /** 查询单份素材的分析结果（未分析则实时算一份返回，不落库） */
    public Map<String, Object> get(long materialId) {
        RawMaterial m = materialMapper.selectById(materialId);
        if (m == null)
            throw new BizException(BizCode.NOT_FOUND, "素材不存在");
        MaterialAnalysis a = analysisMapper.selectOne(new LambdaQueryWrapper<MaterialAnalysis>()
                .eq(MaterialAnalysis::getMaterialId, materialId).last("LIMIT 1"));
        if (a != null) return toView(a, m);
        MaterialAnalysisService.Result r = engine.analyze(
                m.getTitle(), m.getRemark(), m.getFileType(), m.getFileSize(), m.getMainAttr());
        Map<String, Object> v = new LinkedHashMap<>();
        v.put("materialId", materialId);
        v.put("analyzed", false);
        v.put("engine", r.engine());
        v.put("summary", r.summary());
        v.put("keyPoints", r.keyPoints());
        v.put("audience", r.audience());
        v.put("useScene", r.useScene());
        v.put("mainAttr", r.mainAttr());
        v.put("auxAttrs", r.auxAttrs());
        v.put("level", r.level());
        v.put("coverage", r.coverage());
        v.put("dims", r.dims());
        v.put("tags", r.tags());
        v.put("teachable", r.teachable());
        v.put("textbookHint", r.textbookHint());
        v.put("readTime", r.readTime());
        v.put("material", materialBrief(m));
        return v;
    }

    // ---------------- 全库画像 ----------------

    /** 素材池总览：六维覆盖、难度分布、可教性排行、待分析清单 */
    public Map<String, Object> overview(Long libraryId) {
        List<RawMaterial> materials = materialMapper.selectList(new LambdaQueryWrapper<RawMaterial>()
                .eq(libraryId != null, RawMaterial::getLibraryId, libraryId));
        Map<Long, RawMaterial> mMap = new HashMap<>();
        materials.forEach(m -> mMap.put(m.getId(), m));

        List<MaterialAnalysis> analyses = analysisMapper.selectList(new LambdaQueryWrapper<MaterialAnalysis>()
                .eq(MaterialAnalysis::getIsDeleted, 0).orderByDesc(MaterialAnalysis::getTeachable));

        // 六维覆盖：每个维度有多少素材涉及，以及平均强度
        Map<String, Integer> dimCount = new LinkedHashMap<>();
        Map<String, Integer> dimScoreSum = new LinkedHashMap<>();
        for (SixDimTaxonomy.Dimension d : SixDimTaxonomy.DIMENSIONS) {
            dimCount.put(d.code(), 0);
            dimScoreSum.put(d.code(), 0);
        }
        Map<String, Integer> levelCount = new LinkedHashMap<>(Map.of("primary", 0, "middle", 0, "high", 0));
        int analyzed = 0, totalTeachable = 0;
        List<Map<String, Object>> rows = new ArrayList<>();

        for (MaterialAnalysis a : analyses) {
            RawMaterial m = mMap.get(a.getMaterialId());
            if (m == null) continue;   // 素材已删或不在当前库
            analyzed++;
            levelCount.merge(a.getLevel() == null ? "middle" : a.getLevel(), 1, Integer::sum);
            totalTeachable += a.getTeachable() == null ? 0 : a.getTeachable();
            Map<String, Object> cov = AnalysisJson.toMap(a.getCoverage());
            for (var e : cov.entrySet()) {
                int v = e.getValue() instanceof Number n ? n.intValue() : 0;
                if (v >= 25) dimCount.merge(e.getKey(), 1, Integer::sum);
                dimScoreSum.merge(e.getKey(), v, Integer::sum);
            }
            rows.add(toView(a, m));
        }

        // 六维覆盖表
        List<Map<String, Object>> dimStat = new ArrayList<>();
        for (SixDimTaxonomy.Dimension d : SixDimTaxonomy.DIMENSIONS) {
            int c = dimCount.getOrDefault(d.code(), 0);
            Map<String, Object> o = new LinkedHashMap<>();
            o.put("code", d.code());
            o.put("name", d.name());
            o.put("desc", d.desc());
            o.put("count", c);
            o.put("percent", analyzed == 0 ? 0 : Math.round(c * 100f / analyzed));
            o.put("avgScore", analyzed == 0 ? 0 : dimScoreSum.getOrDefault(d.code(), 0) / analyzed);
            o.put("weak", c * 2 < analyzed);   // 覆盖不到一半即视为短板
            dimStat.add(o);
        }

        // 待分析清单
        List<Map<String, Object>> pending = materials.stream()
                .filter(m -> analyses.stream().noneMatch(a -> a.getMaterialId().equals(m.getId())))
                .limit(20).map(this::materialBrief).toList();

        Map<String, Object> res = new LinkedHashMap<>();
        res.put("materialTotal", materials.size());
        res.put("analyzedTotal", analyzed);
        res.put("pendingTotal", materials.size() - analyzed);
        res.put("avgTeachable", analyzed == 0 ? 0 : totalTeachable / analyzed);
        res.put("dimStat", dimStat);
        res.put("levelCount", levelCount);
        res.put("topTeachable", rows.stream().limit(8).toList());
        res.put("pending", pending);
        res.put("weakDims", dimStat.stream().filter(o -> Boolean.TRUE.equals(o.get("weak"))).toList());
        return res;
    }

    /** 已分析列表（创作中心右侧清单） */
    public List<Map<String, Object>> listAnalyzed(Long libraryId, Integer minTeachable, String mainAttr) {
        List<MaterialAnalysis> list = analysisMapper.selectList(new LambdaQueryWrapper<MaterialAnalysis>()
                .eq(MaterialAnalysis::getIsDeleted, 0)
                .eq(mainAttr != null && !mainAttr.isBlank(), MaterialAnalysis::getMainAttr, mainAttr)
                .ge(minTeachable != null, MaterialAnalysis::getTeachable, minTeachable)
                .orderByDesc(MaterialAnalysis::getTeachable));
        List<Map<String, Object>> out = new ArrayList<>();
        for (MaterialAnalysis a : list) {
            RawMaterial m = materialMapper.selectById(a.getMaterialId());
            if (m == null) continue;
            if (libraryId != null && !libraryId.equals(m.getLibraryId())) continue;
            out.add(toView(a, m));
        }
        return out;
    }

    // ---------------- 转换 ----------------

    private Map<String, Object> toView(MaterialAnalysis a, RawMaterial m) {
        Map<String, Object> v = new LinkedHashMap<>();
        v.put("id", a.getId());
        v.put("materialId", a.getMaterialId());
        v.put("analyzed", true);
        v.put("analyzeTime", a.getUpdateTime() == null ? a.getCreateTime() : a.getUpdateTime());
        v.put("engine", a.getEngine());
        v.put("summary", a.getSummary());
        v.put("keyPoints", AnalysisJson.toStringList(a.getKeyPoints()));
        v.put("audience", a.getAudience());
        v.put("useScene", a.getUseScene());
        v.put("mainAttr", a.getMainAttr());
        v.put("auxAttrs", splitCsv(a.getAuxAttrs()));
        v.put("level", a.getLevel());
        v.put("coverage", AnalysisJson.toMap(a.getCoverage()));
        v.put("dims", AnalysisJson.toMapList(a.getDims()));
        v.put("tags", splitCsv(a.getTags()));
        v.put("teachable", a.getTeachable());
        v.put("textbookHint", a.getTextbookHint());
        v.put("readTime", a.getReadTime());
        v.put("material", materialBrief(m));
        return v;
    }

    private Map<String, Object> materialBrief(RawMaterial m) {
        Map<String, Object> o = new LinkedHashMap<>();
        o.put("id", m.getId());
        o.put("title", m.getTitle());
        o.put("fileType", m.getFileType());
        o.put("fileSize", m.getFileSize());
        o.put("remark", m.getRemark());
        o.put("auditStatus", m.getAuditStatus());
        o.put("mainAttr", m.getMainAttr());
        o.put("level", m.getLevel());
        o.put("libraryId", m.getLibraryId());
        return o;
    }

    private List<String> splitCsv(String s) {
        if (s == null || s.isBlank()) return List.of();
        return Arrays.stream(s.split(",")).map(String::trim).filter(x -> !x.isEmpty()).toList();
    }
}
