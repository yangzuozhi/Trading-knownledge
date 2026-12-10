package com.campus.module.material;

import com.campus.common.R;
import com.campus.module.auth.Ss;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;

import java.util.List;
import java.util.Map;

/**
 * 素材库 API（V3.0）：素材库是素材的组织容器，先建库 -> 上传素材入库 -> 库内列表浏览。
 * 权限：建库/改库/移库 = material:upload；跨库浏览全部 = material:audit（服务层校验）。
 */
@RestController
@RequestMapping("/api/libraries")
public class MaterialLibraryController {

    private final MaterialLibraryService libraryService;

    public MaterialLibraryController(MaterialLibraryService s) {
        this.libraryService = s;
    }

    /** 素材库列表（带素材数/大小/审核分布/类型构成） */
    @GetMapping
    @PreAuthorize("@ss.hasPerm('material:upload') or @ss.hasPerm('material:audit') or @ss.hasPerm('teach:all')")
    public R<List<Map<String, Object>>> list(@RequestParam(required = false) String keyword,
                                             @RequestParam(required = false) String category,
                                             @RequestParam(defaultValue = "false") boolean mine) {
        return R.ok(libraryService.list(Ss.currentUserId(), keyword, category, mine));
    }

    /** 库下拉选项（上传页 / 筛选器） */
    @GetMapping("/options")
    @PreAuthorize("@ss.hasPerm('material:upload')")
    public R<List<Map<String, Object>>> options() {
        return R.ok(libraryService.options(Ss.currentUserId()));
    }

    /** 库分类字典 */
    @GetMapping("/categories")
    public R<List<Map<String, String>>> categories() {
        return R.ok(MaterialLibraryService.CATEGORIES.entrySet().stream()
                .map(e -> Map.of("value", e.getKey(), "label", e.getValue()))
                .toList());
    }

    /** 库负责人候选 */
    @GetMapping("/owners")
    @PreAuthorize("@ss.hasPerm('material:upload')")
    public R<List<Map<String, Object>>> owners() {
        return R.ok(libraryService.ownerCandidates());
    }

    @GetMapping("/{id}")
    @PreAuthorize("@ss.hasPerm('material:upload') or @ss.hasPerm('material:audit')")
    public R<Map<String, Object>> detail(@PathVariable long id) {
        return R.ok(libraryService.detail(Ss.currentUserId(), id));
    }

    @PostMapping
    @PreAuthorize("@ss.hasPerm('material:upload')")
    public R<Map<String, Long>> create(@RequestBody Map<String, Object> body) {
        long id = libraryService.create(Ss.currentUserId(),
                str(body.get("name")), str(body.get("description")), str(body.get("category")),
                num(body.get("ownerId")), str(body.get("secretLevel")));
        return R.ok(Map.of("libraryId", id));
    }

    @PutMapping("/{id}")
    @PreAuthorize("@ss.hasPerm('material:upload')")
    public R<Void> update(@PathVariable long id, @RequestBody Map<String, Object> body) {
        libraryService.update(Ss.currentUserId(), id, str(body.get("name")), str(body.get("description")),
                str(body.get("category")), num(body.get("ownerId")), str(body.get("secretLevel")));
        return R.ok(null);
    }

    @DeleteMapping("/{id}")
    @PreAuthorize("@ss.hasPerm('material:upload')")
    public R<Void> delete(@PathVariable long id) {
        libraryService.delete(Ss.currentUserId(), id);
        return R.ok(null);
    }

    /** 批量移库：把素材从一个库归档到另一个库 */
    @PostMapping("/{id}/move")
    @PreAuthorize("@ss.hasPerm('material:upload')")
    public R<Map<String, Integer>> move(@PathVariable long id, @RequestBody Map<String, List<Long>> body) {
        int n = libraryService.moveMaterials(Ss.currentUserId(), id, body.get("materialIds"));
        return R.ok(Map.of("moved", n));
    }

    private static String str(Object o) { return o == null ? null : String.valueOf(o); }

    private static Long num(Object o) {
        if (o == null || String.valueOf(o).isBlank()) return null;
        return Long.valueOf(String.valueOf(o));
    }
}
