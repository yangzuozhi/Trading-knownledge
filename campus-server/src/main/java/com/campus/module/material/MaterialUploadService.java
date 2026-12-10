package com.campus.module.material;

import com.campus.common.BizCode;
import com.campus.common.BizException;
import org.springframework.amqp.rabbit.core.RabbitTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.multipart.MultipartFile;
import java.io.IOException;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

/**
 * P0 简化实现：单文件直传（>50MB 走分片，逻辑同 init/part/complete）。
 * 文件入 MinIO 私有桶（服务端加密，PRD 12.2），记录 PENDING 待审核，发 MQ 触发智能体打标。
 */
@Service
public class MaterialUploadService {

    private final RawMaterialMapper materialMapper;
    private final MaterialLibraryService libraryService;
    private final RabbitTemplate mq;
    private final StorageClient storage;
    private final MaterialClassifyService classifyService;
    /** uploadId -> 元信息（生产用 Redis） */
    private final Map<String, UploadSession> sessions = new ConcurrentHashMap<>();

    public MaterialUploadService(RawMaterialMapper m, MaterialLibraryService ls, RabbitTemplate mq,
                                 StorageClient storage, MaterialClassifyService classifyService) {
        this.materialMapper = m; this.libraryService = ls; this.mq = mq; this.storage = storage;
        this.classifyService = classifyService;
    }

    public record UploadSession(String fileName, long size) {}

    public String initUpload(String fileName, long size) {
        if (size > 2L * 1024 * 1024 * 1024) throw new BizException(BizCode.PARAM_ERROR, "单文件不得超过 2GB");
        String uploadId = UUID.randomUUID().toString().replace("-", "");
        sessions.put(uploadId, new UploadSession(fileName, size));
        return uploadId;
    }

    public void uploadPart(String uploadId, int partNo, MultipartFile part) throws IOException {
        requireSession(uploadId);
        storage.putPart(uploadId, partNo, part.getBytes());
    }

    @Transactional
    public long completeUpload(long userId, Long libraryId, String uploadId, String title, String remark) {
        UploadSession s = requireSession(uploadId);
        // 素材必须先入库：库不存在/无权访问直接拦截，避免产生"无主素材"
        MaterialLibrary lib = libraryService.requireForUpload(userId, libraryId);
        String objectKey = storage.mergeParts(uploadId, s.fileName());
        String fileType = fileTypeOf(s.fileName());
        // 上传即自动做六维分类（道法术器势心 × 初级/中级/高级），后续可人工校正
        MaterialClassifyService.Result cls = classifyService.classify(title, remark, fileType);
        RawMaterial m = RawMaterial.builder()
                .libraryId(lib.getId())
                .title(title).fileUrl(objectKey).fileType(fileType)
                .fileSize(s.size())
                .remark(remark).auditStatus("PENDING")
                .secretLevel(lib.getSecretLevel() == null ? "public" : lib.getSecretLevel())
                .orgId(1L).creator(userId)
                .mainAttr(cls.mainAttr()).subAttr(cls.subAttr()).level(cls.level())
                .classifyStatus("AUTO").classifyScore(cls.score())
                .build();
        materialMapper.insert(m);
        sessions.remove(uploadId);
        mq.convertAndSend("campus.topic", "material.uploaded", m.getId());
        return m.getId();
    }

    /**
     * 取消上传：前端「取消」按钮调用。
     * 释放服务端临时分片与会话，避免中断后留下垃圾数据；素材不会落库。
     */
    public void cancelUpload(String uploadId) {
        if (uploadId == null || uploadId.isBlank()) return;
        sessions.remove(uploadId);
        storage.abortParts(uploadId);
    }

    private UploadSession requireSession(String uploadId) {
        UploadSession s = sessions.get(uploadId);
        if (s == null) throw new BizException(BizCode.NOT_FOUND, "上传会话不存在或已过期");
        return s;
    }

    private String fileTypeOf(String name) {
        String ext = name.substring(name.lastIndexOf('.') + 1).toLowerCase();
        return switch (ext) {
            case "pdf" -> "pdf"; case "ppt", "pptx" -> "ppt";
            // 图片：常见位图 + 矢量 + 手机照片格式统一归为 img
            case "png", "jpg", "jpeg", "gif", "webp", "bmp", "svg", "svgz",
                 "heic", "heif", "tif", "tiff", "ico", "avif" -> "img";
            case "mp3", "wav", "m4a", "aac" -> "audio";
            case "mp4", "mov", "m4v", "webm" -> "video";
            case "xls", "xlsx", "csv" -> "sheet";
            case "zip", "rar", "7z", "tar", "gz" -> "archive";
            default -> "doc";
        };
    }
}
