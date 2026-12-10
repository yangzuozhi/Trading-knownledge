package com.campus.module.teach;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.campus.common.BizCode;
import com.campus.common.BizException;
import com.campus.module.auth.PermissionService;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.Year;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;

/**
 * 授课系统（讲师/教练端）：教学班 → 排课 → 开课 → 结课复盘。
 *
 * <p>业务定位：备课中心产出教材，授课系统把教材"讲出去"——建班、排课、上课、记课堂，
 * 课上录制的视频回流到录课系统与素材库，形成"备课 → 授课 → 录课 → 素材 → 教材"的闭环。</p>
 *
 * <p>权限：讲师/教练（teach:all）可建班排课并管理自己的班；管理员/教研（textbook:publish）可看全部班级。</p>
 */
@Service
public class TeachService {

    private final TeachClassMapper classMapper;
    private final TeachSessionMapper sessionMapper;
    private final PermissionService permissionService;

    public TeachService(TeachClassMapper c, TeachSessionMapper s, PermissionService p) {
        this.classMapper = c; this.sessionMapper = s; this.permissionService = p;
    }

    private boolean canSeeAll(long userId) {
        return permissionService.hasPerm(userId, "textbook:publish");
    }

    // ---------------- 教学班 ----------------

    public Map<String, Object> listClasses(long userId, boolean mineOnly, String status) {
        Long teacherId = (mineOnly || !canSeeAll(userId)) ? userId : null;
        List<Map<String, Object>> rows = classMapper.selectWithStats(teacherId, status);
        long ongoing = rows.stream().filter(r -> "ONGOING".equals(r.get("status"))).count();
        long planning = rows.stream().filter(r -> "PLANNING".equals(r.get("status"))).count();
        return Map.of("records", rows, "total", rows.size(),
                "ongoing", ongoing, "planning", planning,
                "finished", rows.size() - ongoing - planning);
    }

    @Transactional
    public long createClass(long userId, Map<String, Object> body) {
        String name = str(body.get("name"));
        if (name == null || name.isBlank()) throw new BizException(BizCode.PARAM_ERROR, "班级名称不能为空");
        TeachClass c = TeachClass.builder()
                .classCode(nextClassCode())
                .name(name.trim())
                .textbookId(num(body.get("textbookId")))
                .teacherId(num(body.get("teacherId")) == null ? userId : num(body.get("teacherId")))
                .assistantId(num(body.get("assistantId")))
                .startDate(date(body.get("startDate")))
                .endDate(date(body.get("endDate")))
                .capacity(num(body.get("capacity")) == null ? 50 : num(body.get("capacity")).intValue())
                .studentCount(0)
                .status("PLANNING")
                .description(str(body.get("description")))
                .orgId(1L).creator(userId).isDeleted(0)
                .build();
        classMapper.insert(c);
        return c.getId();
    }

    @Transactional
    public void updateClass(long userId, long classId, Map<String, Object> body) {
        TeachClass c = requireClass(userId, classId);
        if (str(body.get("name")) != null && !str(body.get("name")).isBlank()) c.setName(str(body.get("name")).trim());
        if (body.get("textbookId") != null) c.setTextbookId(num(body.get("textbookId")));
        if (body.get("startDate") != null) c.setStartDate(date(body.get("startDate")));
        if (body.get("endDate") != null) c.setEndDate(date(body.get("endDate")));
        if (body.get("capacity") != null) c.setCapacity(num(body.get("capacity")).intValue());
        if (body.get("description") != null) c.setDescription(str(body.get("description")));
        if (str(body.get("status")) != null && !str(body.get("status")).isBlank()) c.setStatus(str(body.get("status")));
        c.setUpdater(userId);
        classMapper.updateById(c);
    }

    @Transactional
    public void deleteClass(long userId, long classId) {
        TeachClass c = requireClass(userId, classId);
        long sessions = sessionMapper.selectCount(new LambdaQueryWrapper<TeachSession>()
                .eq(TeachSession::getClassId, classId)
                .eq(TeachSession::getIsDeleted, 0));
        if (sessions > 0) throw new BizException(BizCode.ILLEGAL_STATE,
                "该班级还有 " + sessions + " 节课，请先删除排课");
        c.setIsDeleted(1);
        c.setUpdater(userId);
        classMapper.updateById(c);
    }

