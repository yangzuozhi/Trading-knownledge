package com.campus.module.agent;

import com.campus.common.R;
import com.campus.module.auth.Ss;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;

import java.util.List;
import java.util.Map;

/**
 * 创作中心 · 素材学习与六维拆解。
 *
 * <pre>
 * GET  /api/insight/overview?libraryId=     素材池画像（六维覆盖 / 难度分布 / 可教性排行 / 待分析）
 * GET  /api/insight/materials?libraryId=    已分析素材列表（可按主维、最低可教性过滤）
 * POST /api/insight/materials/{id}          学习并拆解单份素材（?force=true 重算）
 * POST /api/insight/batch?libraryId=&force= 批量分析
 * GET  /api/insight/materials/{id}          查看某素材的拆解结果
 * GET  /api/insight/taxonomy                六维释义（前端图例用）
 * </pre>
 */
@RestController
@RequestMapping("/api/insight")
@PreAuthorize("@ss.hasPerm('teach:all') or @ss.hasPerm('textbook:publish') or @ss.hasPerm('material:audit')")
public class MaterialInsightController {

    private final MaterialInsightService service;

    public MaterialInsightController(MaterialInsightService service) {
        this.service = service;
    }

    @GetMapping("/overview")
    public R<Map<String, Object>> overview(@RequestParam(required = false) Long libraryId) {
        return R.ok(service.overview(libraryId));
    }

    @GetMapping("/materials")
    public R<List<Map<String, Object>>> list(@RequestParam(required = false) Long libraryId,
                                             @RequestParam(required = false) Integer minTeachable,
                                             @RequestParam(required = false) String mainAttr) {
        return R.ok(service.listAnalyzed(libraryId, minTeachable, mainAttr));
    }

    @PostMapping("/materials/{id}")
    public R<Map<String, Object>> analyze(@PathVariable long id,
                                          @RequestParam(defaultValue = "false") boolean force) {
        return R.ok(service.analyze(Ss.currentUserId(), id, force));
    }

    @PostMapping("/batch")
    public R<Map<String, Object>> batch(@RequestParam(required = false) Long libraryId,
                                        @RequestParam(defaultValue = "false") boolean force) {
        return R.ok(service.analyzeBatch(Ss.currentUserId(), libraryId, force));
    }

    @GetMapping("/materials/{id}")
    public R<Map<String, Object>> get(@PathVariable long id) {
        return R.ok(service.get(id));
    }

    @GetMapping("/taxonomy")
    public R<List<Map<String, Object>>> taxonomy() {
        return R.ok(com.campus.module.material.SixDimTaxonomy.dimensionOptions());
    }
}
