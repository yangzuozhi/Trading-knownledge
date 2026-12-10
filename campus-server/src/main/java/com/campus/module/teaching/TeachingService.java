package com.campus.module.teaching;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.campus.common.BizCode;
import com.campus.common.BizException;
import com.campus.module.auth.PermissionService;
import com.campus.module.material.StorageClient;
import com.campus.module.points.PointService;
import com.campus.module.teach.TeachClass;
import com.campus.module.teach.TeachClassMapper;
import com.campus.module.teach.TeachSession;
import com.campus.module.teach.TeachSessionMapper;
import com.campus.module.textbook.Textbook;
import com.campus.module.textbook.TextbookMapper;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.ArrayNode;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.LocalTime;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;

/**
 * 教练端 / 讲师端 教学工作台：备课 → 讲课 → 课后作业 → 作业智能批改。
 *
 * <p>两端功能完全一致（同一套能力，按 main_role_code 呈现不同称谓），
 * 差别只在数据范围：教练侧重小班陪跑、讲师侧重课程交付，均以「我的教材 + 我的课次」为主视图。</p>
 */
@Service
public class TeachingService {

    private final TeachHomeworkMapper hwMapper;
    private final TeachHomeworkSubmitMapper submitMapper;
    private final TeachSessionMapper sessionMapper;
    private final TeachClassMapper classMapper;
    private final TextbookMapper textbookMapper;
    private final HomeworkAiGrader grader;
    private final HomeworkTemplateGenerator generator;
    private final PermissionService permissionService;
    private final TeachCoursewareMapper coursewareMapper;
    private final StorageClient storage;
    private final PointService pointService;
    private final ObjectMapper json = new ObjectMapper();

    public TeachingService(TeachHomeworkMapper h, TeachHomeworkSubmitMapper s,
                           TeachSessionMapper se, TeachClassMapper c, TextbookMapper tb,
                           HomeworkAiGrader g, HomeworkTemplateGenerator gen,
                           PermissionService p, TeachCoursewareMapper cw, StorageClient st,
                           PointService ps) {
        this.hwMapper = h; this.submitMapper = s; this.sessionMapper = se;
        this.classMapper = c; this.textbookMapper = tb; this.grader = g; this.generator = gen;
        this.permissionService = p; this.coursewareMapper = cw; this.storage = st;
        this.pointService = ps;
    }

    private boolean canSeeAll(long userId) {
        return permissionService.hasPerm(userId, "textbook:publish");
    }

    // ==================== 概览 ====================

    public Map<String, Object> overview(long userId) {
        Long scope = canSeeAll(userId) ? null : userId;

        long myTextbooks = textbookMapper.selectCount(new LambdaQueryWrapper<Textbook>()
                .eq(Textbook::getIsDeleted, 0)
                .eq(scope != null, Textbook::getCreator, userId));

        List<Map<String, Object>> sessions = sessionMapper.selectWithJoin(scope, null, null);
        long todo = sessions.stream().filter(s -> "SCHEDULED".equals(s.get("status"))).count();
        long ongoing = sessions.stream().filter(s -> "ONGOING".equals(s.get("status"))).count();
        long done = sessions.stream().filter(s -> "FINISHED".equals(s.get("status"))).count();

        List<Map<String, Object>> hws = hwMapper.selectWithStats(null, null, scope);
        long pending = hws.stream().mapToLong(h -> num(h.get("pendingCount"))).sum();
        long submits = hws.stream().mapToLong(h -> num(h.get("submitCount"))).sum();
        double avg = hws.stream().map(h -> h.get("avgScore"))
                .filter(Objects::nonNull).mapToDouble(o -> ((Number) o).doubleValue())
                .average().orElse(0);

        Map<String, Object> out = new LinkedHashMap<>();
        out.put("myTextbooks", myTextbooks);
        out.put("totalSessions", (long) sessions.size());
        out.put("todoSessions", todo);
        out.put("ongoingSessions", ongoing);
        out.put("doneSessions", done);
        out.put("homeworkCount", (long) hws.size());
        out.put("publishHomework", hws.stream().filter(h -> "PUBLISHED".equals(h.get("status"))).count());
        out.put("submitCount", submits);
        out.put("pendingGrade", pending);
        out.put("avgScore", Math.round(avg * 10) / 10.0);
        out.put("nextSession", sessions.stream()
                .filter(s -> "SCHEDULED".equals(s.get("status")))
                .findFirst().orElse(null));
        out.put("recentHomeworks", hws.stream().limit(3).toList());
        return out;
    }

