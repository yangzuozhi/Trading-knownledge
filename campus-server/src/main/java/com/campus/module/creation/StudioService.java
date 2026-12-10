package com.campus.module.creation;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.campus.common.BizCode;
import com.campus.common.BizException;
import com.campus.module.material.RawMaterial;
import com.campus.module.material.RawMaterialMapper;
import com.campus.module.material.StorageClient;
import com.fasterxml.jackson.databind.JsonNode;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;

import java.nio.file.Files;
import java.nio.file.Path;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.atomic.AtomicLong;

/**
 * 创作工坊：素材 → 逐页演说词 → 配音 → 自动播放视频 / 整段音频 / 讲义 PPT。
 * 支持三类源文档：
 * <ul>
 *   <li>PPT —— 保留原页面，逐页配演说词并配音，合成自动播放视频</li>
 *   <li>Word —— 按段落切分配音（原文作演说词）；或重排为 16:9 讲义 PPT 再配音</li>
 *   <li>PDF —— 自动识别原稿形态：横版幻灯片按页拆解，竖版文档按段落拆解</li>
 * </ul>
 */
@Service
public class StudioService {

    private static final Logger log = LoggerFactory.getLogger(StudioService.class);
    private static final DateTimeFormatter NO_FMT = DateTimeFormatter.ofPattern("yyyyMMddHHmmss");

    /** 音色清单（与引擎 edge-tts 对齐） */
    public static List<Map<String, Object>> voiceOptions() {
        List<Map<String, Object>> list = new ArrayList<>();
        list.add(Map.of("id", "zh-CN-YunxiNeural", "name", "云希 · 青年男声", "gender", "男", "tag", "亲和讲解", "desc", "语速适中，适合课程讲授与产品介绍"));
        list.add(Map.of("id", "zh-CN-XiaoxiaoNeural", "name", "晓晓 · 温柔女声", "gender", "女", "tag", "温润", "desc", "自然柔和，适合知识科普与通识内容"));
        list.add(Map.of("id", "zh-CN-YunjianNeural", "name", "云健 · 浑厚男声", "gender", "男", "tag", "解说", "desc", "低沉有力，适合纪录片式旁白"));
        list.add(Map.of("id", "zh-CN-XiaoyiNeural", "name", "晓伊 · 活泼女声", "gender", "女", "tag", "轻快", "desc", "明快亲切，适合运营与活动类内容"));
        list.add(Map.of("id", "zh-CN-YunyangNeural", "name", "云扬 · 新闻男声", "gender", "男", "tag", "播报", "desc", "字正腔圆，适合政策解读"));
        list.add(Map.of("id", "zh-CN-XiaochenNeural", "name", "晓辰 · 知性女声", "gender", "女", "tag", "知性", "desc", "从容沉稳，适合商业分析"));
        return list;
    }

    private final CreationWorkMapper workMapper;
    private final CreationSegmentMapper segmentMapper;
    private final RawMaterialMapper materialMapper;
    private final StorageClient storage;
    private final CreationEngineClient engine;

    /** 产物根目录（nginx 静态目录，公网可直接访问） */
    private final String storageRoot;
    private final String pythonBin;
    private final String engineDir;

    /** 单线程串行执行，避免多任务挤占 CPU 导致超时 */
    private final ExecutorService executor = Executors.newSingleThreadExecutor(r -> {
        Thread t = new Thread(r, "creation-worker");
        t.setDaemon(true);
        return t;
    });

    public StudioService(CreationWorkMapper workMapper, CreationSegmentMapper segmentMapper,
                           RawMaterialMapper materialMapper, StorageClient storage,
                           CreationEngineClient engine,
                           @Value("${campus.creation.storage-root:/workspace/campus-platform/campus-web/admin-web/public/uploads/creation}") String storageRoot,
                           @Value("${campus.creation.python:/root/.pyenv/versions/3.11.1/bin/python3}") String pythonBin,
                           @Value("${campus.creation.engine-dir:/workspace/campus-platform/engine}") String engineDir) {
        this.workMapper = workMapper;
        this.segmentMapper = segmentMapper;
        this.materialMapper = materialMapper;
        this.storage = storage;
        this.engine = engine;
        this.storageRoot = storageRoot;
        this.pythonBin = pythonBin;
        this.engineDir = engineDir;
    }

    // ------------------------------------------------------------ 查询
    public Page<CreationWork> list(long page, long size, String keyword, String status) {
        return workMapper.selectPage(Page.of(page, size),
                new com.baomidou.mybatisplus.core.conditions.query.QueryWrapper<CreationWork>()
                        .eq("is_deleted", 0)
                        .like(keyword != null && !keyword.isBlank(), "title", keyword)
                        .eq(status != null && !status.isBlank(), "status", status)
                        .orderByDesc("id"));
    }

