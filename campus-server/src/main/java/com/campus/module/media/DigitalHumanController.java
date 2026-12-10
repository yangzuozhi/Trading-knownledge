package com.campus.module.media;

import com.campus.common.R;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;

/** 数字人合成（PRD 6.4.4-6.4.8） */
@RestController
@RequestMapping("/api/digital-human")
public class DigitalHumanController {

    private final DigitalHumanService dhService;

    public DigitalHumanController(DigitalHumanService dhService) { this.dhService = dhService; }

    public record CreateReq(String script, String figureCode, String voiceCode) {}

    @PostMapping("/tasks")
    @PreAuthorize("@ss.hasPerm('material:upload')")
    public R<java.util.Map<String, Object>> create(@RequestBody CreateReq req) {
        return R.ok(dhService.createTask(req.script(), req.figureCode(), req.voiceCode()));
    }

    @GetMapping("/tasks/{providerTaskId}")
    @PreAuthorize("@ss.hasPerm('material:upload')")
    public R<java.util.Map<String, Object>> query(@PathVariable String providerTaskId) {
        return R.ok(dhService.query(providerTaskId));
    }
}
