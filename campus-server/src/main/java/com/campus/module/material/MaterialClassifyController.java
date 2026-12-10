package com.campus.module.material;

import com.campus.common.R;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;

import java.util.Map;

/**
 * 素材六维分类接口：
 * - 字典 / 矩阵总览
 * - 单条自动分类、批量自动分类（上传后由前端或定时任务触发）
 * - 人工校正
 */
@RestController
@RequestMapping("/api/materials/classify")
public class MaterialClassifyController {

    private final MaterialClassifyManager manager;

    public MaterialClassifyController(MaterialClassifyManager manager) {
        this.manager = manager;
    }

    /** 六维 + 三级 字典 */
    @GetMapping("/taxonomy")
    public R<Map<String, Object>> taxonomy() {
        return R.ok(manager.taxonomy());
    }

    /** 分类矩阵（维度 × 级别），libraryId 为空表示全部可见 */
    @GetMapping("/matrix")
    public R<Map<String, Object>> matrix(@RequestParam(required = false) Long libraryId) {
        return R.ok(manager.matrix(libraryId, null));
    }

    /** 单条自动分类 */
    @PostMapping("/{id}/auto")
    @PreAuthorize("@ss.hasPerm('material:upload')")
    public R<Map<String, Object>> auto(@PathVariable long id) {
        return R.ok(manager.classifyOne(id));
    }

    /** 批量自动分类：onlyNone=true 仅处理未分类；overwriteManual=true 覆盖人工结果 */
    @PostMapping("/batch")
    @PreAuthorize("@ss.hasPerm('material:upload')")
    public R<Map<String, Object>> batch(@RequestParam(required = false) Long libraryId,
                                        @RequestParam(defaultValue = "true") boolean onlyNone,
                                        @RequestParam(defaultValue = "false") boolean overwriteManual) {
        return R.ok(manager.classifyBatch(libraryId, onlyNone, overwriteManual));
    }

    public record ManualReq(String mainAttr, String subAttr, String level) {}

    /** 人工校正 */
    @PutMapping("/{id}")
    @PreAuthorize("@ss.hasPerm('material:upload')")
    public R<Map<String, Object>> manual(@PathVariable long id, @RequestBody ManualReq req) {
        manager.manualClassify(id, req.mainAttr(), req.subAttr(), req.level());
        return R.ok(Map.of("ok", true));
    }
}
