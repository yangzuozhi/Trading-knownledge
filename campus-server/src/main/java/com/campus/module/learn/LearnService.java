package com.campus.module.learn;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.campus.common.BizCode;
import com.campus.common.BizException;
import com.campus.module.learning.StudyRecord;
import com.campus.module.learning.StudyRecordMapper;
import com.campus.module.points.PointService;
import com.campus.module.teach.TeachSession;
import com.campus.module.teach.TeachSessionMapper;
import com.campus.module.teaching.HomeworkAiGrader;
import com.campus.module.teaching.TeachHomework;
import com.campus.module.teaching.TeachHomeworkMapper;
import com.campus.module.teaching.TeachHomeworkSubmit;
import com.campus.module.teaching.TeachHomeworkSubmitMapper;
import com.campus.module.textbook.Textbook;
import com.campus.module.textbook.TextbookMapper;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.ArrayNode;
import com.fasterxml.jackson.databind.node.ObjectNode;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;

/**
 * 学习端（学员视角）：学教材 → 过章节 → 做作业 → 看成绩。
 *
 * <p>数据范围：教材取已上线；作业取已发布；学习进度/提交记录按当前登录学员本人隔离。
 * 作业提交后立即调用 {@link HomeworkAiGrader} 给出 AI 评分与逐题反馈，教师复核前学员即可看到预估分。</p>
 */
@Service
public class LearnService {

    private final TextbookMapper textbookMapper;
    private final StudyRecordMapper recordMapper;
    private final TeachHomeworkMapper homeworkMapper;
    private final TeachHomeworkSubmitMapper submitMapper;
    private final TeachSessionMapper sessionMapper;
    private final HomeworkAiGrader grader;
    private final PointService pointService;
    private final LearnDailyStatMapper statMapper;
    private final LearnHomeworkDraftMapper draftMapper;
    private final ObjectMapper json = new ObjectMapper();

    public LearnService(TextbookMapper tb, StudyRecordMapper r, TeachHomeworkMapper h,
                        TeachHomeworkSubmitMapper s, TeachSessionMapper se,
                        HomeworkAiGrader g, PointService p, LearnDailyStatMapper ds,
                        LearnHomeworkDraftMapper dm) {
        this.textbookMapper = tb; this.recordMapper = r; this.homeworkMapper = h;
        this.submitMapper = s; this.sessionMapper = se; this.grader = g; this.pointService = p;
        this.statMapper = ds; this.draftMapper = dm;
    }

    // ==================== 学习首页 ====================

    public Map<String, Object> overview(long userId) {
        List<Map<String, Object>> books = textbooks(userId, null);

        long learning = books.stream().filter(b -> num(b.get("learnedChapters")) > 0
                && num(b.get("learnedChapters")) < num(b.get("chapterCount"))).count();
        long finished = books.stream().filter(b -> num(b.get("chapterCount")) > 0
                && num(b.get("learnedChapters")) >= num(b.get("chapterCount"))).count();
        long learnedCh = books.stream().mapToLong(b -> num(b.get("learnedChapters"))).sum();
        long totalCh = books.stream().mapToLong(b -> num(b.get("chapterCount"))).sum();
        long minutes = books.stream().mapToLong(b -> num(b.get("studyMinutes"))).sum();

        List<Map<String, Object>> hws = homeworks(userId);
        long todo = hws.stream().filter(h -> "TODO".equals(h.get("myStatus"))).count();
        long graded = hws.stream().filter(h -> h.get("myScore") != null).count();
        double avg = hws.stream().map(h -> h.get("myScore")).filter(Objects::nonNull)
                .mapToDouble(o -> ((Number) o).doubleValue()).average().orElse(0);

        // 继续学习：最近学过的教材
        Map<String, Object> cont = books.stream()
                .filter(b -> num(b.get("learnedChapters")) > 0 && b.get("lastLearnAt") != null)
                .max((a, b) -> String.valueOf(a.get("lastLearnAt")).compareTo(String.valueOf(b.get("lastLearnAt"))))
                .orElse(null);
        if (cont == null) cont = books.stream().findFirst().orElse(null);

        Map<String, Object> out = new LinkedHashMap<>();
        out.put("bookCount", books.size());
        out.put("learningCount", learning);
        out.put("finishedCount", finished);
        out.put("learnedChapters", learnedCh);
        out.put("totalChapters", totalCh);
        out.put("studyMinutes", minutes);
        out.put("points", pointService.total(userId));
        out.put("todoHomework", todo);
        out.put("gradedHomework", graded);
        out.put("avgScore", Math.round(avg * 10) / 10.0);
        out.put("continueBook", cont);
        out.put("rank", rankOf(userId));
        out.put("upcoming", upcomingSessions(userId));
        out.put("recentHomeworks", hws.stream().limit(3).toList());
        return out;
    }