    // ==================== 一、备课 ====================

    /** 备课清单：我的教材 + 章节 → 每章是否已排课 / 已有作业 */
    public Map<String, Object> prep(long userId) {
        List<Textbook> books = textbookMapper.selectList(new LambdaQueryWrapper<Textbook>()
                .eq(Textbook::getIsDeleted, 0)
                .eq(!canSeeAll(userId), Textbook::getCreator, userId)
                .orderByDesc(Textbook::getId));

        List<Map<String, Object>> sessions = sessionMapper.selectWithJoin(canSeeAll(userId) ? null : userId, null, null);
        Map<Long, Map<String, Object>> scheduledByChapter = new HashMap<>();
        for (Map<String, Object> s : sessions) {
            Object cid = s.get("chapterId");
            if (cid != null) scheduledByChapter.putIfAbsent(((Number) cid).longValue(), s);
        }
        List<Map<String, Object>> hws = hwMapper.selectWithStats(null, null, canSeeAll(userId) ? null : userId);
        Map<Long, Long> hwByChapter = new HashMap<>();
        for (Map<String, Object> h : hws) {
            Object cid = h.get("chapterId");
            if (cid != null) hwByChapter.merge(((Number) cid).longValue(), 1L, Long::sum);
        }

        List<Map<String, Object>> list = new ArrayList<>();
        for (Textbook b : books) {
            List<Map<String, Object>> chapters = textbookMapper.selectChapters(b.getId());
            List<Map<String, Object>> chOut = new ArrayList<>();
            int scheduled = 0;
            for (Map<String, Object> c : chapters) {
                long cid = ((Number) c.get("id")).longValue();
                Map<String, Object> s = scheduledByChapter.get(cid);
                boolean isScheduled = s != null;
                if (isScheduled) scheduled++;
                Map<String, Object> o = new LinkedHashMap<>(c);
                o.put("scheduled", isScheduled);
                o.put("sessionId", isScheduled ? s.get("id") : null);
                o.put("sessionStart", isScheduled ? s.get("startTime") : null);
                o.put("sessionStatus", isScheduled ? s.get("status") : null);
                o.put("homeworkCount", hwByChapter.getOrDefault(cid, 0L));
                chOut.add(o);
            }
            Map<String, Object> item = new LinkedHashMap<>();
            item.put("id", b.getId());
            item.put("title", b.getTitle());
            item.put("mainAttr", b.getMainAttr());
            item.put("difficulty", b.getDifficulty());
            item.put("duration", b.getDuration());
            item.put("description", b.getDescription());
            item.put("status", b.getStatus());
            item.put("chapters", chOut);
            item.put("chapterCount", chOut.size());
            item.put("scheduledCount", scheduled);
            list.add(item);
        }

        List<Map<String, Object>> classes = classMapper.selectWithStats(canSeeAll(userId) ? null : userId, null);
        Map<String, Object> out = new LinkedHashMap<>();
        out.put("textbooks", list);
        out.put("classes", classes);
        return out;
    }