    private TeachClass requireClass(long userId, long classId) {
        TeachClass c = classMapper.selectById(classId);
        if (c == null || Objects.equals(c.getIsDeleted(), 1))
            throw new BizException(BizCode.NOT_FOUND, "班级不存在");
        if (!canSeeAll(userId) && !Objects.equals(c.getTeacherId(), userId)
                && !Objects.equals(c.getCreator(), userId)) {
            throw new BizException(BizCode.FORBIDDEN, "只能管理自己带的班级");
        }
        return c;
    }

    private String nextClassCode() {
        int year = Year.now().getValue();
        int seq = classMapper.countByYear(year) + 1;
        String code = String.format("CLS-%d-%03d", year, seq);
        int guard = 0;
        while (classMapper.selectCount(new LambdaQueryWrapper<TeachClass>()
                .eq(TeachClass::getClassCode, code)) > 0 && guard++ < 100) {
            seq++;
            code = String.format("CLS-%d-%03d", year, seq);
        }
        return code;
    }

    // ---------------- 排课 ----------------

    public List<Map<String, Object>> listSessions(long userId, Long classId, String status, boolean mineOnly) {
        Long teacherId = (mineOnly || !canSeeAll(userId)) ? userId : null;
        return sessionMapper.selectWithJoin(teacherId, classId, status);
    }

    @Transactional
    public long createSession(long userId, Map<String, Object> body) {
        long classId = num(body.get("classId")).longValue();
        TeachClass c = requireClass(userId, classId);
        String title = str(body.get("title"));
        if (title == null || title.isBlank()) throw new BizException(BizCode.PARAM_ERROR, "课题不能为空");
        if (body.get("startTime") == null) throw new BizException(BizCode.PARAM_ERROR, "请选择上课时间");

        long exists = sessionMapper.selectCount(new LambdaQueryWrapper<TeachSession>()
                .eq(TeachSession::getClassId, classId).eq(TeachSession::getIsDeleted, 0));
        TeachSession s = TeachSession.builder()
                .classId(classId)
                .title(title.trim())
                .textbookId(num(body.get("textbookId")) == null ? c.getTextbookId() : num(body.get("textbookId")))
                .chapterId(num(body.get("chapterId")))
                .lessonNo(exists + 1 > Integer.MAX_VALUE ? 1 : (int) exists + 1)
                .mode(str(body.get("mode")) == null ? "LIVE" : str(body.get("mode")))
                .room(str(body.get("room")))
                .liveUrl(str(body.get("liveUrl")))
                .startTime(datetime(body.get("startTime")))
                .duration(num(body.get("duration")) == null ? 90 : num(body.get("duration")).intValue())
                .status("SCHEDULED")
                .teacherId(num(body.get("teacherId")) == null ? userId : num(body.get("teacherId")))
                .homework(str(body.get("homework")))
                .creator(userId).isDeleted(0)
                .build();
        sessionMapper.insert(s);
        return s.getId();
    }

    @Transactional
    public void updateSession(long userId, long sessionId, Map<String, Object> body) {
        TeachSession s = requireSession(userId, sessionId);
        if (str(body.get("title")) != null && !str(body.get("title")).isBlank()) s.setTitle(str(body.get("title")).trim());
        if (str(body.get("mode")) != null) s.setMode(str(body.get("mode")));
        if (body.get("room") != null) s.setRoom(str(body.get("room")));
        if (body.get("liveUrl") != null) s.setLiveUrl(str(body.get("liveUrl")));
        if (body.get("startTime") != null) s.setStartTime(datetime(body.get("startTime")));
        if (body.get("duration") != null) s.setDuration(num(body.get("duration")).intValue());
        if (body.get("chapterId") != null) s.setChapterId(num(body.get("chapterId")));
        if (body.get("homework") != null) s.setHomework(str(body.get("homework")));
        if (text(body, "action") != null) {
            String action = text(body, "action");
            switch (action) {
                case "start" -> s.setStatus("ONGOING");
                case "cancel" -> s.setStatus("CANCELED");
                default -> { }
            }
        }
        s.setUpdater(userId);
        sessionMapper.updateById(s);
    }