    private int rankOf(long userId) {
        List<Map<String, Object>> top = pointService.topN(50);
        for (int i = 0; i < top.size(); i++) {
            Object id = top.get(i).get("userId");
            if (id != null && Long.parseLong(String.valueOf(id).trim()) == userId) return i + 1;
        }
        return 0;
    }

    /** 我的近期课次（按教材关联推断：教材由某讲师带班时可见；演示环境直接给最近的 3 节课） */
    private List<Map<String, Object>> upcomingSessions(long userId) {
        List<Map<String, Object>> all = sessionMapper.selectWithJoin(null, null, null);
        return all.stream()
                .filter(s -> !"FINISHED".equals(s.get("status")))
                .limit(3).toList();
    }

    // ==================== 我的课程（教材） ====================

    public List<Map<String, Object>> textbooks(long userId, String keyword) {
        List<Textbook> books = textbookMapper.selectList(new LambdaQueryWrapper<Textbook>()
                .eq(Textbook::getIsDeleted, 0)
                .eq(Textbook::getStatus, 1)
                .like(keyword != null && !keyword.isBlank(), Textbook::getTitle, keyword)
                .orderByDesc(Textbook::getId));

        Map<Long, List<Map<String, Object>>> chapters = new HashMap<>();
        Map<Long, Map<Long, StudyRecord>> records = new HashMap<>();
        List<StudyRecord> myRecords = recordMapper.selectList(new LambdaQueryWrapper<StudyRecord>()
                .eq(StudyRecord::getUserId, userId).eq(StudyRecord::getIsDeleted, 0));
        for (StudyRecord r : myRecords) {
            records.computeIfAbsent(r.getTextbookId(), k -> new HashMap<>()).put(r.getChapterId(), r);
        }

        List<Map<String, Object>> out = new ArrayList<>();
        for (Textbook b : books) {
            List<Map<String, Object>> chs = textbookMapper.selectChapters(b.getId());
            chapters.put(b.getId(), chs);
            Map<Long, StudyRecord> rec = records.getOrDefault(b.getId(), new HashMap<>());

            long learned = 0, minutes = 0;
            for (Map<String, Object> c : chs) {
                StudyRecord r = rec.get(((Number) c.get("id")).longValue());
                if (r != null) {
                    minutes += r.getDuration() == null ? 0 : r.getDuration() / 60;
                    if (Integer.valueOf(1).equals(r.getFinished())) learned++;
                }
            }
            StudyRecord whole = rec.get(null);
            if (whole != null) minutes += whole.getDuration() == null ? 0 : whole.getDuration() / 60;

            String lastAt = myRecords.stream()
                    .filter(r -> b.getId().equals(r.getTextbookId()) && r.getLastLearnAt() != null)
                    .map(r -> r.getLastLearnAt().toString())
                    .max(String::compareTo).orElse(null);

            Map<String, Object> m = new LinkedHashMap<>();
            m.put("id", b.getId());
            m.put("title", b.getTitle());
            m.put("description", b.getDescription());
            m.put("mainAttr", b.getMainAttr());
            m.put("difficulty", b.getDifficulty());
            m.put("contentType", b.getContentType());
            m.put("duration", b.getDuration());
            m.put("chapterCount", chs.size());
            m.put("learnedChapters", learned);
            m.put("progress", chs.isEmpty() ? 0 : Math.round(learned * 100.0 / chs.size()));
            m.put("studyMinutes", minutes);
            m.put("lastLearnAt", lastAt);
            out.add(m);
        }
        // 学习中的排前面，其次最近学过
        out.sort((a, b) -> {
            int pa = num(a.get("progress")) > 0 && num(a.get("progress")) < 100 ? 1 : 0;
            int pb = num(b.get("progress")) > 0 && num(b.get("progress")) < 100 ? 1 : 0;
            if (pa != pb) return pb - pa;
            String la = String.valueOf(a.get("lastLearnAt")), lb = String.valueOf(b.get("lastLearnAt"));
            return lb.compareTo(la);
        });
        return out;
    }

    // ==================== 教材学习页 ====================