    /** 按章节批量排课（备课 → 讲课的衔接动作） */
    @Transactional
    public Map<String, Object> schedule(long userId, Map<String, Object> body) {
        long classId = num(body.get("classId"));
        TeachClass c = classMapper.selectById(classId);
        if (c == null || Objects.equals(c.getIsDeleted(), 1)) throw new BizException(BizCode.NOT_FOUND, "班级不存在");

        List<Long> chapterIds = new ArrayList<>();
        Object raw = body.get("chapterIds");
        if (raw instanceof List<?> l) l.forEach(x -> chapterIds.add(Long.parseLong(String.valueOf(x))));
        if (chapterIds.isEmpty()) throw new BizException(BizCode.PARAM_ERROR, "请选择要排入的章节");

        LocalDate start = body.get("startDate") == null ? LocalDate.now().plusDays(1)
                : LocalDate.parse(String.valueOf(body.get("startDate")));
        String timeStr = body.get("time") == null ? "19:00" : String.valueOf(body.get("time"));
        LocalTime time = LocalTime.parse(timeStr.length() == 5 ? timeStr : "19:00");
        int duration = (int) (body.get("duration") == null ? 90 : num(body.get("duration")));
        int gapDays = (int) (body.get("gapDays") == null ? 7 : num(body.get("gapDays")));
        String mode = body.get("mode") == null ? "LIVE" : String.valueOf(body.get("mode"));

        long exists = sessionMapper.selectCount(new LambdaQueryWrapper<TeachSession>()
                .eq(TeachSession::getClassId, classId).eq(TeachSession::getIsDeleted, 0));

        List<Map<String, Object>> created = new ArrayList<>();
        int i = 0;
        for (Long chapterId : chapterIds) {
            Map<String, Object> ch = findChapter(chapterId);
            if (ch == null) continue;
            String title = String.valueOf(ch.get("title"));
            TeachSession s = TeachSession.builder()
                    .classId(classId)
                    .title(title)
                    .textbookId(numOrNull(ch.get("textbookId")))
                    .chapterId(chapterId)
                    .lessonNo((int) (exists + i + 1))
                    .mode(mode)
                    .startTime(LocalDateTime.of(start.plusDays((long) gapDays * i), time))
                    .duration(duration)
                    .status("SCHEDULED")
                    .teacherId(c.getTeacherId())
                    .isDeleted(0)
                    .creator(userId)
                    .build();
            sessionMapper.insert(s);
            Map<String, Object> o = new LinkedHashMap<>();
            o.put("sessionId", s.getId());
            o.put("title", title);
            o.put("startTime", s.getStartTime().toString());
            created.add(o);
            i++;
        }
        if (created.isEmpty()) throw new BizException(BizCode.PARAM_ERROR, "章节不存在或已被删除");
        return Map.of("scheduled", created.size(), "sessions", created);
    }

    private Map<String, Object> findChapter(long chapterId) {
        for (Textbook b : textbookMapper.selectList(new LambdaQueryWrapper<Textbook>().eq(Textbook::getIsDeleted, 0))) {
            for (Map<String, Object> c : textbookMapper.selectChapters(b.getId())) {
                if (((Number) c.get("id")).longValue() == chapterId) {
                    c.put("textbookId", b.getId());
                    c.put("textbookTitle", b.getTitle());
                    return c;
                }
            }
        }
        return null;
    }

    // ==================== 二、讲课 ====================

    public List<Map<String, Object>> sessions(long userId, String scope) {
        List<Map<String, Object>> rows = sessionMapper.selectWithJoin(canSeeAll(userId) ? null : userId, null, null);
        Map<Long, Long> hwCount = new HashMap<>();
        for (Map<String, Object> h : hwMapper.selectWithStats(null, null, null)) {
            Object sid = h.get("sessionId");
            if (sid != null) hwCount.merge(((Number) sid).longValue(), 1L, Long::sum);
        }
        List<Map<String, Object>> out = new ArrayList<>();
        for (Map<String, Object> r : rows) {
            String status = String.valueOf(r.get("status"));
            if ("todo".equals(scope) && !"SCHEDULED".equals(status)) continue;
            if ("done".equals(scope) && !"FINISHED".equals(status)) continue;
            Map<String, Object> o = new LinkedHashMap<>(r);
            o.put("homeworkCount", hwCount.getOrDefault(((Number) r.get("id")).longValue(), 0L));
            out.add(o);
        }
        return out;
    }

    @Transactional
    public void startSession(long userId, long sessionId) {
        TeachSession s = requireSession(sessionId, userId);
        if ("FINISHED".equals(s.getStatus())) throw new BizException(BizCode.ILLEGAL_STATE, "该课次已结课");
        s.setStatus("ONGOING");
        s.setUpdater(userId);
        sessionMapper.updateById(s);
    }

    @Transactional
    public Map<String, Object> finishSession(long userId, long sessionId, Map<String, Object> body) {
        TeachSession s = requireSession(sessionId, userId);
        s.setStatus("FINISHED");
        s.setUpdater(userId);
        sessionMapper.updateById(s);
        return Map.of("sessionId", sessionId, "status", "FINISHED");
    }

    private TeachSession requireSession(long sessionId, long userId) {
        TeachSession s = sessionMapper.selectById(sessionId);
        if (s == null || Objects.equals(s.getIsDeleted(), 1)) throw new BizException(BizCode.NOT_FOUND, "课次不存在");
        if (!canSeeAll(userId) && !Objects.equals(s.getTeacherId(), userId)) {
            throw new BizException(BizCode.FORBIDDEN, "只能操作自己的课次");
        }
        return s;
    }

    // ==================== 三、课后作业 ====================