    public Map<String, Object> detail(long id) {
        CreationWork w = mustGet(id);
        List<CreationSegment> segs = segmentMapper.selectList(
                new LambdaQueryWrapper<CreationSegment>()
                        .eq(CreationSegment::getWorkId, id)
                        .orderByAsc(CreationSegment::getPageNo));
        Map<String, Object> data = new HashMap<>();
        data.put("work", w);
        data.put("segments", segs);
        return data;
    }

    // ------------------------------------------------------------ 创建
    public CreationWork create(long userId, long materialId, String renderMode, String scriptSource,
                               String voice, String rate, boolean wantVideo, boolean wantAudio, boolean wantPpt) {
        RawMaterial m = materialMapper.selectById(materialId);
        if (m == null) {
            throw new BizException(BizCode.NOT_FOUND, "素材不存在");
        }
        String type = normalizeType(m.getFileType(), m.getFileUrl());
        if (type == null) {
            throw new BizException(BizCode.PARAM_ERROR, "该素材不是可创作的类型（支持 PPT / Word / PDF / 视频）");
        }
        boolean isVideo = "video".equals(type);
        CreationWork w = CreationWork.builder()
                .workNo("CW" + LocalDateTime.now().format(NO_FMT)
                        + String.format("%03d", COUNTER.incrementAndGet() % 1000))
                .materialId(materialId)
                .materialTitle(m.getTitle())
                .title(m.getTitle())
                .sourceType(type)
                .renderMode(isVideo ? "SLIDES"
                        : ("SLIDES".equals(renderMode) ? "SLIDES" : "ORIGINAL"))
                .scriptSource("ORIGINAL".equals(scriptSource) ? "ORIGINAL" : "GENERATED")
                .voice(voice == null || voice.isBlank() ? "zh-CN-YunxiNeural" : voice)
                .rate(rate == null || rate.isBlank() ? "+0%" : rate)
                .wantVideo(isVideo ? 0 : (wantVideo ? 1 : 0))
                .wantAudio(isVideo ? 0 : (wantAudio ? 1 : 0))
                .wantPpt(wantPpt ? 1 : 0)
                .status("PENDING")
                .progress(0)
                .stageText("排队中…")
                .creator(userId)
                .build();
        workMapper.insert(w);
        submit(w);
        return w;
    }

    private static final AtomicLong COUNTER = new AtomicLong();

    public CreationWork retry(long id) {
        CreationWork w = mustGet(id);
        w.setStatus("PENDING");
        w.setProgress(0);
        w.setErrorMsg(null);
        w.setStageText("重新排队…");
        workMapper.updateById(w);
        submit(w);
        return w;
    }

    public void delete(long id) {
        CreationWork w = mustGet(id);
        w.setIsDeleted(1);
        workMapper.updateById(w);
        try {
            Path dir = Path.of(storageRoot, String.valueOf(id));
            if (Files.exists(dir)) {
                try (var walk = Files.walk(dir)) {
                    walk.sorted(java.util.Comparator.reverseOrder()).forEach(p -> p.toFile().delete());
                }
            }
        } catch (Exception ignored) {
        }
    }

    // ------------------------------------------------------------ 预览解析
    public Map<String, Object> preview(long materialId) {
        RawMaterial m = materialMapper.selectById(materialId);
        if (m == null) {
            throw new BizException(BizCode.NOT_FOUND, "素材不存在");
        }
        String type = normalizeType(m.getFileType(), m.getFileUrl());
        if (type == null) {
            throw new BizException(BizCode.PARAM_ERROR, "仅支持 PPT / Word / PDF / 视频四类素材");
        }
        Path local = downloadSource(m, 0);
        Map<String, Object> data = new HashMap<>();
        data.put("materialId", materialId);
        data.put("materialTitle", m.getTitle());
        data.put("sourceType", type);

        // 视频：只读容器元信息，秒回（语音识别放到创作执行阶段）
        if ("video".equals(type)) {
            JsonNode probe = engine.probe(local);
            if (probe == null) {
                throw new BizException(BizCode.ILLEGAL_STATE, "视频读取失败，请确认文件未损坏");
            }
            data.put("docKind", probe.path("docKind").asText("VIDEO"));
            data.put("detected", probe.path("detected").asText());
            data.put("reason", probe.path("reason").asText());
            data.put("pageCount", 0);
            data.put("duration", probe.path("duration").asDouble(0));
            data.put("hasAudio", probe.path("hasAudio").asBoolean(false));
            data.put("pages", List.of());
            return data;
        }

        JsonNode parsed = engine.parse(local, type);
        if (parsed == null) {
            throw new BizException(BizCode.ILLEGAL_STATE, "文档解析失败，请确认文件未损坏");
        }
        data.put("docKind", parsed.path("docKind").asText());
        data.put("detected", parsed.path("detected").asText());
        data.put("reason", parsed.path("reason").asText());
        data.put("pageCount", parsed.path("pageCount").asInt());
        List<Map<String, Object>> pages = new ArrayList<>();
        for (JsonNode pg : parsed.path("pages")) {
            Map<String, Object> p = new HashMap<>();
            p.put("no", pg.path("no").asInt());
            p.put("title", pg.path("title").asText());
            p.put("chars", pg.path("chars").asInt());
            List<String> bullets = new ArrayList<>();
            pg.path("bullets").forEach(b -> bullets.add(b.asText()));
            p.put("bullets", bullets);
            pages.add(p);
        }
        data.put("pages", pages);
        return data;
    }

