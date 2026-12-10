package com.campus.module.media;

import com.campus.common.BizCode;
import com.campus.common.R;
import com.campus.common.BizException;
import com.campus.module.auth.PermissionService;
import com.campus.module.auth.Ss;
import com.campus.module.creation.CreationWork;
import com.campus.module.creation.CreationWorkMapper;
import com.campus.module.material.RawMaterialMapper;
import com.campus.module.material.StorageClient;
import com.campus.module.textbook.Textbook;
import com.campus.module.textbook.TextbookMapper;
import com.campus.module.teaching.TeachCourseware;
import com.campus.module.teaching.TeachCoursewareMapper;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;

import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.LinkedHashMap;
import java.util.Locale;
import java.util.Map;

/**
 * 在线浏览网关：素材原件 / 文档 PDF 预览 / 作品讲义预览。
 *
 * <pre>
 * GET /api/media/material/{id}/tickets   取浏览票据（浏览器直连用，替代 Authorization 头）
 * GET /api/media/material/{id}/content   原件流（支持 Range，视频音频可拖动）
 * GET /api/media/material/{id}/preview   Office 转 PDF 预览
 * GET /api/media/work/{id}/tickets       作品讲义票据
 * GET /api/media/work/{id}/preview       作品讲义（pptx）转 PDF 预览
 * GET /api/media/textbook/{id}/tickets   教材票据（原件缺失时自动回退来源素材）
 * GET /api/media/textbook/{id}/content   教材原件流
 * GET /api/media/textbook/{id}/preview   教材（Office）转 PDF 预览
 * GET /api/media/courseware/{id}/tickets 教师课件票据
 * GET /api/media/courseware/{id}/content 课件原件流（支持 Range）
 * GET /api/media/courseware/{id}/preview 课件（Office）转 PDF 预览
 * </pre>
 *
 * 票据端点走登录态鉴权，内容端点只认签名票据（见 {@link MediaTicketService}）。
 */
@RestController
@RequestMapping("/api/media")
public class MediaController {

    private final RawMaterialMapper materialMapper;
    private final CreationWorkMapper workMapper;
    private final TextbookMapper textbookMapper;
    private final TeachCoursewareMapper coursewareMapper;
    private final StorageClient storage;
    private final MediaTicketService tickets;
    private final OfficePreviewService office;
    private final PermissionService permissionService;
    private final Path publicRoot;

    public MediaController(RawMaterialMapper materialMapper,
                           CreationWorkMapper workMapper,
                           TextbookMapper textbookMapper,
                           TeachCoursewareMapper coursewareMapper,
                           StorageClient storage,
                           MediaTicketService tickets,
                           OfficePreviewService office,
                           PermissionService permissionService,
                           @Value("${campus.web.public-root:/workspace/campus-platform/campus-web/admin-web/public}")
                           String publicRoot) {
        this.materialMapper = materialMapper;
        this.workMapper = workMapper;
        this.textbookMapper = textbookMapper;
        this.coursewareMapper = coursewareMapper;
        this.storage = storage;
        this.tickets = tickets;
        this.office = office;
        this.permissionService = permissionService;
        this.publicRoot = Path.of(publicRoot);
    }

    // ==================== 取票 ====================

    /** 素材浏览票据：含原件地址 + （必要时）PDF 预览地址 */
    @GetMapping("/material/{id}/tickets")
    @PreAuthorize("@ss.hasPerm('material:upload') or @ss.hasPerm('material:audit')")
    public R<Map<String, Object>> materialTickets(@PathVariable long id) {
        Map<String, Object> m = requireMaterial(id);
        String fileUrl = String.valueOf(m.get("fileUrl"));
        String fileName = baseName(fileUrl);
        String ext = extOf(fileName);

        Map<String, Object> out = new LinkedHashMap<>();
        out.put("materialId", id);
        out.put("fileName", fileName);
        out.put("ext", ext);
        out.put("mime", mimeOf(ext, String.valueOf(m.get("fileType"))));
        out.put("size", m.get("fileSize"));
        // 历史导入样本的 file_url 可能是虚构路径：原件不存在时明确降级，前端展示「原件缺失」而非报错流
        if (!storage.exists(fileUrl)) {
            out.put("hasFile", false);
            out.put("convertible", false);
            out.put("reason", "该素材的原件文件不存在（可能为早期导入的演示样本），仅可查看学习拆解信息");
            return R.ok(out);
        }
        out.put("hasFile", true);
        out.put("contentUrl", "/api/media/material/" + id + "/content?t=" + tickets.issue("material", id, "content"));
        if (OfficePreviewService.needConvert(ext)) {
            out.put("convertible", true);
            out.put("previewUrl", "/api/media/material/" + id + "/preview?t=" + tickets.issue("material", id, "preview"));
        } else {
            out.put("convertible", false);
        }
        return R.ok(out);
    }