    public List<Map<String, Object>> homeworks(long userId, Long sessionId, String status) {
        return hwMapper.selectWithStats(sessionId, status, canSeeAll(userId) ? null : userId);
    }

    public Map<String, Object> homeworkDetail(long id, long userId) {
        TeachHomework h = requireHomework(id, userId);
        Map<String, Object> out = new LinkedHashMap<>();
        out.put("homework", h);
        out.put("questions", readJson(h.getQuestions()));
        List<Map<String, Object>> submits = submitMapper.selectByHomework(id);
        submits.forEach(s -> {
            s.put("answers", readJson(String.valueOf(s.get("answers"))));
            s.put("aiDetail", readJson(String.valueOf(s.get("aiDetail"))));
        });
        out.put("submits", submits);
        return out;
    }

    /** 生成题目草稿（不落库，前端可编辑后保存） */
    public Map<String, Object> generateQuestions(long userId, Map<String, Object> body) {
        long chapterId = num(body.get("chapterId"));
        Map<String, Object> ch = findChapter(chapterId);
        if (ch == null) throw new BizException(BizCode.NOT_FOUND, "章节不存在");
        Long tbId = numOrNull(ch.get("textbookId"));
        Textbook tb = tbId == null ? null : textbookMapper.selectById(tbId);
        int count = (int) (body.get("count") == null ? 4 : num(body.get("count")));
        HomeworkTemplateGenerator.GenResult gen = generator.generate(
                tb == null ? null : tb.getTitle(),
                String.valueOf(ch.get("title")),
                tb == null ? null : tb.getMainAttr(),
                tb == null ? null : tb.getDescription(),
                count);
        Map<String, Object> out = new LinkedHashMap<>();
        out.put("chapterId", chapterId);
        out.put("chapterTitle", ch.get("title"));
        out.put("textbookId", tbId);
        out.put("title", "《" + String.valueOf(ch.get("title")).replaceFirst("^第\\d+章\\s*", "") + "》课后作业");
        out.put("questions", gen.questions());
        out.put("generator", gen.engine());
        out.put("generatorNote", gen.note());
        return out;
    }

    @Transactional
    public long saveHomework(long userId, Map<String, Object> body) {
        Long id = numOrNull(body.get("id"));
        Long chapterId = numOrNull(body.get("chapterId"));
        Long sessionId = numOrNull(body.get("sessionId"));
        Long classId = numOrNull(body.get("classId"));
        Long textbookId = numOrNull(body.get("textbookId"));

        if (sessionId != null) {
            TeachSession s = sessionMapper.selectById(sessionId);
            if (s != null) {
                classId = classId == null ? s.getClassId() : classId;
                textbookId = textbookId == null ? s.getTextbookId() : textbookId;
            }
        }
        if (textbookId == null && chapterId != null) {
            Map<String, Object> ch = findChapter(chapterId);
            if (ch != null) textbookId = numOrNull(ch.get("textbookId"));
        }

        String title = str(body.get("title"));
        if (title == null || title.isBlank()) throw new BizException(BizCode.PARAM_ERROR, "作业标题不能为空");
        Object q = body.get("questions");
        String questions = q == null ? "[]" : (q instanceof String ? String.valueOf(q) : writeJson(q));

        TeachHomework h;
        if (id != null) {
            h = requireHomework(id, userId);
        } else {
            h = TeachHomework.builder().createdBy(userId).status("DRAFT").isDeleted(0).build();
        }
        h.setSessionId(sessionId);
        h.setClassId(classId);
        h.setTextbookId(textbookId);
        h.setChapterId(chapterId);
        h.setTitle(title.trim());
        h.setHwType(str(body.get("hwType")) == null ? "EXERCISE" : str(body.get("hwType")));
        h.setQuestions(questions);
        h.setDescription(str(body.get("description")));
        h.setDeadline(datetime(body.get("deadline")));
        if (body.get("status") != null) h.setStatus(String.valueOf(body.get("status")));
        h.setUpdater(userId);

        if (id != null) {
            hwMapper.updateById(h);
            return id;
        }
        hwMapper.insert(h);
        return h.getId();
    }