    // ------------------------------------------------------------ 执行
    private void submit(CreationWork w) {
        executor.submit(() -> {
            try {
                run(w.getId());
            } catch (Exception e) {
                log.error("创作任务 {} 执行异常", w.getId(), e);
                fail(w.getId(), e.getMessage());
            }
        });
    }

    private void run(long id) {
        CreationWork w = workMapper.selectById(id);
        if (w == null) {
            return;
        }
        try {
            RawMaterial m = materialMapper.selectById(w.getMaterialId());
            Path outDir = Path.of(storageRoot, String.valueOf(id));
            if (Files.exists(outDir)) {
                try (var walk = Files.walk(outDir)) {
                    walk.sorted(java.util.Comparator.reverseOrder()).forEach(p -> p.toFile().delete());
                }
            }
            Files.createDirectories(outDir);
            Path src = downloadSource(m, id);

            w.setStatus("RUNNING");
            w.setProgress(2);
            w.setStageText("准备素材原件…");
            workMapper.updateById(w);

            Map<String, Object> job = new HashMap<>();
            job.put("workId", id);
            job.put("srcFile", src.toString());
            job.put("srcType", w.getSourceType());
            job.put("title", w.getTitle());
            job.put("topic", w.getMaterialTitle());
            job.put("renderMode", w.getRenderMode());
            job.put("scriptSource", w.getScriptSource());
            job.put("voice", w.getVoice());
            job.put("rate", w.getRate());
            job.put("wantVideo", w.getWantVideo() != null && w.getWantVideo() == 1);
            job.put("wantAudio", w.getWantAudio() != null && w.getWantAudio() == 1);
            job.put("wantPpt", w.getWantPpt() != null && w.getWantPpt() == 1);
            job.put("outDir", outDir.toString());
            job.put("urlPrefix", "/uploads/creation/" + id);

            JsonNode result = engine.build(job, evt -> onProgress(id, evt));
            if (result == null) {
                fail(id, "引擎执行失败，请查看服务日志");
                return;
            }

            w.setStatus("SUCCESS");
            w.setProgress(100);
            w.setStageText("创作完成");
            w.setDocKind(result.path("docKind").asText(null));
            w.setDetected(result.path("detected").asText(null));
            w.setPageCount(result.path("pageCount").asInt(0));
            w.setDurationSec(result.path("durationSec").asInt(0));
            w.setVideoUrl(textOrNull(result, "videoUrl"));
            w.setAudioUrl(textOrNull(result, "audioUrl"));
            w.setPptUrl(textOrNull(result, "pptUrl"));
            w.setTranscriptUrl(textOrNull(result, "transcriptUrl"));
            w.setSummary(textOrNull(result, "summary"));
            JsonNode kws = result.path("keywords");
            if (kws.isArray() && kws.size() > 0) {
                List<String> kw = new ArrayList<>();
                kws.forEach(k -> kw.add(k.asText()));
                w.setKeywords(String.join(",", kw));
            }
            w.setCoverUrl(textOrNull(result, "coverUrl"));
            workMapper.updateById(w);

            // 分段落库
            segmentMapper.delete(new LambdaQueryWrapper<CreationSegment>().eq(CreationSegment::getWorkId, id));
            for (JsonNode sg : result.path("segments")) {
                CreationSegment s = CreationSegment.builder()
                        .workId(id)
                        .pageNo(sg.path("no").asInt())
                        .title(textOrNull(sg, "title"))
                        .script(textOrNull(sg, "script"))
                        .audioUrl(textOrNull(sg, "audioUrl"))
                        .imageUrl(textOrNull(sg, "imageUrl"))
                        .durationMs(sg.path("durationMs").asInt(0))
                        .build();
                segmentMapper.insert(s);
            }
            log.info("创作任务 {} 完成：{} 页 / {} 秒", id, w.getPageCount(), w.getDurationSec());
        } catch (Exception e) {
            log.error("创作任务 {} 失败", id, e);
            fail(id, e.getMessage());
        }
    }

