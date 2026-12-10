package com.campus.module.creation;

import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.campus.common.R;
import com.campus.module.auth.Ss;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;

import java.util.List;
import java.util.Map;

/**
 * 创作工坊：基于素材生成演说词 / 配音 / 讲解视频 / 讲义 PPT。
 *
 * <pre>
 * GET    /api/creation/preview/{materialId}           解析素材结构（识别原稿形态）
 * POST   /api/creation/works                          创建创作任务（异步执行）
 * GET    /api/creation/works                          作品列表（分页）
 * GET    /api/creation/works/{id}                     作品详情 + 逐页演说词
 * DELETE /api/creation/works/{id}                     删除作品
 * POST   /api/creation/works/{id}/retry               失败重试
 * GET    /api/creation/voices                         音色清单
 * </pre>
 */
@RestController
@RequestMapping("/api/creation")
@PreAuthorize("@ss.hasPerm('teach:all') or @ss.hasPerm('textbook:publish') or @ss.hasPerm('material:audit')")
public class StudioController {

    private final StudioService service;

    public StudioController(StudioService service) {
        this.service = service;
    }

    @GetMapping("/preview/{materialId}")
    public R<Map<String, Object>> preview(@PathVariable long materialId) {
        return R.ok(service.preview(materialId));
    }

    @PostMapping("/works")
    public R<CreationWork> create(@RequestBody Map<String, Object> body) {
        long materialId = Long.parseLong(String.valueOf(body.get("materialId")));
        boolean video = bool(body.get("wantVideo"), true);
        boolean audio = bool(body.get("wantAudio"), true);
        boolean ppt = bool(body.get("wantPpt"), false);
        if (!video && !audio && !ppt) {
            return R.fail(1101, "至少选择一种产物：视频、音频或讲义 PPT");
        }
        CreationWork w = service.create(Ss.currentUserId(), materialId,
                str(body.get("renderMode"), "ORIGINAL"),
                str(body.get("scriptSource"), "GENERATED"),
                str(body.get("voice"), "zh-CN-YunxiNeural"),
                str(body.get("rate"), "+0%"),
                video, audio, ppt);
        return R.ok(w);
    }

    @GetMapping("/works")
    public R<Page<CreationWork>> list(@RequestParam(defaultValue = "1") long page,
                                      @RequestParam(defaultValue = "12") long size,
                                      @RequestParam(required = false) String keyword,
                                      @RequestParam(required = false) String status) {
        return R.ok(service.list(page, size, keyword, status));
    }

    @GetMapping("/works/{id}")
    public R<Map<String, Object>> detail(@PathVariable long id) {
        return R.ok(service.detail(id));
    }

    @DeleteMapping("/works/{id}")
    public R<Void> delete(@PathVariable long id) {
        service.delete(id);
        return R.ok(null);
    }

    @PostMapping("/works/{id}/retry")
    public R<CreationWork> retry(@PathVariable long id) {
        return R.ok(service.retry(id));
    }

    @GetMapping("/voices")
    public R<List<Map<String, Object>>> voices() {
        return R.ok(StudioService.voiceOptions());
    }

    private static String str(Object v, String def) {
        return v == null || String.valueOf(v).isBlank() ? def : String.valueOf(v);
    }

    private static boolean bool(Object v, boolean def) {
        if (v == null) {
            return def;
        }
        if (v instanceof Boolean b) {
            return b;
        }
        return "true".equalsIgnoreCase(String.valueOf(v)) || "1".equals(String.valueOf(v));
    }
}