    @Transactional
    public void publishHomework(long id, long userId) {
        TeachHomework h = requireHomework(id, userId);
        long count = submitMapper.selectCount(new LambdaQueryWrapper<TeachHomeworkSubmit>()
                .eq(TeachHomeworkSubmit::getHomeworkId, id).eq(TeachHomeworkSubmit::getIsDeleted, 0));
        if (count == 0) {
            // 首次发布自动拉取班级学员（demo 学员在 teach_class 里以 student_count 表示，这里不强制失败）
        }
        h.setStatus("PUBLISHED");
        if (h.getDeadline() == null) h.setDeadline(LocalDateTime.now().plusDays(7));
        h.setUpdater(userId);
        hwMapper.updateById(h);
    }

    @Transactional
    public void closeHomework(long id, long userId) {
        TeachHomework h = requireHomework(id, userId);
        h.setStatus("CLOSED");
        h.setUpdater(userId);
        hwMapper.updateById(h);
    }

    @Transactional
    public void deleteHomework(long id, long userId) {
        TeachHomework h = requireHomework(id, userId);
        h.setIsDeleted(1);
        h.setUpdater(userId);
        hwMapper.updateById(h);
    }

    private TeachHomework requireHomework(long id, long userId) {
        TeachHomework h = hwMapper.selectById(id);
        if (h == null || Objects.equals(h.getIsDeleted(), 1)) throw new BizException(BizCode.NOT_FOUND, "作业不存在");
        if (!canSeeAll(userId) && !Objects.equals(h.getCreatedBy(), userId)) {
            throw new BizException(BizCode.FORBIDDEN, "只能管理自己布置的作业");
        }
        return h;
    }

    // ==================== 四、作业智能批改 ====================

    /** 单份 AI 批改 */
    @Transactional
    public Map<String, Object> gradeSubmit(long submitId, long userId) {
        TeachHomeworkSubmit sub = submitMapper.selectById(submitId);
        if (sub == null || Objects.equals(sub.getIsDeleted(), 1)) throw new BizException(BizCode.NOT_FOUND, "提交不存在");
        TeachHomework h = requireHomework(sub.getHomeworkId(), userId);

        HomeworkAiGrader.GradeResult r = grader.grade(h.getQuestions(), sub.getAnswers());
        sub.setAiScore(r.totalScore());
        sub.setAiLevel(r.level());
        sub.setAiComment(r.comment());
        sub.setAiDetail(grader.toJson(r).toString());
        sub.setAiTime(LocalDateTime.now());
        sub.setStatus("AI_GRADED");
        submitMapper.updateById(sub);

        Map<String, Object> out = new LinkedHashMap<>();
        out.put("submitId", submitId);
        out.put("aiScore", sub.getAiScore());
        out.put("aiLevel", sub.getAiLevel());
        out.put("detail", grader.toJson(r));
        return out;
    }

    /** 整份作业批量 AI 批改（只批未批过的） */
    @Transactional
    public Map<String, Object> gradeAll(long homeworkId, long userId) {
        TeachHomework h = requireHomework(homeworkId, userId);
        List<TeachHomeworkSubmit> subs = submitMapper.selectList(new LambdaQueryWrapper<TeachHomeworkSubmit>()
                .eq(TeachHomeworkSubmit::getHomeworkId, homeworkId)
                .eq(TeachHomeworkSubmit::getIsDeleted, 0));
        int graded = 0;
        int sum = 0;
        for (TeachHomeworkSubmit sub : subs) {
            if ("AI_GRADED".equals(sub.getStatus()) || "REVIEWED".equals(sub.getStatus())) continue;
            HomeworkAiGrader.GradeResult r = grader.grade(h.getQuestions(), sub.getAnswers());
            sub.setAiScore(r.totalScore());
            sub.setAiLevel(r.level());
            sub.setAiComment(r.comment());
            sub.setAiDetail(grader.toJson(r).toString());
            sub.setAiTime(LocalDateTime.now());
            sub.setStatus("AI_GRADED");
            submitMapper.updateById(sub);
            graded++;
            sum += r.totalScore();
        }
        Map<String, Object> out = new LinkedHashMap<>();
        out.put("graded", graded);
        out.put("total", subs.size());
        out.put("avgScore", graded == 0 ? 0 : Math.round((double) sum / graded * 10) / 10.0);
        return out;
    }

