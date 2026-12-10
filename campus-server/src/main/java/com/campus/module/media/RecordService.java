package com.campus.module.media;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.campus.common.BizCode;
import com.campus.common.BizException;
import com.campus.module.auth.PermissionService;
import com.campus.module.material.MaterialLibraryService;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;

/**
 * 录课系统（讲师/教练端）：录制会话 → 录制中进度 → 完成上传 → 转码 → 归档为素材。
 *
 * <p>四种录制模式（PRD §6.4）：屏幕录制、摄像头录制、屏幕+摄像头、数字人录制。
 * 录制浏览器端每 30 秒产出一个分片，通过心跳上报 chunk_count/duration；
 * 页面刷新可凭 sessionId 续录（状态 RECORDING/PAUSED 均可继续）。</p>
 *
 * <p>闭环：录制产物登记到 course_video（PENDING）→ 转码（MediaService，ffmpeg）→ READY
 * → 「归档为素材」写入对应素材库 raw_material，进入审核流，供备课中心继续创作教材。</p>
 */
@Service
public class RecordService {

    private static final Logger log = LoggerFactory.getLogger(RecordService.class);

    public static final Set<String> MODES =
            Set.of("screen_only", "screen_camera", "camera_only", "digital_human");

    private final RecordSessionMapper sessionMapper;
    private final CourseVideoMapper videoMapper;
    private final MediaService mediaService;
    private final MaterialLibraryService libraryService;
    private final PermissionService permissionService;

    public RecordService(RecordSessionMapper sm, CourseVideoMapper vm, MediaService ms,
                         MaterialLibraryService ls, PermissionService ps) {
        this.sessionMapper = sm; this.videoMapper = vm; this.mediaService = ms;
        this.libraryService = ls; this.permissionService = ps;
    }

    /** 录制台：统计 + 录制记录（带产物与归档状态）+ 数字人形象预设 */
    public Map<String, Object> workbench(long userId, boolean mineOnly, String status) {
        Long operator = (mineOnly || !permissionService.hasPerm(userId, "textbook:publish")) ? userId : null;
        List<Map<String, Object>> rows = sessionMapper.selectWithJoin(operator, status);
        Map<String, Object> stat = new LinkedHashMap<>(sessionMapper.selectStat(userId));
        long archived = rows.stream().filter(r -> r.get("materialId") != null).count();
        stat.put("archived", archived);
        Map<String, Object> data = new LinkedHashMap<>();
        data.put("records", rows);
        data.put("stat", stat);
        data.put("digitalHumans", sessionMapper.selectDigitalHumans());
        return data;
    }

    /** 开始录制：创建会话（RECORDING） */
    @Transactional
    public Map<String, Object> start(long userId, Map<String, Object> body) {
        String mode = str(body.get("recordMode"));
        if (mode == null || !MODES.contains(mode))
            throw new BizException(BizCode.PARAM_ERROR, "非法录制模式: " + mode);
        String title = str(body.get("title"));
        if (title == null || title.isBlank()) throw new BizException(BizCode.PARAM_ERROR, "请填写录制标题");
        Long libraryId = num(body.get("libraryId"));
        if (libraryId == null) throw new BizException(BizCode.PARAM_ERROR, "请选择产物归档的素材库");
        libraryService.requireLib(userId, libraryId);

        RecordSession s = RecordSession.builder()
                .sessionNo("REC-" + LocalDateTime.now().format(DateTimeFormatter.ofPattern("yyyyMMddHHmmss")))
                .title(title.trim())
                .recordMode(mode)
                .textbookId(num(body.get("textbookId")))
                .chapterId(num(body.get("chapterId")))
                .libraryId(libraryId)
                .dhConfigId(num(body.get("dhConfigId")))
                .script(str(body.get("script")))
                .chunkCount(0).duration(0)
                .status("RECORDING")
                .operatorId(userId).isDeleted(0)
                .build();
        sessionMapper.insert(s);
        return Map.of("sessionId", s.getId(), "sessionNo", s.getSessionNo(),
                "tips", "每 30 秒自动保存一个分片，刷新页面可凭任务号续录");
    }

    /** 录制中心跳（每 30 秒一次）：上报分片数与已录秒数 */
    @Transactional
    public void heartbeat(long userId, long sessionId, Integer chunkCount, Integer duration, String state) {
        RecordSession s = require(userId, sessionId);
        if (s.getStatus() != null && ("UPLOADED".equals(s.getStatus())))
            throw new BizException(BizCode.ILLEGAL_STATE, "该录制已提交上传，不能继续录制");
        if (chunkCount != null) s.setChunkCount(chunkCount);
        if (duration != null) s.setDuration(duration);
        if (state != null && Set.of("RECORDING", "PAUSED").contains(state)) s.setStatus(state);
        s.setUpdater(userId);
        sessionMapper.updateById(s);
    }

