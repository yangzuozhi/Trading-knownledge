package com.campus.module.media;

import com.campus.common.R;
import com.campus.module.auth.Ss;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;

/** 录播管理（PRD 6.4）：登记录制产物、触发/查询转码 */
@RestController
@RequestMapping("/api/videos")
public class VideoController {

    private final MediaService mediaService;

    public VideoController(MediaService mediaService) { this.mediaService = mediaService; }

    public record RegisterReq(String title, String recordMode, String rawUrl,
                              Boolean digitalHuman, Long dhConfigId) {}

    @PostMapping
    @PreAuthorize("@ss.hasPerm('material:upload')")
    public R<java.util.Map<String, Long>> register(@RequestBody RegisterReq req) {
        long id = mediaService.register(Ss.currentUserId(), req.title(), req.recordMode(),
                req.rawUrl(), Boolean.TRUE.equals(req.digitalHuman()), req.dhConfigId());
        return R.ok(java.util.Map.of("videoId", id));
    }

    /** 触发转码（P0 同步；P2 由 MQ Worker 异步执行） */
    @PostMapping("/{id}/transcode")
    @PreAuthorize("@ss.hasPerm('material:audit')")
    public R<Void> transcode(@PathVariable long id) {
        mediaService.transcode(id);
        return R.ok(null);
    }

    @GetMapping("/{id}")
    @PreAuthorize("@ss.hasPerm('material:upload')")
    public R<CourseVideo> detail(@PathVariable long id) {
        return R.ok(mediaService.detail(id));
    }
}