    public Map<String, Object> textbookDetail(long userId, long tbId) {
        Textbook tb = textbookMapper.selectById(tbId);
        if (tb == null || Integer.valueOf(1).equals(tb.getIsDeleted())) {
            throw new BizException(BizCode.NOT_FOUND, "教材不存在");
        }
        List<Map<String, Object>> chs = textbookMapper.selectChapters(tbId);
        Map<Long, StudyRecord> rec = new HashMap<>();
        for (StudyRecord r : recordMapper.selectList(new LambdaQueryWrapper<StudyRecord>()
                .eq(StudyRecord::getUserId, userId).eq(StudyRecord::getTextbookId, tbId))) {
            rec.put(r.getChapterId(), r);
        }

        long learned = 0, minutes = 0;
        for (Map<String, Object> c : chs) {
            long cid = ((Number) c.get("id")).longValue();
            StudyRecord r = rec.get(cid);
            c.put("progress", r == null ? 0 : r.getProgress());
            c.put("finished", r != null && Integer.valueOf(1).equals(r.getFinished()));
            c.put("lastLearnAt", r == null ? null : r.getLastLearnAt());
            if (r != null) {
                minutes += r.getDuration() == null ? 0 : r.getDuration() / 60;
                if (Integer.valueOf(1).equals(r.getFinished())) learned++;
            }
        }

        Map<String, Object> out = new LinkedHashMap<>();
        out.put("id", tb.getId());
        out.put("title", tb.getTitle());
        out.put("description", tb.getDescription());
        out.put("mainAttr", tb.getMainAttr());
        out.put("difficulty", tb.getDifficulty());
        out.put("contentType", tb.getContentType());
        out.put("duration", tb.getDuration());
        out.put("chapters", chs);
        out.put("chapterCount", chs.size());
        out.put("learnedChapters", learned);
        out.put("progress", chs.isEmpty() ? 0 : Math.round(learned * 100.0 / chs.size()));
        out.put("studyMinutes", minutes);
        return out;
    }

    /** 章节打卡完成：写记录、进度 100%，累计学习时长 & 积分 */
    @Transactional
    public Map<String, Object> finishChapter(long userId, long tbId, long chapterId, int durationSec) {
        StudyRecord exist = recordMapper.selectOne(new LambdaQueryWrapper<StudyRecord>()
                .eq(StudyRecord::getUserId, userId)
                .eq(StudyRecord::getTextbookId, tbId)
                .eq(StudyRecord::getChapterId, chapterId)
                .last("LIMIT 1"));
        boolean first = exist == null || !Integer.valueOf(1).equals(exist.getFinished());
        if (exist == null) {
            recordMapper.insert(StudyRecord.builder()
                    .userId(userId).textbookId(tbId).chapterId(chapterId)
                    .progress(100).duration(Math.max(0, durationSec)).finished(1)
                    .lastLearnAt(LocalDateTime.now()).creator(userId).isDeleted(0).build());
        } else {
            exist.setProgress(100);
            exist.setFinished(1);
            exist.setDuration((exist.getDuration() == null ? 0 : exist.getDuration()) + Math.max(0, durationSec));
            exist.setLastLearnAt(LocalDateTime.now());
            recordMapper.updateById(exist);
        }
        int gained = 0;
        if (first) {
            gained = 5;
            pointService.add(userId, gained, "完成章节学习 chapter=" + chapterId, "study", chapterId);
        }
        // 每日统计打点（打卡日历 / 趋势图数据源）：累计时长 + 完成章节数 + 积分
        statMapper.bump(userId, java.time.LocalDate.now().toString(),
                Math.max(0, durationSec) / 60, first ? 1 : 0, 0, gained);
        Map<String, Object> out = new LinkedHashMap<>();
        out.put("finished", true);
        out.put("points", gained);
        out.put("totalPoints", pointService.total(userId));
        return out;
    }

    // ==================== 作业中心 ====================