    /** 作品讲义票据：pptUrl 为 /uploads/... 静态地址，这里给出转 PDF 后的预览地址 */
    @GetMapping("/work/{id}/tickets")
    @PreAuthorize("@ss.hasPerm('teach:all') or @ss.hasPerm('textbook:publish') or @ss.hasPerm('material:audit')")
    public R<Map<String, Object>> workTickets(@PathVariable long id) {
        CreationWork w = workMapper.selectById(id);
        if (w == null) throw new BizException(BizCode.NOT_FOUND, "作品不存在");
        Map<String, Object> out = new LinkedHashMap<>();
        out.put("workId", id);
        out.put("pptUrl", w.getPptUrl());
        String ext = w.getPptUrl() == null ? "" : extOf(baseName(w.getPptUrl()));
        out.put("ext", ext);
        if (OfficePreviewService.needConvert(ext) || "pdf".equals(ext)) {
            out.put("convertible", true);
            out.put("previewUrl", "/api/media/work/" + id + "/preview?t=" + tickets.issue("work", id, "preview"));
        } else {
            out.put("convertible", false);
        }
        return R.ok(out);
    }

    // ==================== 素材原件 ====================

    @GetMapping("/material/{id}/content")
    public void content(@PathVariable long id,
                        @RequestParam(required = false) String t,
                        @RequestParam(required = false) String dl,
                        HttpServletRequest req,
                        HttpServletResponse resp) throws IOException {
        tickets.verify(t, "material", id, "content");
        Map<String, Object> m = materialMapper.selectDetailById(id);
        if (m == null) throw new BizException(BizCode.NOT_FOUND, "素材不存在");
        String objectKey = String.valueOf(m.get("fileUrl"));
        String fileName = baseName(objectKey);
        String ext = extOf(fileName);
        streamObject(objectKey, fileName, mimeOf(ext, String.valueOf(m.get("fileType"))),
                req, resp, "1".equals(dl));
    }

    // ==================== 素材 PDF 预览 ====================

    @GetMapping("/material/{id}/preview")
    public void materialPreview(@PathVariable long id,
                                @RequestParam(required = false) String t,
                                HttpServletResponse resp) throws IOException {
        tickets.verify(t, "material", id, "preview");
        Map<String, Object> m = materialMapper.selectDetailById(id);
        if (m == null) throw new BizException(BizCode.NOT_FOUND, "素材不存在");
        String objectKey = String.valueOf(m.get("fileUrl"));
        String fileName = baseName(objectKey);
        String ext = extOf(fileName);

        if ("pdf".equals(ext)) {
            streamObject(objectKey, fileName, "application/pdf", null, resp, false);
            return;
        }
        if (!OfficePreviewService.needConvert(ext)) {
            throw new BizException(BizCode.PARAM_ERROR, "该类型无需 PDF 预览");
        }
        Path pdf = office.fromStream(storage.openStream(objectKey, -1, -1), fileName, "m" + id);
        writePdf(pdf, resp);
    }

    // ==================== 作品讲义预览 ====================

    @GetMapping("/work/{id}/preview")
    public void workPreview(@PathVariable long id,
                            @RequestParam(required = false) String t,
                            HttpServletResponse resp) throws IOException {
        tickets.verify(t, "work", id, "preview");
        CreationWork w = workMapper.selectById(id);
        if (w == null) throw new BizException(BizCode.NOT_FOUND, "作品不存在");
        if (w.getPptUrl() == null || w.getPptUrl().isBlank()) {
            throw new BizException(BizCode.NOT_FOUND, "该作品没有讲义文件");
        }
        String rel = w.getPptUrl().replaceFirst("^/uploads/", "");
        Path local = publicRoot.resolve("uploads").resolve(rel).normalize();
        if (!local.startsWith(publicRoot.resolve("uploads"))) {
            throw new BizException(BizCode.FORBIDDEN, "非法路径");
        }
        if (!Files.exists(local)) throw new BizException(BizCode.NOT_FOUND, "讲义文件不存在");
        String ext = extOf(local.getFileName().toString());
        if ("pdf".equals(ext)) {
            writePdf(local, resp);
        } else {
            writePdf(office.fromFile(local, "w" + id), resp);
        }
    }