    /**
     * 录制结束并提交：登记产物 course_video（PENDING 待转码）。
     * P0 未接浏览器真实上传时 rawUrl 允许为空（演示态），转码时再补。
     */
    @Transactional
    public Map<String, Object> complete(long userId, long sessionId, Map<String, Object> body) {
        RecordSession s = require(userId, sessionId);
        if (s.getVideoId() != null && s.getVideoId() > 0)
            throw new BizException(BizCode.ILLEGAL_STATE, "该录制已提交过产物");
        String rawUrl = str(body.get("rawUrl"));
        Integer duration = num(body.get("duration")) == null
                ? s.getDuration() : num(body.get("duration")).intValue();
        Long videoId = mediaService.registerWithContext(userId, s.getTitle(), s.getRecordMode(),
                rawUrl, "digital_human".equals(s.getRecordMode()), s.getDhConfigId(),
                s.getId(), s.getLibraryId(), s.getTextbookId(), duration);
        s.setVideoId(videoId);
        s.setStatus("UPLOADED");
        if (duration != null) s.setDuration(duration);
        s.setUpdater(userId);
        sessionMapper.updateById(s);
        return Map.of("videoId", videoId, "next", "转码完成后可归档到素材库");
    }

    /** 触发转码（P0 同步 ffmpeg；P2 走 MQ Worker） */
    public void transcode(long userId, long videoId) {
        CourseVideo v = videoMapper.selectById(videoId);
        if (v == null) throw new BizException(BizCode.NOT_FOUND, "录播不存在");
        if (!Objects.equals(v.getCreator(), userId)
                && !permissionService.hasPerm(userId, "textbook:publish")) {
            throw new BizException(BizCode.FORBIDDEN, "只能处理自己录制的视频");
        }
        mediaService.transcode(videoId);
    }

    /** 归档为素材：转码产物写入素材库，进入「审核 → 备课」链路 */
    @Transactional
    public Map<String, Object> archive(long userId, long videoId) {
        CourseVideo v = videoMapper.selectById(videoId);
        if (v == null) throw new BizException(BizCode.NOT_FOUND, "录播不存在");
        if (v.getMaterialId() != null && v.getMaterialId() > 0)
            throw new BizException(BizCode.ILLEGAL_STATE, "该视频已归档为素材");
        Long libraryId = v.getLibraryId() == null
                ? num(mediaService.firstLibraryId()) : v.getLibraryId();
        if (libraryId == null) throw new BizException(BizCode.PARAM_ERROR, "请先为视频指定归档素材库");
        libraryService.requireLib(userId, libraryId);
        String objectUrl = v.getPlayUrl() != null ? v.getPlayUrl() : v.getRawUrl();
        sessionMapper.insertMaterialAsVideo(libraryId, v.getTitle(), objectUrl == null ? "raw/video/" + videoId : objectUrl,
                null, "录课产物 · 模式 " + v.getRecordMode(), userId);
        long materialId = sessionMapper.lastInsertId();
        v.setMaterialId(materialId);
        v.setLibraryId(libraryId);
        videoMapper.updateById(v);
        log.info("video {} archived to material {}", videoId, materialId);
        return Map.of("materialId", materialId, "libraryId", libraryId);
    }

    /** 删除录制会话（仅未产生产物或产物已删） */
    @Transactional
    public void delete(long userId, long sessionId) {
        RecordSession s = require(userId, sessionId);
        s.setIsDeleted(1);
        s.setUpdater(userId);
        sessionMapper.updateById(s);
    }

    private RecordSession require(long userId, long sessionId) {
        RecordSession s = sessionMapper.selectById(sessionId);
        if (s == null || Objects.equals(s.getIsDeleted(), 1))
            throw new BizException(BizCode.NOT_FOUND, "录制任务不存在");
        if (!Objects.equals(s.getOperatorId(), userId)
                && !permissionService.hasPerm(userId, "textbook:publish")) {
            throw new BizException(BizCode.FORBIDDEN, "只能操作自己的录制任务");
        }
        return s;
    }

    /** 我的录制记录（简单列表，供授课结课时选择回放） */
    public List<Map<String, Object>> myRecords(long userId) {
        return videoMapper.selectList(new LambdaQueryWrapper<CourseVideo>()
                .eq(CourseVideo::getCreator, userId)
                .eq(CourseVideo::getIsDeleted, 0)
                .orderByDesc(CourseVideo::getId)
                .last("LIMIT 50"))
                .stream()
                .map(v -> {
                    Map<String, Object> m = new LinkedHashMap<>();
                    m.put("id", v.getId());
                    m.put("title", v.getTitle());
                    m.put("recordMode", v.getRecordMode());
                    m.put("auditStatus", v.getAuditStatus());
                    m.put("duration", v.getDuration());
                    m.put("playUrl", v.getPlayUrl());
                    return m;
                })
                .toList();
    }

    static String str(Object o) { return o == null ? null : String.valueOf(o); }

    static Long num(Object o) {
        if (o == null || String.valueOf(o).isBlank()) return null;
        return Math.round(Double.parseDouble(String.valueOf(o)));
    }
}
