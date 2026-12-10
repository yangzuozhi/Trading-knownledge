package com.campus.module.material;

import com.campus.common.BizCode;
import com.campus.common.BizException;
import io.minio.MinioClient;
import io.minio.PutObjectArgs;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.UUID;

/**
 * MinIO 存储封装（P0 简化版）：分片先落本地临时目录，complete 时合并后一次性 PutObject。
 * 生产可切换为 MinIO ComposeObject / Multipart API。
 */
@Component
public class StorageClient {

    private final MinioClient client;
    private final String bucket;
    private final Path tmpDir;

    public StorageClient(@Value("${campus.minio.endpoint}") String endpoint,
                         @Value("${campus.minio.ak}") String ak,
                         @Value("${campus.minio.sk}") String sk,
                         @Value("${campus.minio.bucket}") String bucket) throws IOException {
        this.client = MinioClient.builder().endpoint(endpoint).credentials(ak, sk).build();
        this.bucket = bucket;
        this.tmpDir = Files.createTempDirectory("campus-upload");
    }

    /** 单文件直传（小文件场景，如教师课件）：返回 objectKey */
    public String putStream(String fileName, java.io.InputStream in, long size) {
        String objectKey = "courseware/" + UUID.randomUUID() + "/" + fileName;
        try {
            client.putObject(PutObjectArgs.builder().bucket(bucket).object(objectKey)
                    .stream(in, size, -1).build());
            return objectKey;
        } catch (Exception e) {
            throw new BizException(BizCode.PARAM_ERROR, "文件上传失败: " + e.getMessage());
        }
    }

    public void putPart(String uploadId, int partNo, byte[] data) {
        try {
            Files.write(tmpDir.resolve(uploadId + "." + partNo), data);
        } catch (IOException e) {
            throw new BizException(BizCode.PARAM_ERROR, "分片写入失败: " + e.getMessage());
        }
    }

    /** 取消上传：清理该 uploadId 已落盘的临时分片 */
    public void abortParts(String uploadId) {
        try (var files = Files.list(tmpDir)) {
            files.filter(p -> p.getFileName().toString().startsWith(uploadId + "."))
                    .forEach(p -> {
                        try { Files.deleteIfExists(p); } catch (IOException ignored) { }
                    });
        } catch (IOException ignored) {
            // 清理失败不影响主流程
        }
    }

    /** 合并分片并上传 MinIO，返回 objectKey */
    public String mergeParts(String uploadId, String fileName) {
        try {
            Path merged = tmpDir.resolve(uploadId + ".merged");
            try (var out = Files.newOutputStream(merged)) {
                int i = 1;
                while (Files.exists(tmpDir.resolve(uploadId + "." + i))) {
                    out.write(Files.readAllBytes(tmpDir.resolve(uploadId + "." + i)));
                    Files.delete(tmpDir.resolve(uploadId + "." + i));
                    i++;
                }
            }
            String objectKey = "raw/" + UUID.randomUUID() + "/" + fileName;
            try (var in = Files.newInputStream(merged)) {
                client.putObject(PutObjectArgs.builder().bucket(bucket).object(objectKey)
                        .stream(in, Files.size(merged), -1).build());
            }
            Files.delete(merged);
            return objectKey;
        } catch (Exception e) {
            throw new BizException(BizCode.PARAM_ERROR, "文件合并/上传失败: " + e.getMessage());
        }
    }

    /** 对象元信息（浏览时判断大小、是否支持分段读取） */
    public io.minio.StatObjectResponse stat(String objectKey) {
        try {
            return client.statObject(io.minio.StatObjectArgs.builder()
                    .bucket(bucket).object(objectKey).build());
        } catch (Exception e) {
            throw new BizException(BizCode.NOT_FOUND, "素材原件不存在: " + e.getMessage());
        }
    }

    /** 对象是否存在（教材浏览需判断 file_url 是否指向真实文件，再决定回退来源素材） */
    public boolean exists(String objectKey) {
        if (objectKey == null || objectKey.isBlank()) return false;
        try {
            client.statObject(io.minio.StatObjectArgs.builder()
                    .bucket(bucket).object(objectKey).build());
            return true;
        } catch (Exception e) {
            return false;
        }
    }

    /**
     * 流式读取对象（在线浏览用）。offset/length 为 -1 时读全文，
     * 用于视频/音频拖动进度条时的 HTTP Range 分段读取。
     */
    public java.io.InputStream openStream(String objectKey, long offset, long length) {
        try {
            var builder = io.minio.GetObjectArgs.builder().bucket(bucket).object(objectKey);
            if (offset > 0) builder.offset(offset);
            if (length > 0) builder.length(length);
            return client.getObject(builder.build());
        } catch (Exception e) {
            throw new BizException(BizCode.NOT_FOUND, "素材原件读取失败: " + e.getMessage());
        }
    }

    /** 下载对象到本地文件（创作工坊解析原件用） */
    public Path download(String objectKey, Path target) {
        try (var in = client.getObject(io.minio.GetObjectArgs.builder()
                .bucket(bucket).object(objectKey).build())) {
            Files.createDirectories(target.getParent());
            Files.copy(in, target, java.nio.file.StandardCopyOption.REPLACE_EXISTING);
            return target;
        } catch (Exception e) {
            throw new BizException(BizCode.NOT_FOUND, "素材原件不存在或下载失败: " + e.getMessage());
        }
    }
}
