package com.campus.module.material;

import com.campus.common.R;
import com.campus.module.auth.PermissionService;
import com.campus.module.auth.Ss;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.multipart.MultipartFile;
import java.io.IOException;
import java.util.List;
import java.util.Map;

@RestController
@RequestMapping("/api/materials")
public class MaterialController {

    private final MaterialUploadService uploadService;
    private final RawMaterialMapper materialMapper;
    private final PermissionService permissionService;
    private final com.campus.module.agent.MaterialAnalysisMapper analysisMapper;

    public MaterialController(MaterialUploadService u, RawMaterialMapper m, PermissionService p,
                              com.campus.module.agent.MaterialAnalysisMapper am) {
        this.uploadService = u; this.materialMapper = m; this.permissionService = p; this.analysisMapper = am;
    }

    @PostMapping("/upload/init")
    @PreAuthorize("@ss.hasPerm('material:upload')")
    public R<Map<String, String>> init(@RequestParam String fileName, @RequestParam long size) {
        return R.ok(Map.of("uploadId", uploadService.initUpload(fileName, size)));
    }

    @PostMapping("/upload/{uploadId}/part/{partNo}")
    @PreAuthorize("@ss.hasPerm('material:upload')")
    public R<Void> part(@PathVariable String uploadId, @PathVariable int partNo,
                        @RequestPart MultipartFile file) throws IOException {
        uploadService.uploadPart(uploadId, partNo, file);
        return R.ok(null);
    }

    @PostMapping("/upload/{uploadId}/complete")
    @PreAuthorize("@ss.hasPerm('material:upload')")
    public R<Map<String, Long>> complete(@PathVariable String uploadId,
                                         @RequestParam Long libraryId,
                                         @RequestParam String title,
                                         @RequestParam(required = false) String remark) {
        long id = uploadService.completeUpload(Ss.currentUserId(), libraryId, uploadId, title, remark);
        return R.ok(Map.of("materialId", id));
    }

    /** 取消上传：清理服务端临时分片与会话（前端「取消」按钮） */
    @DeleteMapping("/upload/{uploadId}")
    @PreAuthorize("@ss.hasPerm('material:upload')")
    public R<Void> cancelUpload(@PathVariable String uploadId) {
        uploadService.cancelUpload(uploadId);
        return R.ok(null);
    }

    /**
     * 删除素材（软删除）：审核者可删任意素材，上传者仅可删自己上传的。
     * 同时清理 AI 分析记录；MinIO 原文件保留（便于回收站恢复）。
     */
    @org.springframework.transaction.annotation.Transactional
    @DeleteMapping("/{id}")
    @PreAuthorize("@ss.hasPerm('material:audit') or @ss.hasPerm('material:upload')")
    public R<Void> deleteMaterial(@PathVariable long id) {
        RawMaterial m = materialMapper.selectById(id);
        if (m == null) throw new com.campus.common.BizException(com.campus.common.BizCode.NOT_FOUND, "素材不存在");
        long uid = Ss.currentUserId();
        boolean auditor = permissionService.hasPerm(uid, "material:audit");
        if (!auditor && (m.getCreator() == null || m.getCreator() != uid))
            throw new com.campus.common.BizException(com.campus.common.BizCode.FORBIDDEN, "只能删除自己上传的素材");
        // 软删除（is_deleted=1），保留审计痕迹
        com.baomidou.mybatisplus.core.conditions.update.LambdaUpdateWrapper<RawMaterial> uw =
                new com.baomidou.mybatisplus.core.conditions.update.LambdaUpdateWrapper<RawMaterial>()
                        .eq(RawMaterial::getId, id)
                        .setSql("is_deleted = 1");
        materialMapper.update(null, uw);
        // 清理 AI 分析记录
        try {
            analysisMapper.delete(new com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper<com.campus.module.agent.MaterialAnalysis>()
                    .eq(com.campus.module.agent.MaterialAnalysis::getMaterialId, id));
        } catch (Exception ignored) { }
        return R.ok(null);
    }

    /**
     * 素材列表（V3.0）：按库浏览为主入口。libraryId 为空时返回全部可见素材，
     * 审核者可看全量，仅上传权限者只能看自己上传的（防越权，PRD 12.2）。
     */
    @GetMapping
    @PreAuthorize("@ss.hasPerm('material:audit') or @ss.hasPerm('material:upload')")
    public R<Map<String, Object>> list(@RequestParam(required = false) Long libraryId,
                                       @RequestParam(required = false) String auditStatus,
                                       @RequestParam(required = false) String fileType,
                                       @RequestParam(required = false) String mainAttr,
                                       @RequestParam(required = false) String level,
                                       @RequestParam(required = false) String classifyStatus,
                                       @RequestParam(required = false) String keyword,
                                       @RequestParam(defaultValue = "1") long page,
                                       @RequestParam(defaultValue = "10") long size) {
        long uid = Ss.currentUserId();
        boolean auditor = permissionService.hasPerm(uid, "material:audit");
        long offset = Math.max(0, (page - 1) * size);
        List<Map<String, Object>> records = materialMapper.selectDetailPage(
                libraryId, auditStatus, fileType, mainAttr, level, classifyStatus, keyword, offset, size);
        long total = materialMapper.countDetail(libraryId, auditStatus, fileType, mainAttr, level, classifyStatus, keyword);
        if (!auditor) {
            // 无审核权限：只返回自己的素材（与服务层 mine 语义一致）
            records = records.stream()
                    .filter(r -> r.get("creator") != null && ((Number) r.get("creator")).longValue() == uid)
                    .toList();
            total = records.size();
        }
        return R.ok(Map.of("records", records, "total", total, "page", page, "size", size));
    }
}