    /** 我的作业：已发布作业 + 我的提交状态 */
    public List<Map<String, Object>> homeworks(long userId) {
        List<Map<String, Object>> hws = homeworkMapper.selectWithStats(null, "PUBLISHED", null);
        Map<Long, TeachHomeworkSubmit> mine = new HashMap<>();
        if (!hws.isEmpty()) {
            for (TeachHomeworkSubmit s : submitMapper.selectList(new LambdaQueryWrapper<TeachHomeworkSubmit>()
                    .eq(TeachHomeworkSubmit::getUserId, userId).eq(TeachHomeworkSubmit::getIsDeleted, 0))) {
                mine.put(s.getHomeworkId(), s);
            }
        }
        List<Map<String, Object>> out = new ArrayList<>();
        for (Map<String, Object> h : hws) {
            long hid = ((Number) h.get("id")).longValue();
            TeachHomeworkSubmit s = mine.get(hid);
            boolean graded = s != null && s.getFinalScore() != null;
            Map<String, Object> m = new LinkedHashMap<>(h);
            m.remove("questions");
            m.put("myStatus", s == null ? "TODO" : graded ? "GRADED" : "SUBMITTED");
            m.put("mySubmitId", s == null ? null : s.getId());
            m.put("myScore", s == null ? null : (s.getFinalScore() != null ? s.getFinalScore() : s.getAiScore()));
            m.put("myComment", s == null ? null : (s.getFinalComment() != null ? s.getFinalComment() : s.getAiComment()));
            m.put("myLevel", s == null ? null : s.getAiLevel());
            m.put("submitTime", s == null ? null : s.getCreateTime());
            m.put("expired", h.get("deadline") != null
                    && String.valueOf(h.get("deadline")).compareTo(LocalDateTime.now().toString()) < 0);
            out.add(m);
        }
        // 待做在前
        out.sort((a, b) -> {
            int sa = "TODO".equals(a.get("myStatus")) ? 0 : 1;
            int sb = "TODO".equals(b.get("myStatus")) ? 0 : 1;
            return sa != sb ? sa - sb : 0;
        });
        return out;
    }

    /** 作业详情：题目去掉参考答案，附我的提交 */
    public Map<String, Object> homeworkDetail(long userId, long id) {
        TeachHomework h = homeworkMapper.selectById(id);
        if (h == null || Integer.valueOf(1).equals(h.getIsDeleted())) {
            throw new BizException(BizCode.NOT_FOUND, "作业不存在");
        }
        if (!"PUBLISHED".equals(h.getStatus())) {
            throw new BizException(BizCode.PARAM_ERROR, "该作业尚未发布或已关闭");
        }
        Map<String, Object> out = new LinkedHashMap<>();
        out.put("id", h.getId());
        out.put("title", h.getTitle());
        out.put("description", h.getDescription());
        out.put("hwType", h.getHwType());
        out.put("deadline", h.getDeadline());
        out.put("textbookId", h.getTextbookId());
        out.put("chapterId", h.getChapterId());
        out.put("sessionId", h.getSessionId());
        if (h.getSessionId() != null) {
            TeachSession se = sessionMapper.selectById(h.getSessionId());
            if (se != null) out.put("sessionTitle", se.getTitle());
        }
        out.put("questions", parseQuestions(stripAnswers(h.getQuestions())));

        TeachHomeworkSubmit s = submitMapper.selectOne(new LambdaQueryWrapper<TeachHomeworkSubmit>()
                .eq(TeachHomeworkSubmit::getHomeworkId, id)
                .eq(TeachHomeworkSubmit::getUserId, userId)
                .eq(TeachHomeworkSubmit::getIsDeleted, 0)
                .last("LIMIT 1"));
        if (s != null) {
            Map<String, Object> mine = new LinkedHashMap<>();
            mine.put("id", s.getId());
            mine.put("answers", s.getAnswers());
            mine.put("status", s.getStatus());
            mine.put("aiScore", s.getAiScore());
            mine.put("aiComment", s.getAiComment());
            mine.put("aiLevel", s.getAiLevel());
            mine.put("aiDetail", s.getAiDetail());
            mine.put("finalScore", s.getFinalScore());
            mine.put("finalComment", s.getFinalComment());
            mine.put("submitTime", s.getCreateTime());
            out.put("mySubmit", mine);
            out.put("engine", engineOf(s.getAiDetail()));
        }

        // 草稿：作答中断后可以接着写
        LearnHomeworkDraft draft = draftMapper.selectOne(new LambdaQueryWrapper<LearnHomeworkDraft>()
                .eq(LearnHomeworkDraft::getHomeworkId, id)
                .eq(LearnHomeworkDraft::getUserId, userId)
                .last("LIMIT 1"));
        if (draft != null) {
            Map<String, Object> dm = new LinkedHashMap<>();
            dm.put("answers", draft.getAnswersJson());
            dm.put("elapsedSec", draft.getElapsedSec());
            dm.put("savedAt", draft.getUpdateTime());
            out.put("myDraft", dm);
        }

        // 老师复核前允许重新作答（覆盖上一次提交）
        out.put("canRedo", s == null || s.getFinalScore() == null);
        out.put("deadlinePassed", h.getDeadline() != null
                && h.getDeadline().isBefore(LocalDateTime.now()));
        return out;
    }

