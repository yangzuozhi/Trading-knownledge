package com.campus.module.media;

import com.campus.common.BizCode;
import com.campus.common.BizException;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.amqp.rabbit.core.RabbitTemplate;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Set;
import java.util.concurrent.TimeUnit;

/**
 * 录播后处理（PRD 6.4 / 《录课系统技术方案》§4）：
 * 状态机: PENDING(录制完) -> TRANSCODING -> READY / FAILED
 * Worker 步骤: ffprobe 探测 → FFmpeg 转码 H.264+faststart → HLS 切片（P0 本地进程，P2 拆独立转码集群）。
 */
@Service
public class MediaService {

    private static final Logger log = LoggerFactory.getLogger(MediaService.class);
    public static final Set<String> RECORD_MODES =
            Set.of("screen_only", "screen_camera", "camera_only", "digital_human");

    private final CourseVideoMapper videoMapper;
    private final RabbitTemplate mq;

    @Value("${campus.media.ffmpeg-bin:ffmpeg}")
    private String ffmpegBin;
    @Value("${campus.media.ffprobe-bin:ffprobe}")
    private String ffprobeBin;
    @Value("${campus.media.work-dir:/tmp/campus-media}")
    private String workDir;
    @Value("${campus.media.cdn-base:https://media.campus.local}")
    private String cdnBase;

    public MediaService(CourseVideoMapper v, RabbitTemplate mq) {
        this.videoMapper = v; this.mq = mq;
    }

    /** 登记一条录播（录制端 complete 后调用，record_mode 四值枚举） */
    @Transactional
    public long register(long creatorId, String title, String recordMode,
                         String rawUrl, boolean digitalHuman, Long dhConfigId) {
        return registerWithContext(creatorId, title, recordMode, rawUrl, digitalHuman, dhConfigId,
                null, null, null, null);
    }

    /** 带录制上下文的登记：来源录制会话 / 归档素材库 / 对应教材 / 时长 */
    @Transactional
    public long registerWithContext(long creatorId, String title, String recordMode, String rawUrl,
                                    boolean digitalHuman, Long dhConfigId, Long recordSessionId,
                                    Long libraryId, Long textbookId, Integer duration) {
        if (!RECORD_MODES.contains(recordMode))
            throw new BizException(BizCode.PARAM_ERROR, "非法录制模式: " + recordMode);
        CourseVideo v = CourseVideo.builder()
                .title(title).recordMode(recordMode).rawUrl(rawUrl)
                .isDigitalHuman(digitalHuman ? 1 : 0).dhConfigId(dhConfigId)
                .recordSessionId(recordSessionId).libraryId(libraryId).textbookId(textbookId)
                .duration(duration)
                .auditStatus("PENDING").creator(creatorId).isDeleted(0).build();
        videoMapper.insert(v);
        return v.getId();
    }

    /** 未指定归档库时的兜底库（取第一个未删除的素材库） */
    public Long firstLibraryId() {
        return videoMapper.selectFirstLibraryId();
    }

    /** 同步执行转码流水线（P0；P2 拆 Worker 由 MQ video.uploaded 驱动） */
    @Transactional
    public void transcode(long videoId) {
        CourseVideo v = require(videoId);
        if (!"PENDING".equals(v.getAuditStatus()))
            throw new BizException(BizCode.ILLEGAL_STATE, "视频不在待处理状态: " + v.getAuditStatus());
        v.setAuditStatus("TRANSCODING");
        videoMapper.updateById(v);
        try {
            Path dir = Path.of(workDir, String.valueOf(videoId));
            Files.createDirectories(dir);
            String localRaw = downloadToLocal(v.getRawUrl(), dir);
            int duration = probeDuration(localRaw);
            String mp4 = transcodeMp4(localRaw, dir);
            buildHls(mp4, dir);
            v.setDuration(duration);
            v.setPlayUrl("{\"hls\":\"" + cdnBase + "/" + videoId + "/index.m3u8\",\"mp4\":\""
                    + cdnBase + "/" + videoId + "/video.mp4\"}");
            v.setAuditStatus("READY");
            videoMapper.updateById(v);
            mq.convertAndSend("campus.topic", "video.transcoded", videoId);
        } catch (Exception e) {
            log.error("transcode failed video={}", videoId, e);
            v.setAuditStatus("FAILED");
            videoMapper.updateById(v);
            throw new BizException(BizCode.PARAM_ERROR, "转码失败: " + e.getMessage());
        }
    }

    public CourseVideo detail(long id) { return require(id); }

    private CourseVideo require(long id) {
        CourseVideo v = videoMapper.selectById(id);
        if (v == null || v.getIsDeleted() == 1) throw new BizException(BizCode.NOT_FOUND, "录播不存在: " + id);
        return v;
    }

    /** P0: rawUrl 为 objectKey，按挂载路径读取；P2 改 Worker 拉流 */
    private String downloadToLocal(String objectKey, Path dir) throws IOException, InterruptedException {
        Path local = dir.resolve("raw.mp4");
        if (Files.exists(local)) return local.toString();
        String src = resolveSource(objectKey);
        if (src == null || !Files.exists(Path.of(src)))
            throw new IOException("源文件不存在（演示态可先归档为素材，或补传视频源）: " + objectKey);
        Process p = new ProcessBuilder("cp", src, local.toString())
                .redirectErrorStream(true).start();
        if (!p.waitFor(10, TimeUnit.MINUTES) || p.exitValue() != 0)
            throw new IOException("源文件获取失败: " + objectKey);
        return local.toString();
    }

    /** 源文件解析：支持本地绝对路径、file:// 与 MinIO 挂载根下 objectKey 三种形式 */
    private String resolveSource(String objectKey) {
        if (objectKey == null || objectKey.isBlank()) return null;
        if (objectKey.startsWith("file://")) return objectKey.substring(7);
        if (objectKey.startsWith("/")) return objectKey;
        String root = System.getProperty("campus.media.raw-root",
                System.getenv().getOrDefault("CAMPUS_MEDIA_RAW_ROOT", "/tmp/campus-raw"));
        return root + "/" + objectKey;
    }

    private int probeDuration(String file) throws IOException, InterruptedException {
        Process p = new ProcessBuilder(ffprobeBin, "-v", "error", "-show_entries", "format=duration",
                "-of", "default=noprint_wrappers=1:nokey=1", file).start();
        String out = new String(p.getInputStream().readAllBytes()).trim();
        p.waitFor(1, TimeUnit.MINUTES);
        return (int) Double.parseDouble(out.split("\\s")[0]);
    }

    private String transcodeMp4(String in, Path dir) throws IOException, InterruptedException {
        Path out = dir.resolve("video.mp4");
        run(new ProcessBuilder(ffmpegBin, "-y", "-i", in,
                "-c:v", "libx264", "-preset", "medium", "-crf", "23",
                "-c:a", "aac", "-b:a", "128k", "-movflags", "+faststart", out.toString()));
        return out.toString();
    }

    private void buildHls(String mp4, Path dir) throws IOException, InterruptedException {
        run(new ProcessBuilder(ffmpegBin, "-y", "-i", mp4, "-c", "copy",
                "-hls_time", "6", "-hls_playlist_type", "vod",
                dir.resolve("index.m3u8").toString()));
    }

    private void run(ProcessBuilder pb) throws IOException, InterruptedException {
        pb.redirectErrorStream(true);
        Process p = pb.start();
        String out = new String(p.getInputStream().readAllBytes());
        if (!p.waitFor(60, TimeUnit.MINUTES) || p.exitValue() != 0)
            throw new IOException(out.substring(0, Math.min(out.length(), 500)));
    }
}