    // ==================== 教材浏览 ====================

    /** 教材票据：教材 file_url 指向 MinIO 对象（部分历史教材为空/失效，自动回退来源素材原件） */
    @GetMapping("/textbook/{id}/tickets")
    @PreAuthorize("@ss.hasPerm('teach:all') or @ss.hasPerm('textbook:publish') or @ss.hasPerm('learn:study')")
    public R<Map<String, Object>> textbookTickets(@PathVariable long id) {
        Textbook tb = textbookMapper.selectById(id);
        if (tb == null || Integer.valueOf(1).equals(tb.getIsDeleted())) {
            throw new BizException(BizCode.NOT_FOUND, "教材不存在");
        }
        Source src = resolveTextbookSource(tb);

        Map<String, Object> out = new LinkedHashMap<>();
        out.put("textbookId", id);
        out.put("title", tb.getTitle());
        out.put("contentType", tb.getContentType());
        if (src == null) {
            out.put("hasFile", false);
            out.put("convertible", false);
            out.put("ext", "");
            return R.ok(out);
        }
        String ext = extOf(src.fileName());
        out.put("hasFile", true);
        out.put("fileName", src.fileName());
        out.put("ext", ext);
        out.put("mime", mimeOf(ext, tb.getContentType()));
        out.put("source", src.fromMaterial() ? "material" : "self");
        out.put("sourceMaterialId", tb.getSourceMaterialId());
        out.put("contentUrl", "/api/media/textbook/" + id + "/content?t=" + tickets.issue("textbook", id, "content"));
        if (OfficePreviewService.needConvert(ext) || "pdf".equals(ext)) {
            out.put("convertible", true);
            out.put("previewUrl", "/api/media/textbook/" + id + "/preview?t=" + tickets.issue("textbook", id, "preview"));
        } else {
            out.put("convertible", false);
        }
        return R.ok(out);
    }

    @GetMapping("/textbook/{id}/content")
    public void textbookContent(@PathVariable long id,
                                @RequestParam(required = false) String t,
                                @RequestParam(required = false) String dl,
                                HttpServletRequest req,
                                HttpServletResponse resp) throws IOException {
        tickets.verify(t, "textbook", id, "content");
        Textbook tb = textbookMapper.selectById(id);
        if (tb == null) throw new BizException(BizCode.NOT_FOUND, "教材不存在");
        Source src = resolveTextbookSource(tb);
        if (src == null) throw new BizException(BizCode.NOT_FOUND, "该教材还没有可浏览的原件");
        String ext = extOf(src.fileName());
        if (src.hasObject()) {
            streamObject(src.objectKey(), src.fileName(), mimeOf(ext, tb.getContentType()), req, resp, "1".equals(dl));
        } else {
            streamLocal(src.localFile(), src.fileName(), mimeOf(ext, tb.getContentType()), req, resp, "1".equals(dl));
        }
    }

    @GetMapping("/textbook/{id}/preview")
    public void textbookPreview(@PathVariable long id,
                                @RequestParam(required = false) String t,
                                HttpServletResponse resp) throws IOException {
        tickets.verify(t, "textbook", id, "preview");
        Textbook tb = textbookMapper.selectById(id);
        if (tb == null) throw new BizException(BizCode.NOT_FOUND, "教材不存在");
        Source src = resolveTextbookSource(tb);
        if (src == null) throw new BizException(BizCode.NOT_FOUND, "该教材还没有可浏览的原件");
        String ext = extOf(src.fileName());
        if ("pdf".equals(ext)) {
            if (src.hasObject()) {
                streamObject(src.objectKey(), src.fileName(), "application/pdf", null, resp, false);
            } else {
                writePdf(src.localFile(), resp);
            }
            return;
        }
        if (!OfficePreviewService.needConvert(ext)) {
            throw new BizException(BizCode.PARAM_ERROR, "该类型无需 PDF 预览");
        }
        Path pdf = src.hasObject()
                ? office.fromStream(storage.openStream(src.objectKey(), -1, -1), src.fileName(), "tb" + id)
                : office.fromFile(src.localFile(), "tb" + id);
        writePdf(pdf, resp);
    }