    /** 教师复核：确认或修正分数与评语（首次复核给学员发积分） */
    @Transactional
    public Map<String, Object> reviewSubmit(long submitId, long userId, Map<String, Object> body) {
        TeachHomeworkSubmit sub = submitMapper.selectById(submitId);
        if (sub == null || Objects.equals(sub.getIsDeleted(), 1)) throw new BizException(BizCode.NOT_FOUND, "提交不存在");
        requireHomework(sub.getHomeworkId(), userId);

        Object score = body.get("finalScore");
        if (score == null && sub.getAiScore() == null) throw new BizException(BizCode.PARAM_ERROR, "请先批改或填写分数");
        int finalScore = score == null ? sub.getAiScore() : (int) num(score);
        if (finalScore < 0) finalScore = 0;
        if (finalScore > 100) finalScore = 100;

        boolean firstReview = !"REVIEWED".equals(sub.getStatus());
        sub.setFinalScore(finalScore);
        if (body.get("finalComment") != null) sub.setFinalComment(String.valueOf(body.get("finalComment")));
        sub.setStatus("REVIEWED");
        sub.setGradedBy(userId);
        sub.setGradedTime(LocalDateTime.now());
        submitMapper.updateById(sub);

        // 首次复核才发积分，避免反复改分刷分
        int points = 0;
        if (firstReview && sub.getUserId() != null) {
            points = finalScore >= 60 ? 10 : 3;
            pointService.add(sub.getUserId(), points,
                    "作业复核完成 homework=" + sub.getHomeworkId() + " 得分=" + finalScore,
                    "homework", sub.getHomeworkId());
        }

        Map<String, Object> out = new LinkedHashMap<>();
        out.put("submitId", submitId);
        out.put("finalScore", finalScore);
        out.put("status", "REVIEWED");
        out.put("points", points);
        return out;
    }

    /** 学员提交（教练端演示 / 学员端接入共用） */
    @Transactional
    public long submitHomework(long homeworkId, long userId, String userName, Map<String, Object> body) {
        TeachHomework h = hwMapper.selectById(homeworkId);
        if (h == null || Objects.equals(h.getIsDeleted(), 1)) throw new BizException(BizCode.NOT_FOUND, "作业不存在");
        if (!"PUBLISHED".equals(h.getStatus())) throw new BizException(BizCode.ILLEGAL_STATE, "作业未发布或已关闭");

        TeachHomeworkSubmit exist = submitMapper.selectOne(new LambdaQueryWrapper<TeachHomeworkSubmit>()
                .eq(TeachHomeworkSubmit::getHomeworkId, homeworkId)
                .eq(TeachHomeworkSubmit::getUserId, userId)
                .eq(TeachHomeworkSubmit::getIsDeleted, 0));
        Object answers = body.get("answers");
        String ansJson = answers == null ? "[]" : (answers instanceof String ? String.valueOf(answers) : writeJson(answers));

        if (exist != null) {
            exist.setAnswers(ansJson);
            exist.setStatus("SUBMITTED");
            exist.setAiScore(null);
            exist.setAiDetail(null);
            exist.setAiComment(null);
            submitMapper.updateById(exist);
            return exist.getId();
        }
        TeachHomeworkSubmit sub = TeachHomeworkSubmit.builder()
                .homeworkId(homeworkId).userId(userId).userName(userName)
                .answers(ansJson).status("SUBMITTED").isDeleted(0).build();
        submitMapper.insert(sub);
        return sub.getId();
    }

    // ==================== 工具 ====================

    private Object readJson(String raw) {
        if (raw == null || raw.isBlank()) return json.createArrayNode();
        try {
            return json.readTree(raw);
        } catch (Exception e) {
            return json.createArrayNode();
        }
    }

    // ==================== 五、备课课件（教师自传） ====================

    private static final List<String> ALLOWED_CW_EXT = List.of(
            "pdf", "ppt", "pptx", "doc", "docx", "xls", "xlsx", "txt", "md",
            "png", "jpg", "jpeg", "gif", "webp", "mp4", "mp3", "wav", "m4a", "zip");

