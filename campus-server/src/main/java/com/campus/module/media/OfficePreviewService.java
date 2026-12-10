package com.campus.module.media;

import com.campus.common.BizCode;
import com.campus.common.BizException;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;

import java.io.IOException;
import java.io.InputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.Locale;
import java.util.concurrent.TimeUnit;

/**
 * 在线浏览用的「Office → PDF」转换（LibreOffice headless）。
 *
 * <p>PPT / Word / Excel 浏览器无法直接渲染，统一转成 PDF 后丢给 iframe 预览；
 * 转换结果按 cacheKey 缓存，同一个素材只转一次。</p>
 */
@Service
public class OfficePreviewService {

    private static final Object LOCK = new Object();

    private final Path cacheDir;
    private final Path workDir;
    private final String soffice = "/usr/bin/soffice";

    public OfficePreviewService(@Value("${campus.media.preview-root:/tmp/campus-preview}") String root) {
        this.cacheDir = Path.of(root, "pdf");
        this.workDir = Path.of(root, "src");
        try {
            Files.createDirectories(cacheDir);
            Files.createDirectories(workDir);
        } catch (IOException e) {
            throw new IllegalStateException("预览缓存目录创建失败: " + e.getMessage(), e);
        }
    }

    /** 该扩展名是否需要转换后才能预览 */
    public static boolean needConvert(String ext) {
        return switch (ext == null ? "" : ext.toLowerCase(Locale.ROOT)) {
            case "ppt", "pptx", "doc", "docx", "xls", "xlsx", "odt", "odp", "ods", "rtf", "wps", "et", "dps" -> true;
            default -> false;
        };
    }

    /** 本地文件转 PDF（创作产物里的 pptx 预览走这条路） */
    public Path fromFile(Path source, String cacheKey) {
        Path cached = cacheDir.resolve(cacheKey + ".pdf");
        if (Files.exists(cached) && sizeOf(cached) > 0) return cached;
        synchronized (LOCK) {
            if (Files.exists(cached) && sizeOf(cached) > 0) return cached;
            Path src = workDir.resolve(cacheKey + extOf(source.getFileName().toString()));
            try {
                Files.copy(source, src, StandardCopyOption.REPLACE_EXISTING);
            } catch (IOException e) {
                throw new BizException(BizCode.PARAM_ERROR, "预览源文件准备失败: " + e.getMessage());
            }
            return convert(src, cached);
        }
    }

    /** 远程/流式文件转 PDF（MinIO 里的 docx/pptx 走这条路） */
    public Path fromStream(InputStream in, String fileName, String cacheKey) {
        Path cached = cacheDir.resolve(cacheKey + ".pdf");
        if (Files.exists(cached) && sizeOf(cached) > 0) return cached;
        synchronized (LOCK) {
            if (Files.exists(cached) && sizeOf(cached) > 0) return cached;
            Path src = workDir.resolve(cacheKey + extOf(fileName));
            try (in) {
                Files.copy(in, src, StandardCopyOption.REPLACE_EXISTING);
            } catch (IOException e) {
                throw new BizException(BizCode.PARAM_ERROR, "预览源文件准备失败: " + e.getMessage());
            }
            return convert(src, cached);
        }
    }

    private Path convert(Path src, Path target) {
        Path outDir = workDir.resolve("out-" + System.nanoTime());
        try {
            Files.createDirectories(outDir);
            ProcessBuilder pb = new ProcessBuilder(soffice, "--headless", "--norestore", "--nolockcheck",
                    "-env:UserInstallation=file:///tmp/lo-media-profile",
                    "--convert-to", "pdf", "--outdir", outDir.toString(), src.toString());
            pb.redirectErrorStream(true);
            pb.environment().put("HOME", "/tmp");
            Process p = pb.start();
            p.getInputStream().readAllBytes(); // 吞掉输出，避免管道阻塞
            if (!p.waitFor(120, TimeUnit.SECONDS)) {
                p.destroyForcibly();
                throw new BizException(BizCode.PARAM_ERROR, "文档转换超时，请下载原件查看");
            }
            if (p.exitValue() != 0) {
                throw new BizException(BizCode.PARAM_ERROR, "文档转换失败（LibreOffice 退出码 " + p.exitValue() + "）");
            }
            Path produced = outDir.resolve(stripExt(src.getFileName().toString()) + ".pdf");
            if (!Files.exists(produced)) {
                try (var list = Files.list(outDir)) {
                    produced = list.filter(x -> x.getFileName().toString().toLowerCase(Locale.ROOT).endsWith(".pdf"))
                            .findFirst()
                            .orElseThrow(() -> new BizException(BizCode.PARAM_ERROR, "文档转换无输出，请下载原件查看"));
                }
            }
            Files.move(produced, target, StandardCopyOption.REPLACE_EXISTING);
            return target;
        } catch (IOException | InterruptedException e) {
            Thread.currentThread().interrupt();
            throw new BizException(BizCode.PARAM_ERROR, "文档转换失败: " + e.getMessage());
        } finally {
            try {
                Files.deleteIfExists(src);
                try (var list = Files.list(outDir)) {
                    list.forEach(x -> {
                        try { Files.deleteIfExists(x); } catch (IOException ignored) { }
                    });
                }
                Files.deleteIfExists(outDir);
            } catch (IOException ignored) {
                // 清理失败不影响主流程
            }
        }
    }

    public static String extOf(String name) {
        if (name == null) return "";
        int i = name.lastIndexOf('.');
        return i < 0 ? "" : name.substring(i).toLowerCase(Locale.ROOT);
    }

    private static String stripExt(String name) {
        int i = name.lastIndexOf('.');
        return i < 0 ? name : name.substring(0, i);
    }

    private static long sizeOf(Path p) {
        try {
            return Files.size(p);
        } catch (IOException e) {
            return 0;
        }
    }
}