    /**
     * 教材原件定位：① textbook.file_url 的 MinIO 对象 → ② /uploads 本地静态文件 → ③ 来源素材原件。
     * 历史教材的 file_url 有虚构路径，按顺序探测可避免「点开一片空白」。
     */
    private Source resolveTextbookSource(Textbook tb) {
        String url = tb.getFileUrl();
        if (url != null && !url.isBlank()) {
            String clean = url.split("\\?")[0];
            if (clean.startsWith("/uploads/")) {
                Path local = publicRoot.resolve("uploads")
                        .resolve(clean.replaceFirst("^/uploads/", "")).normalize();
                if (local.startsWith(publicRoot.resolve("uploads")) && Files.exists(local)) {
                    return new Source(null, local, local.getFileName().toString(), false);
                }
            } else if (storage.exists(clean)) {
                return new Source(clean, null, baseName(clean), false);
            }
        }
        Long mid = tb.getSourceMaterialId();
        if (mid != null) {
            Map<String, Object> m = materialMapper.selectDetailById(mid);
            if (m != null) {
                String key = String.valueOf(m.get("fileUrl"));
                if (key != null && !"null".equals(key) && storage.exists(key)) {
                    return new Source(key, null, baseName(key), true);
                }
            }
        }
        return null;
    }

    /** 教材原件来源：MinIO 对象键或本地文件，二者其一；fallbackToMaterial 标记是否回退到了来源素材 */
    private record Source(String objectKey, Path localFile, String fileName, boolean fallbackToMaterial) {
        boolean hasObject() { return objectKey != null; }
        boolean fromMaterial() { return fallbackToMaterial; }
    }


    // ==================== 教师课件浏览 ====================

    /** 课件票据 */
    @GetMapping("/courseware/{id}/tickets")
    @PreAuthorize("@ss.hasPerm('teach:all') or @ss.hasPerm('textbook:publish')")
    public R<Map<String, Object>> coursewareTickets(@PathVariable long id) {
        TeachCourseware cw = requireCourseware(id);
        String ext = cw.getFileExt() == null ? extOf(cw.getFileName()) : cw.getFileExt();
        Map<String, Object> out = new LinkedHashMap<>();
        out.put("coursewareId", id);
        out.put("title", cw.getTitle());
        out.put("fileName", cw.getFileName());
        out.put("ext", ext);
        out.put("mime", mimeOf(ext, cw.getContentType()));
        out.put("size", cw.getFileSize());
        if (!storage.exists(cw.getObjectKey())) {
            out.put("hasFile", false);
            out.put("convertible", false);
            out.put("reason", "课件原件已丢失，请重新上传");
            return R.ok(out);
        }
        out.put("hasFile", true);
        out.put("contentUrl", "/api/media/courseware/" + id + "/content?t=" + tickets.issue("courseware", id, "content"));
        if (OfficePreviewService.needConvert(ext)) {
            out.put("convertible", true);
            out.put("previewUrl", "/api/media/courseware/" + id + "/preview?t=" + tickets.issue("courseware", id, "preview"));
        } else {
            out.put("convertible", false);
        }
        return R.ok(out);
    }

    @GetMapping("/courseware/{id}/content")
    public void coursewareContent(@PathVariable long id,
                                  @RequestParam(required = false) String t,
                                  @RequestParam(required = false) String dl,
                                  HttpServletRequest req,
                                  HttpServletResponse resp) throws IOException {
        tickets.verify(t, "courseware", id, "content");
        TeachCourseware cw = requireCourseware(id);
        String ext = cw.getFileExt() == null ? extOf(cw.getFileName()) : cw.getFileExt();
        streamObject(cw.getObjectKey(), cw.getFileName(), mimeOf(ext, cw.getContentType()), req, resp, "1".equals(dl));
    }

    @GetMapping("/courseware/{id}/preview")
    public void coursewarePreview(@PathVariable long id,
                                  @RequestParam(required = false) String t,
                                  HttpServletResponse resp) throws IOException {
        tickets.verify(t, "courseware", id, "preview");
        TeachCourseware cw = requireCourseware(id);
        String ext = cw.getFileExt() == null ? extOf(cw.getFileName()) : cw.getFileExt();
        if ("pdf".equals(ext)) {
            streamObject(cw.getObjectKey(), cw.getFileName(), "application/pdf", null, resp, false);
            return;
        }
        if (!OfficePreviewService.needConvert(ext)) {
            throw new BizException(BizCode.PARAM_ERROR, "该类型无需 PDF 预览");
        }
        Path pdf = office.fromStream(storage.openStream(cw.getObjectKey(), -1, -1), cw.getFileName(), "cw" + id);
        writePdf(pdf, resp);
    }

