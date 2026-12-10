package com.campus.module.ai;

import com.campus.common.R;
import com.campus.module.auth.Ss;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;

import java.util.Map;

/**
 * AI 模型配置接口（运营/管理员）。
 *
 * <pre>
 * GET  /api/ai/config   读取配置（Key 打码）
 * POST /api/ai/config   保存配置
 * POST /api/ai/test     连通性测试
 * </pre>
 */
@RestController
@RequestMapping("/api/ai")
@PreAuthorize("@ss.hasPerm('user:manage')")
public class AiConfigController {

    private final AiConfigService service;

    public AiConfigController(AiConfigService s) {
        this.service = s;
    }

    @GetMapping("/config")
    public R<Map<String, Object>> get() {
        return R.ok(service.detail());
    }

    @PostMapping("/config")
    public R<Map<String, Object>> save(@RequestBody Map<String, Object> body) {
        return R.ok(service.save(Ss.currentUserId(), body));
    }

    @PostMapping("/test")
    public R<Map<String, Object>> test(@RequestBody(required = false) Map<String, Object> body) {
        return R.ok(service.test(Ss.currentUserId(), body == null ? Map.of() : body));
    }
}