    /** 结课：写入课堂记录（实到/应到/评分/小结/回放），可关联录课产物 */
    @Transactional
    public void finishSession(long userId, long sessionId, Map<String, Object> body) {
        TeachSession s = requireSession(userId, sessionId);
        if ("FINISHED".equals(s.getStatus()) && classMapper.selectRecord(sessionId) != null)
            throw new BizException(BizCode.ILLEGAL_STATE, "该节课已结课并留有课堂记录");
        TeachClass c = classMapper.selectById(s.getClassId());
        int total = c == null || c.getStudentCount() == null ? 0 : c.getStudentCount();
        int attend = num(body.get("attendCount")) == null ? total : num(body.get("attendCount")).intValue();
        Double score = body.get("avgScore") == null ? null : Double.valueOf(String.valueOf(body.get("avgScore")));
        String replayUrl = str(body.get("replayUrl"));
        if (body.get("videoId") != null) s.setVideoId(num(body.get("videoId")));
        if (replayUrl != null) s.setReplayUrl(replayUrl);
        s.setStatus("FINISHED");
        s.setUpdater(userId);
        sessionMapper.updateById(s);
        if (classMapper.selectRecord(sessionId) == null) {
            classMapper.insertRecord(sessionId, s.getClassId(), attend, total, score,
                    str(body.get("summary")), replayUrl == null ? s.getReplayUrl() : replayUrl, userId);
        }
        // 班级若已全部结课，自动置为已结课
        List<TeachSession> all = sessionMapper.selectList(new LambdaQueryWrapper<TeachSession>()
                .eq(TeachSession::getClassId, s.getClassId()).eq(TeachSession::getIsDeleted, 0));
        boolean allDone = all.stream().allMatch(x -> "FINISHED".equals(x.getStatus()) || "CANCELED".equals(x.getStatus()));
        if (allDone && c != null && !"FINISHED".equals(c.getStatus())) {
            c.setStatus("FINISHED");
            classMapper.updateById(c);
        }
    }

    @Transactional
    public void deleteSession(long userId, long sessionId) {
        TeachSession s = requireSession(userId, sessionId);
        s.setIsDeleted(1);
        s.setUpdater(userId);
        sessionMapper.updateById(s);
    }

    private TeachSession requireSession(long userId, long sessionId) {
        TeachSession s = sessionMapper.selectById(sessionId);
        if (s == null || Objects.equals(s.getIsDeleted(), 1))
            throw new BizException(BizCode.NOT_FOUND, "课程不存在");
        if (!canSeeAll(userId) && !Objects.equals(s.getTeacherId(), userId))
            throw new BizException(BizCode.FORBIDDEN, "只能管理自己讲的课");
        return s;
    }

    /** 授课概览（讲师工作台：课时、待上、已结课、学员） */
    public Map<String, Object> overview(long userId) {
        Map<String, Object> o = new LinkedHashMap<>(sessionMapper.selectOverview(userId));
        List<Map<String, Object>> classes = classMapper.selectWithStats(userId, null);
        int students = classes.stream()
                .mapToInt(r -> r.get("studentCount") == null ? 0 : ((Number) r.get("studentCount")).intValue())
                .sum();
        o.put("classCount", classes.size());
        o.put("studentCount", students);
        o.put("classes", classes);
        o.put("upcoming", sessionMapper.selectWithJoin(userId, null, "SCHEDULED").stream().limit(5).toList());
        return o;
    }

    // ---------------- 工具 ----------------

    static String str(Object o) { return o == null ? null : String.valueOf(o); }

    private static String text(Map<String, Object> m, String k) { return str(m.get(k)); }

    static Long num(Object o) {
        if (o == null || String.valueOf(o).isBlank()) return null;
        return Math.round(Double.parseDouble(String.valueOf(o)));
    }

    private static LocalDate date(Object o) {
        if (o == null || String.valueOf(o).isBlank()) return null;
        return LocalDate.parse(String.valueOf(o).substring(0, 10));
    }

    private static LocalDateTime datetime(Object o) {
        if (o == null || String.valueOf(o).isBlank()) return null;
        String v = String.valueOf(o).replace(' ', 'T');
        if (v.length() == 16) v = v + ":00";
        return LocalDateTime.parse(v);
    }
}