    /** 课件读取 + 权限（本人或教材发布权限） */
    private TeachCourseware requireCourseware(long id) {
        TeachCourseware cw = coursewareMapper.selectById(id);
        if (cw == null || Integer.valueOf(1).equals(cw.getIsDeleted())) {
            throw new BizException(BizCode.NOT_FOUND, "课件不存在");
        }
        return cw;
    }

        // ==================== 公共方法 ====================

    private Map<String, Object> requireMaterial(long id) {
        Map<String, Object> m = materialMapper.selectDetailById(id);
        if (m == null) throw new BizException(BizCode.NOT_FOUND, "素材不存在");
        Object creator = m.get("creator");
        boolean owner = creator != null && ((Number) creator).longValue() == Ss.currentUserId();
        if (!owner && !permissionService.hasPerm(Ss.currentUserId(), "material:audit")) {
            throw new BizException(BizCode.FORBIDDEN, "无权浏览他人素材");
        }
        return m;
    }

    /** 支持 HTTP Range 的对象流式输出（视频/音频可拖动进度条） */
    private void streamObject(String objectKey, String fileName, String mime,
                              HttpServletRequest req, HttpServletResponse resp, boolean download) throws IOException {
        long size;
        try {
            size = storage.stat(objectKey).size();
        } catch (Exception e) {
            throw new BizException(BizCode.NOT_FOUND, "素材原件不存在，可能已损坏或未同步");
        }

        long start = 0;
        long end = size - 1;
        boolean partial = false;
        String range = req == null ? null : req.getHeader("Range");
        if (range != null && range.startsWith("bytes=")) {
            String spec = range.substring(6).split(",")[0].trim();
            int dash = spec.indexOf('-');
            try {
                if (dash > 0) {
                    start = Long.parseLong(spec.substring(0, dash));
                    if (dash < spec.length() - 1) end = Long.parseLong(spec.substring(dash + 1));
                } else if (dash == 0 && spec.length() > 1) {
                    long tail = Long.parseLong(spec.substring(1));
                    start = Math.max(0, size - tail);
                }
                end = Math.min(end, size - 1);
                if (start > end || start < 0) {
                    resp.setStatus(416);
                    resp.setHeader("Content-Range", "bytes */" + size);
                    return;
                }
                partial = true;
            } catch (NumberFormatException e) {
                start = 0;
                end = size - 1;
                partial = false;
            }
        }

        long len = end - start + 1;
        resp.setStatus(partial ? 206 : 200);
        resp.setContentType(mime);
        resp.setHeader("Accept-Ranges", "bytes");
        resp.setHeader("Content-Length", String.valueOf(len));
        resp.setHeader("Cache-Control", "private, max-age=600");
        if (partial) resp.setHeader("Content-Range", "bytes " + start + "-" + end + "/" + size);
        resp.setHeader("Content-Disposition",
                (download ? "attachment" : "inline") + "; filename*=UTF-8''" + encode(fileName));

        try (InputStream in = storage.openStream(objectKey, start, len);
             OutputStream out = resp.getOutputStream()) {
            byte[] buf = new byte[64 * 1024];
            long sent = 0;
            int n;
            while (sent < len && (n = in.read(buf, 0, (int) Math.min(buf.length, len - sent))) > 0) {
                out.write(buf, 0, n);
                sent += n;
            }
            out.flush();
        } catch (IOException e) {
            // 浏览器中途取消（拖动进度条）属正常，不打断日志
            if (!"Broken pipe".equalsIgnoreCase(e.getMessage())) {
                throw e;
            }
        }
    }