    private void onProgress(long id, Map<String, Object> evt) {
        String stage = String.valueOf(evt.get("stage"));
        int progress = ((Number) evt.getOrDefault("progress", 0)).intValue();
        String text = String.valueOf(evt.getOrDefault("text", ""));
        CreationWork patch = new CreationWork();
        patch.setId(id);
        patch.setProgress(progress);
        patch.setStageText(emojiless(stage) + " " + text);
        if ("ERROR".equals(stage)) {
            patch.setStatus("FAILED");
            patch.setErrorMsg(text);
        }
        try {
            workMapper.updateById(patch);
        } catch (Exception ignored) {
        }
    }

    private String emojiless(String stage) {
        return switch (stage) {
            case "PARSING" -> "[识别]";
            case "SCRIPT" -> "[演说词]";
            case "TTS" -> "[配音]";
            case "RENDER" -> "[画面]";
            case "VIDEO" -> "[视频]";
            case "AUDIO" -> "[音频]";
            case "ASR" -> "[语音识别]";
            case "OUTLINE" -> "[提炼]";
            case "PPT" -> "[PPT]";
            case "DONE" -> "[完成]";
            case "ERROR" -> "[失败]";
            default -> "";
        };
    }

    private void fail(long id, String msg) {
        CreationWork patch = workMapper.selectById(id);
        if (patch == null) {
            return;
        }
        patch.setStatus("FAILED");
        patch.setErrorMsg(msg == null ? "未知错误" : msg.substring(0, Math.min(msg.length(), 480)));
        patch.setStageText("创作失败");
        workMapper.updateById(patch);
    }

    // ------------------------------------------------------------ 辅助
    private Path downloadSource(RawMaterial m, long workId) {
        String ext = extOf(m.getFileUrl(), m.getFileType());
        String name = (workId > 0 ? "src-" + workId : "preview") + "." + ext;
        Path target = workId > 0
                ? Path.of(storageRoot, String.valueOf(workId), name)
                : Path.of(System.getProperty("java.io.tmpdir"), "creation-preview", name);
        return storage.download(m.getFileUrl(), target);
    }

    private String normalizeType(String fileType, String url) {
        String t = (fileType == null ? "" : fileType.toLowerCase());
        if (t.equals("ppt") || t.equals("doc") || t.equals("pdf") || t.equals("video")) {
            return t;
        }
        String lower = (url == null ? "" : url.toLowerCase());
        if (lower.endsWith(".pptx") || lower.endsWith(".ppt")) {
            return "ppt";
        }
        if (lower.endsWith(".docx") || lower.endsWith(".doc")) {
            return "doc";
        }
        if (lower.endsWith(".pdf")) {
            return "pdf";
        }
        if (lower.endsWith(".mp4") || lower.endsWith(".mov") || lower.endsWith(".avi")
                || lower.endsWith(".mkv") || lower.endsWith(".webm") || lower.endsWith(".m4v")
                || lower.endsWith(".flv")) {
            return "video";
        }
        return null;
    }

    private String extOf(String url, String type) {
        String lower = (url == null ? "" : url.toLowerCase());
        if (lower.endsWith(".pptx")) {
            return "pptx";
        }
        if (lower.endsWith(".docx")) {
            return "docx";
        }
        if (lower.endsWith(".pdf")) {
            return "pdf";
        }
        if (lower.endsWith(".ppt")) {
            return "ppt";
        }
        if (lower.endsWith(".doc")) {
            return "doc";
        }
        for (String ext : new String[]{".mp4", ".mov", ".avi", ".mkv", ".webm", ".m4v", ".flv"}) {
            if (lower.endsWith(ext)) {
                return ext.substring(1);
            }
        }
        return switch (type == null ? "" : type.toLowerCase()) {
            case "ppt" -> "pptx";
            case "doc" -> "docx";
            case "video" -> "mp4";
            default -> "pdf";
        };
    }

    private String textOrNull(JsonNode n, String field) {
        String v = n.path(field).asText(null);
        return (v == null || v.isBlank() || "null".equals(v)) ? null : v;
    }

    private CreationWork mustGet(long id) {
        CreationWork w = workMapper.selectById(id);
        if (w == null || w.getIsDeleted() != 0) {
            throw new BizException(BizCode.NOT_FOUND, "作品不存在或已删除");
        }
        return w;
    }
}