    /** 从批改明细里取引擎标识（llm / rule） */
    private String engineOf(String aiDetail) {
        if (aiDetail == null || aiDetail.isBlank()) return null;
        try {
            return json.readTree(aiDetail).path("engine").asText(null);
        } catch (Exception e) {
            return null;
        }
    }

    // ==================== 作业草稿 ====================

    /** 读取草稿 */
    public Map<String, Object> getDraft(long userId, long homeworkId) {
        LearnHomeworkDraft d = draftMapper.selectOne(new LambdaQueryWrapper<LearnHomeworkDraft>()
                .eq(LearnHomeworkDraft::getHomeworkId, homeworkId)
                .eq(LearnHomeworkDraft::getUserId, userId)
                .last("LIMIT 1"));
        if (d == null) return null;
        Map<String, Object> out = new LinkedHashMap<>();
        out.put("answers", d.getAnswersJson());
        out.put("elapsedSec", d.getElapsedSec());
        out.put("savedAt", d.getUpdateTime());
        out.put("version", d.getVersion());
        return out;
    }

    /** 保存草稿（防抖调用，upsert） */
    @Transactional
    public Map<String, Object> saveDraft(long userId, long homeworkId,
                                        List<Map<String, Object>> answers, int elapsedSec) {
        TeachHomework h = homeworkMapper.selectById(homeworkId);
        if (h == null || !"PUBLISHED".equals(h.getStatus())) {
            throw new BizException(BizCode.PARAM_ERROR, "作业不存在或已关闭");
        }
        LearnHomeworkDraft d = draftMapper.selectOne(new LambdaQueryWrapper<LearnHomeworkDraft>()
                .eq(LearnHomeworkDraft::getHomeworkId, homeworkId)
                .eq(LearnHomeworkDraft::getUserId, userId)
                .last("LIMIT 1"));
        String ansJson = writeJson(answers == null ? List.of() : answers);
        if (d == null) {
            d = LearnHomeworkDraft.builder()
                    .homeworkId(homeworkId).userId(userId)
                    .answersJson(ansJson).elapsedSec(Math.max(0, elapsedSec))
                    .version(1).createTime(LocalDateTime.now()).updateTime(LocalDateTime.now())
                    .build();
            draftMapper.insert(d);
        } else {
            d.setAnswersJson(ansJson);
            d.setElapsedSec(Math.max(0, elapsedSec));
            d.setVersion(d.getVersion() == null ? 2 : d.getVersion() + 1);
            d.setUpdateTime(LocalDateTime.now());
            draftMapper.updateById(d);
        }
        Map<String, Object> out = new LinkedHashMap<>();
        out.put("savedAt", d.getUpdateTime());
        out.put("version", d.getVersion());
        return out;
    }

    /** 清空草稿 */
    public void clearDraft(long userId, long homeworkId) {
        draftMapper.delete(new LambdaQueryWrapper<LearnHomeworkDraft>()
                .eq(LearnHomeworkDraft::getHomeworkId, homeworkId)
                .eq(LearnHomeworkDraft::getUserId, userId));
    }