    /** 本地文件流式输出（教材原件的本地副本，支持 Range） */
    private void streamLocal(Path file, String fileName, String mime,
                             HttpServletRequest req, HttpServletResponse resp, boolean download) throws IOException {
        long size = Files.size(file);
        long start = 0;
        long end = size - 1;
        boolean partial = false;
        String range = req == null ? null : req.getHeader("Range");
        if (range != null && range.startsWith("bytes=")) {
            String spec = range.substring(6).split(",")[0].trim();
            int dash = spec.indexOf('-');
            try {
                if (dash > 0) {
                    start = Long.parseLong(spec.substring(0, dash));
                    if (dash < spec.length() - 1) end = Long.parseLong(spec.substring(dash + 1));
                }
                end = Math.min(end, size - 1);
                if (start > end || start < 0) {
                    resp.setStatus(416);
                    resp.setHeader("Content-Range", "bytes */" + size);
                    return;
                }
                partial = true;
            } catch (NumberFormatException e) {
                start = 0;
                end = size - 1;
                partial = false;
            }
        }
        long len = end - start + 1;
        resp.setStatus(partial ? 206 : 200);
        resp.setContentType(mime);
        resp.setHeader("Accept-Ranges", "bytes");
        resp.setHeader("Content-Length", String.valueOf(len));
        resp.setHeader("Cache-Control", "private, max-age=600");
        if (partial) resp.setHeader("Content-Range", "bytes " + start + "-" + end + "/" + size);
        resp.setHeader("Content-Disposition",
                (download ? "attachment" : "inline") + "; filename*=UTF-8''" + encode(fileName));
        try (var raf = new java.io.RandomAccessFile(file.toFile(), "r");
             OutputStream out = resp.getOutputStream()) {
            raf.seek(start);
            byte[] buf = new byte[64 * 1024];
            long sent = 0;
            int n;
            while (sent < len && (n = raf.read(buf, 0, (int) Math.min(buf.length, len - sent))) > 0) {
                out.write(buf, 0, n);
                sent += n;
            }
            out.flush();
        } catch (IOException e) {
            if (!"Broken pipe".equalsIgnoreCase(e.getMessage())) throw e;
        }
    }

    private void writePdf(Path pdf, HttpServletResponse resp) throws IOException {
        byte[] bytes = Files.readAllBytes(pdf);
        resp.setContentType("application/pdf");
        resp.setHeader("Content-Length", String.valueOf(bytes.length));
        resp.setHeader("Cache-Control", "private, max-age=600");
        resp.setHeader("Content-Disposition", "inline; filename=\"preview.pdf\"");
        try (OutputStream out = resp.getOutputStream()) {
            out.write(bytes);
        }
    }

    private static String encode(String name) {
        return URLEncoder.encode(name == null ? "file" : name, StandardCharsets.UTF_8).replace("+", "%20");
    }

    private static String baseName(String url) {
        if (url == null) return "";
        String s = url;
        int q = s.indexOf('?');
        if (q >= 0) s = s.substring(0, q);
        int slash = s.lastIndexOf('/');
        return slash >= 0 ? s.substring(slash + 1) : s;
    }

    static String extOf(String fileName) {
        int i = fileName == null ? -1 : fileName.lastIndexOf('.');
        return i < 0 ? "" : fileName.substring(i + 1).toLowerCase(Locale.ROOT);
    }

    /** 扩展名优先，识别不出再看 material.fileType */
    static String mimeOf(String ext, String fileType) {
        String byExt = switch (ext) {
            case "pdf" -> "application/pdf";
            case "png" -> "image/png";
            case "jpg", "jpeg" -> "image/jpeg";
            case "webp" -> "image/webp";
            case "gif" -> "image/gif";
            case "bmp" -> "image/bmp";
            case "svg" -> "image/svg+xml";
            case "mp4" -> "video/mp4";
            case "webm" -> "video/webm";
            case "mov" -> "video/quicktime";
            case "mkv" -> "video/x-matroska";
            case "mp3" -> "audio/mpeg";
            case "wav" -> "audio/wav";
            case "m4a" -> "audio/mp4";
            case "aac" -> "audio/aac";
            case "ogg" -> "audio/ogg";
            case "txt" -> "text/plain; charset=utf-8";
            case "md" -> "text/markdown; charset=utf-8";
            case "srt" -> "text/plain; charset=utf-8";
            case "json" -> "application/json; charset=utf-8";
            case "ppt" -> "application/vnd.ms-powerpoint";
            case "pptx" -> "application/vnd.openxmlformats-officedocument.presentationml.presentation";
            case "doc" -> "application/msword";
            case "docx" -> "application/vnd.openxmlformats-officedocument.wordprocessingml.document";
            default -> null;
        };
        if (byExt != null) return byExt;
        return switch (fileType == null ? "" : fileType) {
            case "img" -> "image/jpeg";
            case "video" -> "video/mp4";
            case "audio" -> "audio/mpeg";
            case "pdf" -> "application/pdf";
            default -> "application/octet-stream";
        };
    }
}