    /** 上传课件：单文件直传 MinIO，可关联教材章节 */
    public Map<String, Object> uploadCourseware(long userId, org.springframework.web.multipart.MultipartFile file,
                                                String title, Long chapterId, Long textbookId, String remark) {
        if (file == null || file.isEmpty()) throw new BizException(BizCode.PARAM_ERROR, "请选择要上传的课件文件");
        String origin = file.getOriginalFilename() == null ? "课件" : file.getOriginalFilename();
        String ext = origin.contains(".") ? origin.substring(origin.lastIndexOf('.') + 1).toLowerCase() : "";
        if (!ALLOWED_CW_EXT.contains(ext)) {
            throw new BizException(BizCode.PARAM_ERROR, "不支持的文件类型 ." + ext
                    + "（支持：pdf / ppt / pptx / doc / docx / 图片 / 音视频等）");
        }
        if (file.getSize() > 500L * 1024 * 1024) {
            throw new BizException(BizCode.PARAM_ERROR, "课件文件不能超过 500MB");
        }
        TeachCourseware cw = new TeachCourseware();
        cw.setOwnerId(userId);
        cw.setTitle(title == null || title.isBlank() ? origin.replaceAll("\\.[^.]+$", "") : title.trim());
        cw.setFileName(origin);
        cw.setFileExt(ext);
        cw.setFileSize(file.getSize());
        cw.setContentType(file.getContentType() == null ? "" : file.getContentType());
        cw.setChapterId(chapterId);
        cw.setTextbookId(textbookId);
        cw.setRemark(remark == null ? "" : remark);
        cw.setIsDeleted(0);
        try (var in = file.getInputStream()) {
            cw.setObjectKey(storage.putStream(origin, in, file.getSize()));
        } catch (java.io.IOException e) {
            throw new BizException(BizCode.PARAM_ERROR, "读取上传文件失败: " + e.getMessage());
        }
        coursewareMapper.insert(cw);
        Map<String, Object> out = new LinkedHashMap<>();
        out.put("id", cw.getId());
        out.put("title", cw.getTitle());
        out.put("fileName", origin);
        return out;
    }

    /** 我的课件列表（管理员看全部） */
    public List<Map<String, Object>> coursewares(long userId, String keyword) {
        return coursewareMapper.selectListWithJoin(canSeeAll(userId) ? null : userId,
                keyword == null || keyword.isBlank() ? null : keyword.trim());
    }

    /** 删除课件：仅本人或管理员 */
    public void deleteCourseware(long userId, long id) {
        TeachCourseware cw = coursewareMapper.selectById(id);
        if (cw == null || Integer.valueOf(1).equals(cw.getIsDeleted())) {
            throw new BizException(BizCode.NOT_FOUND, "课件不存在");
        }
        if (cw.getOwnerId() != userId && !canSeeAll(userId)) {
            throw new BizException(BizCode.FORBIDDEN, "只能删除自己上传的课件");
        }
        cw.setIsDeleted(1);
        coursewareMapper.updateById(cw);
    }

    /** 更新课件信息（改名 / 关联章节教材 / 备注） */
    public void updateCourseware(long userId, long id, Map<String, Object> body) {
        TeachCourseware cw = coursewareMapper.selectById(id);
        if (cw == null || Integer.valueOf(1).equals(cw.getIsDeleted())) {
            throw new BizException(BizCode.NOT_FOUND, "课件不存在");
        }
        if (cw.getOwnerId() != userId && !canSeeAll(userId)) {
            throw new BizException(BizCode.FORBIDDEN, "只能修改自己上传的课件");
        }
        if (body.get("title") != null && !String.valueOf(body.get("title")).isBlank()) {
            cw.setTitle(String.valueOf(body.get("title")).trim());
        }
        cw.setChapterId(numOrNull(body.get("chapterId")));
        cw.setTextbookId(numOrNull(body.get("textbookId")));
        if (body.get("remark") != null) cw.setRemark(String.valueOf(body.get("remark")));
        coursewareMapper.updateById(cw);
    }

    private String writeJson(Object o) {
        try {
            return json.writeValueAsString(o);
        } catch (Exception e) {
            return "[]";
        }
    }

    private static String str(Object o) { return o == null ? null : String.valueOf(o); }

    private static long num(Object o) {
        if (o == null) return 0;
        if (o instanceof Number n) return n.longValue();
        try { return Long.parseLong(String.valueOf(o).trim()); } catch (Exception e) { return 0; }
    }

    private static Long numOrNull(Object o) {
        if (o == null || "".equals(o) || "null".equals(o)) return null;
        if (o instanceof Number n) return n.longValue();
        try { return Long.parseLong(String.valueOf(o).trim()); } catch (Exception e) { return null; }
    }

    private static LocalDateTime datetime(Object o) {
        if (o == null || "".equals(o)) return null;
        String s = String.valueOf(o).replace('T', ' ');
        if (s.length() == 10) s += " 23:59:59";
        if (s.length() == 16) s += ":00";
        try { return LocalDateTime.parse(s.replace(' ', 'T')); } catch (Exception e) { return null; }
    }
}