    /** 提交作业：写入答案 → 立即 AI 批改 → 返回分数与逐题反馈（教师可后续复核覆盖） */
    @Transactional
    public Map<String, Object> submitHomework(long userId, long id, String userName,
                                              List<Map<String, Object>> answers) {
        TeachHomework h = homeworkMapper.selectById(id);
        if (h == null || !"PUBLISHED".equals(h.getStatus())) {
            throw new BizException(BizCode.PARAM_ERROR, "作业不存在或已关闭");
        }
        TeachHomeworkSubmit exist = submitMapper.selectOne(new LambdaQueryWrapper<TeachHomeworkSubmit>()
                .eq(TeachHomeworkSubmit::getHomeworkId, id)
                .eq(TeachHomeworkSubmit::getUserId, userId)
                .eq(TeachHomeworkSubmit::getIsDeleted, 0)
                .last("LIMIT 1"));
        if (exist != null && exist.getFinalScore() != null) {
            throw new BizException(BizCode.PARAM_ERROR, "该作业已由老师批改，不能重复提交");
        }
        String answersJson = writeJson(answers);
        HomeworkAiGrader.GradeResult r = grader.grade(h.getQuestions(), answersJson);

        TeachHomeworkSubmit s = exist == null ? new TeachHomeworkSubmit() : exist;
        if (exist == null) {
            s.setHomeworkId(id);
            s.setUserId(userId);
            s.setIsDeleted(0);
            s.setCreateTime(LocalDateTime.now());
        }
        s.setUserName(userName);
        s.setAnswers(answersJson);
        s.setStatus("AI_GRADED");
        s.setAiScore(r.totalScore());
        s.setAiLevel(r.level());
        s.setAiComment(r.comment());
        s.setAiDetail(writeJson(r));
        s.setAiTime(LocalDateTime.now());
        if (exist == null) submitMapper.insert(s); else submitMapper.updateById(s);

        // 交卷成功：草稿使命结束
        try { clearDraft(userId, id); } catch (Exception ignored) { }

        Map<String, Object> out = new LinkedHashMap<>();
        out.put("submitId", s.getId());
        out.put("score", r.totalScore());
        out.put("level", r.level());
        out.put("levelLabel", r.levelLabel());
        out.put("comment", r.comment());
        out.put("items", r.items());
        out.put("engine", r.engine());
        out.put("engineNote", r.engineNote());
        out.put("strengths", r.strengths());
        out.put("weaknesses", r.weaknesses());
        out.put("nextSteps", r.nextSteps());
        out.put("wordCount", r.wordCount());
        out.put("totalPoints", pointService.total(userId));
        return out;
    }

    // ==================== 我的成绩 ====================

    public Map<String, Object> grades(long userId) {
        List<Map<String, Object>> hws = homeworks(userId);
        List<Map<String, Object>> done = hws.stream()
                .filter(h -> !"TODO".equals(h.get("myStatus"))).toList();

        List<Map<String, Object>> examList = new ArrayList<>();
        // 闯关成绩：exam_result
        List<Textbook> books = textbookMapper.selectList(new LambdaQueryWrapper<Textbook>()
                .eq(Textbook::getIsDeleted, 0).eq(Textbook::getStatus, 1));
        Map<Long, String> titleOf = new HashMap<>();
        books.forEach(b -> titleOf.put(b.getId(), b.getTitle()));

        Map<String, Object> out = new LinkedHashMap<>();
        double avg = done.stream().map(h -> h.get("myScore")).filter(Objects::nonNull)
                .mapToDouble(o -> ((Number) o).doubleValue()).average().orElse(0);
        long best = done.stream().map(h -> h.get("myScore")).filter(Objects::nonNull)
                .mapToLong(o -> ((Number) o).longValue()).max().orElse(0);
        out.put("homeworkCount", done.size());
        out.put("avgScore", Math.round(avg * 10) / 10.0);
        out.put("bestScore", best);
        out.put("points", pointService.total(userId));
        out.put("rank", rankOf(userId));
        out.put("homeworks", done);
        out.put("exams", examList);
        return out;
    }

    // ==================== 工具 ====================

    /** 去掉题目里的参考答案要点，避免学员看到答案 */
    private String stripAnswers(String questionsJson) {
        if (questionsJson == null || questionsJson.isBlank()) return "[]";
        try {
            JsonNode arr = json.readTree(questionsJson);
            if (!arr.isArray()) return "[]";
            ArrayNode copy = json.createArrayNode();
            for (JsonNode q : arr) {
                ObjectNode n = ((ObjectNode) q).deepCopy();
                n.remove("refPoints");
                n.remove("answer");
                n.remove("analysis");
                copy.add(n);
            }
            return json.writeValueAsString(copy);
        } catch (Exception e) {
            return "[]";
        }
    }

    /** 把题目 JSON 字符串解析为对象数组（供前端直接渲染） */
    private List<Map<String, Object>> parseQuestions(String questionsJson) {
        try {
            JsonNode arr = json.readTree(questionsJson == null || questionsJson.isBlank() ? "[]" : questionsJson);
            List<Map<String, Object>> out = new ArrayList<>();
            for (JsonNode q : arr) out.add(json.convertValue(q, Map.class));
            return out;
        } catch (Exception e) {
            return List.of();
        }
    }

    private String writeJson(Object o) {
        try { return json.writeValueAsString(o); } catch (Exception e) { return "[]"; }
    }

    private static long num(Object o) {
        if (o == null) return 0;
        if (o instanceof Number n) return n.longValue();
        try { return Long.parseLong(String.valueOf(o).trim()); } catch (Exception e) { return 0; }
    }
}
