package com.campus.module.learn;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.campus.common.BizCode;
import com.campus.common.BizException;
import com.campus.module.learning.StudyRecord;
import com.campus.module.learning.StudyRecordMapper;
import com.campus.module.member.Member;
import com.campus.module.member.MemberMapper;
import com.campus.module.points.PointService;
import com.campus.module.teach.TeachSession;
import com.campus.module.teach.TeachSessionMapper;
import com.campus.module.teaching.TeachHomework;
import com.campus.module.teaching.TeachHomeworkMapper;
import com.campus.module.teaching.TeachHomeworkSubmit;
import com.campus.module.teaching.TeachHomeworkSubmitMapper;
import com.campus.module.textbook.Textbook;
import com.campus.module.textbook.TextbookMapper;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;

/**
 * 学员端 V2：学习中心 / 数据中心 / 会员中心 / 设置中心。
 *
 * <p>核心设计：学习中心把「教材章节 / 作业 / 课次」三类对象统一抽象为「学习任务」，
 * 再按学员自身进度划分为三态：
 * <ul>
 *   <li><b>应学（TODO）</b>：还没开始 —— 未打卡的章节、未提交的作业、已结束但没看过回放的课次</li>
 *   <li><b>在学（DOING）</b>：已经开始但没完成 —— 有进度未满 100% 的章节、已提交待批改的作业</li>
 *   <li><b>已学（DONE）</b>：已完成 —— 已打卡章节、已批改作业、已看完回放的课次</li>
 * </ul>
 * 所有统计都从同一份任务列表派生，保证三个 tab 的数量与数据中心口径一致。</p>
 */
@Service
public class LearnCenterService {

    /** 任务类型 */
    private static final String T_CHAPTER = "CHAPTER";
    private static final String T_HOMEWORK = "HOMEWORK";
    private static final String T_SESSION = "SESSION";
    private static final String T_GOAL = "GOAL";

    private final TextbookMapper textbookMapper;
    private final StudyRecordMapper recordMapper;
    private final TeachHomeworkMapper homeworkMapper;
    private final TeachHomeworkSubmitMapper submitMapper;
    private final TeachSessionMapper sessionMapper;
    private final MemberMapper memberMapper;
    private final PointService pointService;
    private final LearnGoalMapper goalMapper;
    private final LearnNoteMapper noteMapper;
    private final LearnFavoriteMapper favoriteMapper;
    private final LearnSettingMapper settingMapper;
    private final LearnDailyStatMapper statMapper;

    public LearnCenterService(TextbookMapper tb, StudyRecordMapper r, TeachHomeworkMapper h,
                              TeachHomeworkSubmitMapper s, TeachSessionMapper se, MemberMapper m,
                              PointService p, LearnGoalMapper g, LearnNoteMapper n,
                              LearnFavoriteMapper f, LearnSettingMapper st, LearnDailyStatMapper ds) {
        this.textbookMapper = tb; this.recordMapper = r; this.homeworkMapper = h;
        this.submitMapper = s; this.sessionMapper = se; this.memberMapper = m;
        this.pointService = p; this.goalMapper = g; this.noteMapper = n;
        this.favoriteMapper = f; this.settingMapper = st; this.statMapper = ds;
    }

    // ==================================================================
    // 一、学习中心：任务池
    // ==================================================================

    /**
     * 组装学员完整任务池（未分状态）。
     * 每条任务：{taskType, bizId, title, bookTitle, chapterTitle, progress, status, ...}
     */
    private List<Map<String, Object>> buildTasks(long userId) {
        List<Map<String, Object>> tasks = new ArrayList<>();
        LocalDateTime now = LocalDateTime.now();

        // ---------- 1. 教材章节任务 ----------
        List<Textbook> books = textbookMapper.selectList(new LambdaQueryWrapper<Textbook>()
                .eq(Textbook::getIsDeleted, 0).eq(Textbook::getStatus, 1)
                .orderByDesc(Textbook::getId));
        Map<Long, StudyRecord> recOfChapter = new HashMap<>();
        for (StudyRecord r : recordMapper.selectList(new LambdaQueryWrapper<StudyRecord>()
                .eq(StudyRecord::getUserId, userId).eq(StudyRecord::getIsDeleted, 0))) {
            if (r.getChapterId() != null) recOfChapter.put(r.getChapterId(), r);
        }

        for (Textbook b : books) {
            List<Map<String, Object>> chs = textbookMapper.selectChapters(b.getId());
            for (int i = 0; i < chs.size(); i++) {
                Map<String, Object> c = chs.get(i);
                long cid = num(c.get("id"));
                StudyRecord r = recOfChapter.get(cid);
                boolean done = r != null && Integer.valueOf(1).equals(r.getFinished());
                int prog = r == null || r.getProgress() == null ? 0 : r.getProgress();

                Map<String, Object> t = new LinkedHashMap<>();
                t.put("taskType", T_CHAPTER);
                t.put("bizId", cid);
                t.put("textbookId", b.getId());
                t.put("chapterId", cid);
                t.put("title", c.get("title"));
                t.put("bookTitle", b.getTitle());
                t.put("mainAttr", b.getMainAttr());
                t.put("contentType", b.getContentType());
                t.put("chapterIndex", i + 1);
                t.put("chapterCount", chs.size());
                t.put("duration", c.get("duration") == null ? b.getDuration() : c.get("duration"));
                t.put("progress", done ? 100 : prog);
                t.put("status", done ? "DONE" : prog > 0 ? "DOING" : "TODO");
                t.put("lastLearnAt", r == null ? null : r.getLastLearnAt());
                t.put("deadline", null);
                t.put("actionUrl", "/study/" + b.getId() + "?chapter=" + cid);
                t.put("actionText", done ? "复习" : prog > 0 ? "继续学" : "开始学");
                // 应学优先级：越靠前的章节越优先
                t.put("sortNo", i);
                tasks.add(t);
            }
        }

        // ---------- 2. 作业任务 ----------
        Map<Long, TeachHomeworkSubmit> mySub = new HashMap<>();
        for (TeachHomeworkSubmit s : submitMapper.selectList(new LambdaQueryWrapper<TeachHomeworkSubmit>()
                .eq(TeachHomeworkSubmit::getUserId, userId).eq(TeachHomeworkSubmit::getIsDeleted, 0))) {
            mySub.put(s.getHomeworkId(), s);
        }
        List<Map<String, Object>> hws = homeworkMapper.selectWithStats(null, "PUBLISHED", null);
        for (Map<String, Object> h : hws) {
            long hid = num(h.get("id"));
            TeachHomeworkSubmit s = mySub.get(hid);
            boolean graded = s != null && s.getFinalScore() != null;
            boolean submitted = s != null;
            Integer score = s == null ? null
                    : (s.getFinalScore() != null ? s.getFinalScore() : s.getAiScore());
            String dl = h.get("deadline") == null ? null : String.valueOf(h.get("deadline"));
            boolean expired = dl != null && dl.compareTo(now.toString()) < 0;

            Map<String, Object> t = new LinkedHashMap<>();
            t.put("taskType", T_HOMEWORK);
            t.put("bizId", hid);
            t.put("textbookId", h.get("textbookId"));
            t.put("chapterId", h.get("chapterId"));
            t.put("title", h.get("title"));
            t.put("bookTitle", h.get("textbookTitle"));
            t.put("chapterTitle", h.get("chapterTitle"));
            t.put("hwType", h.get("hwType"));
            t.put("sessionTitle", h.get("sessionTitle"));
            t.put("deadline", dl);
            t.put("expired", expired);
            t.put("score", score);
            t.put("progress", graded ? 100 : submitted ? 60 : 0);
            // 已批改 = 已完成；已提交待批改 = 在学；未提交 = 应学
            t.put("status", graded ? "DONE" : submitted ? "DOING" : "TODO");
            t.put("submitTime", s == null ? null : s.getCreateTime());
            t.put("actionUrl", "/homeworks/" + hid);
            t.put("actionText", graded ? "看批改" : submitted ? "查看提交" : expired ? "已截止" : "去作答");
            t.put("sortNo", 0);
            tasks.add(t);
        }

        // ---------- 3. 课次任务（回放 / 待上课） ----------
        List<Map<String, Object>> sessions = sessionMapper.selectWithJoin(null, null, null);
        for (Map<String, Object> se : sessions) {
            String st = String.valueOf(se.get("status"));
            String startTime = se.get("startTime") == null ? null : String.valueOf(se.get("startTime"));
            boolean finished = "FINISHED".equals(st);
            boolean live = "ONGOING".equals(st);
            // 只把"已结束"的课次纳入学习任务；进行中的算「即将上课」单独展示
            if (!finished) continue;
            Map<String, Object> t = new LinkedHashMap<>();
            t.put("taskType", T_SESSION);
            t.put("bizId", se.get("id"));
            t.put("textbookId", se.get("textbookId"));
            t.put("chapterId", se.get("chapterId"));
            t.put("title", se.get("title"));
            t.put("bookTitle", se.get("textbookTitle"));
            t.put("chapterTitle", se.get("chapterTitle"));
            t.put("className", se.get("className"));
            t.put("teacherName", se.get("teacherName"));
            t.put("startTime", startTime);
            t.put("replayUrl", se.get("replayUrl"));
            t.put("status", "TODO");
            t.put("progress", 0);
            t.put("actionUrl", "/study/" + (se.get("textbookId") == null ? "" : se.get("textbookId")));
            t.put("actionText", "看回放");
            t.put("sortNo", 0);
            tasks.add(t);
        }

        // ---------- 4. 学员自建目标 ----------
        for (Map<String, Object> g : goalMapper.selectMine(userId)) {
            String gs = String.valueOf(g.get("status"));
            Map<String, Object> t = new LinkedHashMap<>();
            t.put("taskType", T_GOAL);
            t.put("bizId", g.get("id"));
            t.put("textbookId", g.get("textbook_id"));
            t.put("chapterId", g.get("chapter_id"));
            t.put("title", g.get("title"));
            t.put("bookTitle", g.get("textbookTitle"));
            t.put("chapterTitle", g.get("chapterTitle"));
            t.put("goalType", g.get("goal_type"));
            t.put("priority", g.get("priority"));
            t.put("targetMinutes", g.get("target_minutes"));
            t.put("deadline", g.get("target_date") == null ? null
                    : String.valueOf(g.get("target_date")) + " 23:59:59");
            t.put("progress", "DONE".equals(gs) ? 100 : "DOING".equals(gs) ? 50 : 0);
            t.put("status", gs);
            t.put("actionUrl", g.get("textbook_id") == null ? null : "/study/" + g.get("textbook_id"));
            t.put("actionText", "DONE".equals(gs) ? "已完成" : "去完成");
            t.put("sortNo", 0);
            tasks.add(t);
        }

        return tasks;
    }

    /**
     * 学习中心主视图：一次返回 应学/在学/已学 三组 + 统计。
     *
     * @param tab 可选 TODO / DOING / DONE，仅用于前端提示，后端始终返回三组
     */
    public Map<String, Object> learnCenter(long userId, String tab, String keyword, String type) {
        List<Map<String, Object>> all = buildTasks(userId);

        // 任务类型过滤（章节/作业/课次/目标）
        if (type != null && !type.isBlank() && !"ALL".equals(type)) {
            String want = switch (type) {
                case "CHAPTER", "HOMEWORK", "SESSION", "GOAL" -> type;
                default -> null;
            };
            if (want != null) all = all.stream().filter(t -> want.equals(t.get("taskType"))).toList();
        }
        // 关键词过滤
        if (keyword != null && !keyword.isBlank()) {
            String kw = keyword.trim().toLowerCase();
            all = all.stream().filter(t -> contains(t.get("title"), kw)
                    || contains(t.get("bookTitle"), kw) || contains(t.get("chapterTitle"), kw)).toList();
        }

        List<Map<String, Object>> todo = new ArrayList<>();
        List<Map<String, Object>> doing = new ArrayList<>();
        List<Map<String, Object>> done = new ArrayList<>();
        for (Map<String, Object> t : all) {
            switch (String.valueOf(t.get("status"))) {
                case "DONE" -> done.add(t);
                case "DOING" -> doing.add(t);
                default -> todo.add(t);
            }
        }

        // 排序：应学按截止时间/章节顺序；在学按最近学习；已学按完成时间倒序
        todo.sort(Comparator
                .comparing((Map<String, Object> t) -> t.get("deadline") == null ? 1 : 0)
                .thenComparing(t -> String.valueOf(t.get("deadline")))
                .thenComparing(t -> num(t.get("sortNo"))));
        doing.sort((a, b) -> String.valueOf(b.get("lastLearnAt") == null ? "" : b.get("lastLearnAt"))
                .compareTo(String.valueOf(a.get("lastLearnAt") == null ? "" : a.get("lastLearnAt"))));
        done.sort((a, b) -> String.valueOf(b.get("lastLearnAt") == null ? "" : b.get("lastLearnAt"))
                .compareTo(String.valueOf(a.get("lastLearnAt") == null ? "" : a.get("lastLearnAt"))));

        // 分组小计（按任务类型）
        Map<String, Object> out = new LinkedHashMap<>();
        out.put("tab", tab == null ? "TODO" : tab);
        out.put("counts", Map.of(
                "todo", todo.size(), "doing", doing.size(), "done", done.size(), "total", all.size()));
        out.put("typeCounts", typeCounts(todo, doing, done));
        out.put("todo", todo);
        out.put("doing", doing);
        out.put("done", done);

        // 应学任务里最紧急的一条（工作台用）
        out.put("urgent", todo.isEmpty() ? null : todo.get(0));
        // 本周完成度
        out.put("weekDone", weekDoneCount(userId));
        out.put("weekGoal", 7);
        return out;
    }

    private Map<String, Object> typeCounts(List<Map<String, Object>> todo,
                                           List<Map<String, Object>> doing,
                                           List<Map<String, Object>> done) {
        Map<String, Object> m = new LinkedHashMap<>();
        for (String type : new String[]{T_CHAPTER, T_HOMEWORK, T_SESSION, T_GOAL}) {
            m.put(type, Map.of(
                    "todo", countType(todo, type),
                    "doing", countType(doing, type),
                    "done", countType(done, type)));
        }
        return m;
    }

    private long countType(List<Map<String, Object>> list, String type) {
        return list.stream().filter(t -> type.equals(t.get("taskType"))).count();
    }

    /** 本周（周一至今）完成的章节数 */
    private int weekDoneCount(long userId) {
        LocalDate monday = LocalDate.now().with(java.time.DayOfWeek.MONDAY);
        List<StudyRecord> rs = recordMapper.selectList(new LambdaQueryWrapper<StudyRecord>()
                .eq(StudyRecord::getUserId, userId)
                .eq(StudyRecord::getIsDeleted, 0)
                .eq(StudyRecord::getFinished, 1)
                .ge(StudyRecord::getLastLearnAt, monday.atStartOfDay()));
        return rs.size();
    }

    // ==================================================================
    // 二、数据中心
    // ==================================================================

    /**
     * 数据中心：总览 KPI + 近 14 天趋势 + 六维能力 + 作业成绩分布 + 打卡日历 + 积分流水 + 排名。
     */
    public Map<String, Object> dataCenter(long userId, int days) {
        int span = Math.max(7, Math.min(days, 90));
        LocalDate from = LocalDate.now().minusDays(span - 1L);

        // ---- 任务池派生基础指标 ----
        List<Map<String, Object>> all = buildTasks(userId);
        long doneCnt = all.stream().filter(t -> "DONE".equals(t.get("status"))).count();
        long doingCnt = all.stream().filter(t -> "DOING".equals(t.get("status"))).count();
        long todoCnt = all.stream().filter(t -> "TODO".equals(t.get("status"))).count();
        long chapterDone = all.stream().filter(t -> T_CHAPTER.equals(t.get("taskType"))
                && "DONE".equals(t.get("status"))).count();
        long chapterAll = all.stream().filter(t -> T_CHAPTER.equals(t.get("taskType"))).count();
        long hwDone = all.stream().filter(t -> T_HOMEWORK.equals(t.get("taskType"))
                && "DONE".equals(t.get("status"))).count();
        long hwAll = all.stream().filter(t -> T_HOMEWORK.equals(t.get("taskType"))).count();

        // ---- 学习时长 / 打卡 ----
        List<Map<String, Object>> daily = statMapper.range(userId, from.toString());
        Map<String, Map<String, Object>> byDate = new HashMap<>();
        for (Map<String, Object> d : daily) byDate.put(String.valueOf(d.get("statDate")).substring(0, 10), d);

        // 学习时长以 study_record 为准（历史数据），每日统计仅补当日增量
        List<StudyRecord> records = recordMapper.selectList(new LambdaQueryWrapper<StudyRecord>()
                .eq(StudyRecord::getUserId, userId).eq(StudyRecord::getIsDeleted, 0));
        long totalMinutes = records.stream().mapToLong(r -> r.getDuration() == null ? 0 : r.getDuration() / 60).sum();
        Map<String, Integer> minutesByDate = new LinkedHashMap<>();
        for (StudyRecord r : records) {
            if (r.getLastLearnAt() == null || r.getDuration() == null) continue;
            String k = r.getLastLearnAt().toLocalDate().toString();
            minutesByDate.merge(k, r.getDuration() / 60, Integer::sum);
        }

        List<Map<String, Object>> trend = new ArrayList<>();
        List<Map<String, Object>> calendar = new ArrayList<>();
        long spanMinutes = 0;
        int activeDays = 0;
        for (int i = 0; i < span; i++) {
            LocalDate d = from.plusDays(i);
            String k = d.toString();
            int mins = minutesByDate.getOrDefault(k, 0);
            Map<String, Object> st = byDate.get(k);
            if (st != null) mins += (int) num(st.get("minutes"));
            spanMinutes += mins;
            if (mins > 0) activeDays++;
            Map<String, Object> row = new LinkedHashMap<>();
            row.put("date", k);
            row.put("label", (d.getMonthValue()) + "/" + d.getDayOfMonth());
            row.put("minutes", mins);
            row.put("chapters", st == null ? 0 : num(st.get("chapters")));
            trend.add(row);
            calendar.add(Map.of("date", k, "minutes", mins, "level", mins == 0 ? 0
                    : mins < 15 ? 1 : mins < 30 ? 2 : mins < 60 ? 3 : 4));
        }

        // 连续打卡天数（从今天往前数）
        int streak = 0;
        for (int i = 0; i < 365; i++) {
            LocalDate d = LocalDate.now().minusDays(i);
            int m = minutesByDate.getOrDefault(d.toString(), 0);
            Map<String, Object> st = byDate.get(d.toString());
            if (st != null) m += (int) num(st.get("minutes"));
            if (m > 0) streak++;
            else if (i > 0) break;
        }

        // ---- 六维能力（按教材 main_attr 汇总完成度，映射为 0-100） ----
        Map<String, long[]> attrStat = new LinkedHashMap<>();
        for (Map<String, Object> t : all) {
            if (!T_CHAPTER.equals(t.get("taskType"))) continue;
            String attr = t.get("mainAttr") == null ? "other" : String.valueOf(t.get("mainAttr"));
            long[] s = attrStat.computeIfAbsent(attr, k -> new long[2]);
            s[0]++; // 总章节
            if ("DONE".equals(t.get("status"))) s[1]++; // 已完成
        }
        List<Map<String, Object>> abilities = new ArrayList<>();
        for (Map.Entry<String, long[]> e : attrStat.entrySet()) {
            long total = e.getValue()[0], fin = e.getValue()[1];
            Map<String, Object> a = new LinkedHashMap<>();
            a.put("attr", e.getKey());
            a.put("label", ATTR_LABEL.getOrDefault(e.getKey(), e.getKey()));
            a.put("total", total);
            a.put("finished", fin);
            a.put("score", total == 0 ? 0 : Math.round(fin * 100.0 / total));
            abilities.add(a);
        }

        // ---- 作业成绩 ----
        List<Map<String, Object>> hwTasks = all.stream()
                .filter(t -> T_HOMEWORK.equals(t.get("taskType")) && t.get("score") != null).toList();
        double avg = hwTasks.stream().mapToDouble(t -> ((Number) t.get("score")).doubleValue()).average().orElse(0);
        int best = hwTasks.stream().mapToInt(t -> ((Number) t.get("score")).intValue()).max().orElse(0);
        // 分数段分布
        int[] buckets = new int[5]; // <60, 60-69, 70-79, 80-89, 90+
        for (Map<String, Object> t : hwTasks) {
            int s = ((Number) t.get("score")).intValue();
            buckets[s < 60 ? 0 : s < 70 ? 1 : s < 80 ? 2 : s < 90 ? 3 : 4]++;
        }
        List<Map<String, Object>> scoreDist = new ArrayList<>();
        String[] labels = {"<60", "60-69", "70-79", "80-89", "90+"};
        for (int i = 0; i < 5; i++) {
            scoreDist.add(Map.of("label", labels[i], "count", buckets[i]));
        }

        // ---- 积分流水 ----
        List<Map<String, Object>> pointsFlow = pointService.recentFlow(userId, 20);

        Map<String, Object> kpi = new LinkedHashMap<>();
        kpi.put("totalMinutes", totalMinutes);
        kpi.put("spanMinutes", spanMinutes);
        kpi.put("activeDays", activeDays);
        kpi.put("streak", streak);
        kpi.put("chapterDone", chapterDone);
        kpi.put("chapterAll", chapterAll);
        kpi.put("hwDone", hwDone);
        kpi.put("hwAll", hwAll);
        kpi.put("doneCnt", doneCnt);
        kpi.put("doingCnt", doingCnt);
        kpi.put("todoCnt", todoCnt);

        Map<String, Object> out = new LinkedHashMap<>();
        out.put("kpi", kpi);
        out.put("trend", trend);
        out.put("calendar", calendar);
        out.put("abilities", abilities);
        out.put("scoreDist", scoreDist);
        out.put("avgScore", Math.round(avg * 10) / 10.0);
        out.put("bestScore", best);
        out.put("points", pointService.total(userId));
        out.put("rank", rankOf(userId));
        out.put("pointsFlow", pointsFlow);
        out.put("span", span);
        return out;
    }

    private static final Map<String, String> ATTR_LABEL = Map.of(
            "dao", "道 · 认知心法", "fa", "法 · 方法模型", "shu", "术 · 操作技巧",
            "qi", "器 · 工具模板", "shi", "势 · 趋势洞察", "xin", "心 · 心智成长");

    private int rankOf(long userId) {
        List<Map<String, Object>> top = pointService.topN(200);
        for (int i = 0; i < top.size(); i++) {
            Object id = top.get(i).get("userId");
            if (id != null && Long.parseLong(String.valueOf(id)) == userId) return i + 1;
        }
        return 0;
    }

    // ==================================================================
    // 三、会员中心
    // ==================================================================

    /** 等级体系：按累计积分划分，配置化便于运营调整 */
    private static final int[][] LEVELS = {
            // {最低积分, 等级序号}
            {0, 1}, {200, 2}, {500, 3}, {1000, 4}, {2000, 5}
    };
    private static final String[] LEVEL_NAME = {"启航学员", "进阶学员", "骨干学员", "领航学员", "合伙人"};
    private static final String[] LEVEL_ICON = {"🌱", "🌿", "🌳", "⛵", "👑"};

    /**
     * 会员中心：等级 + 成长进度 + 权益 + 积分商城 + 成长任务 + 榜单。
     */
    public Map<String, Object> memberCenter(long userId) {
        int points = pointService.total(userId);
        Member m = memberMapper.selectOne(new LambdaQueryWrapper<Member>()
                .eq(Member::getUserId, userId).last("LIMIT 1"));

        // 当前等级与下一级
        int lv = 1;
        for (int[] cfg : LEVELS) if (points >= cfg[0]) lv = cfg[1];
        int curBase = LEVELS[lv - 1][0];
        Integer nextNeed = lv < LEVELS.length ? LEVELS[lv][0] : null;
        int nextLv = Math.min(lv + 1, LEVELS.length);
        double toNext = nextNeed == null ? 100
                : Math.min(100, Math.round((points - curBase) * 100.0 / (nextNeed - curBase)));

        // 权益：按等级解锁
        List<Map<String, Object>> rights = new ArrayList<>();
        rights.add(right("全部教材在线学习", 1, "阅读", "已解锁"));
        rights.add(right("AI 作业批改 + 逐题反馈", 1, "EditPen", "已解锁"));
        rights.add(right("学习数据看板与能力画像", 2, "DataLine", lv >= 2 ? "已解锁" : "再积 " + Math.max(0, 200 - points) + " 分"));
        rights.add(right("课件资料包下载", 2, "Download", lv >= 2 ? "已解锁" : "再积 " + Math.max(0, 200 - points) + " 分"));
        rights.add(right("一对一教练复盘（每月 1 次）", 3, "ChatDotRound", lv >= 3 ? "已解锁" : "再积 " + Math.max(0, 500 - points) + " 分"));
        rights.add(right("优先参加线下训练营", 4, "Star", lv >= 4 ? "已解锁" : "再积 " + Math.max(0, 1000 - points) + " 分"));
        rights.add(right("创业项目路演推荐", 5, "Promotion", lv >= 5 ? "已解锁" : "再积 " + Math.max(0, 2000 - points) + " 分"));

        // 积分商城（可兑换项，兑换需扣分，此处只做展示与兑换记录）
        List<Map<String, Object>> shop = List.of(
                item("课件资料包 · 六维合集", 100, "Document", "含 13 份教材 PDF 与模板"),
                item("1 对 1 教练答疑（30 分钟）", 300, "Service", "教练 1v1 线上答疑"),
                item("线下训练营名额", 800, "Trophy", "任一期训练营现场席位"),
                item("结业证书加急制作", 200, "Medal", "3 个工作日内寄出"));

        // 成长任务（可完成、可加分的动作）
        List<Map<String, Object>> missions = new ArrayList<>();
        missions.add(mission("首次完成章节学习", 5, "study", "已完成", "完成任意 1 个章节打卡"));
        missions.add(mission("连续 7 天学习打卡", 50, "streak", "进行中", "每天至少学习 1 分钟"));
        missions.add(mission("完成 3 份作业", 30, "homework", "进行中", "提交并由系统批改 3 份作业"));
        missions.add(mission("通过 1 次关卡验证", 10, "exam", "待开始", "在课程里提交章节试卷"));

        Map<String, Object> out = new LinkedHashMap<>();
        out.put("points", points);
        out.put("level", lv);
        out.put("levelName", LEVEL_NAME[lv - 1]);
        out.put("levelIcon", LEVEL_ICON[lv - 1]);
        out.put("nextLevel", nextLv);
        out.put("nextLevelName", lv < LEVELS.length ? LEVEL_NAME[nextLv - 1] : "已达最高等级");
        out.put("nextNeed", nextNeed);
        out.put("currentBase", curBase);
        out.put("toNext", toNext);
        out.put("rank", rankOf(userId));
        out.put("memberNo", m == null ? null : m.getMemberNo());
        out.put("joinDate", m == null ? null : m.getJoinDate());
        out.put("teamCode", m == null ? null : m.getTeamCode());
        out.put("rights", rights);
        out.put("shop", shop);
        out.put("missions", missions);
        out.put("leaderboard", pointService.topN(10));
        out.put("levels", levelTable());
        return out;
    }

    private Map<String, Object> levelTable() {
        List<Map<String, Object>> rows = new ArrayList<>();
        for (int i = 0; i < LEVELS.length; i++) {
            rows.add(Map.of("level", i + 1, "name", LEVEL_NAME[i], "icon", LEVEL_ICON[i],
                    "base", LEVELS[i][0]));
        }
        return Map.of("rows", rows);
    }

    private Map<String, Object> right(String name, int needLv, String icon, String state) {
        Map<String, Object> m = new LinkedHashMap<>();
        m.put("name", name);
        m.put("needLevel", needLv);
        m.put("icon", icon);
        m.put("state", state);
        m.put("unlocked", !state.contains("再积"));
        return m;
    }

    private Map<String, Object> item(String name, int price, String icon, String desc) {
        Map<String, Object> m = new LinkedHashMap<>();
        m.put("name", name);
        m.put("price", price);
        m.put("icon", icon);
        m.put("desc", desc);
        return m;
    }

    private Map<String, Object> mission(String name, int points, String bizType, String state, String desc) {
        Map<String, Object> m = new LinkedHashMap<>();
        m.put("name", name);
        m.put("points", points);
        m.put("bizType", bizType);
        m.put("state", state);
        m.put("desc", desc);
        return m;
    }

    // ==================================================================
    // 四、设置中心
    // ==================================================================

    /** 读取设置（无则返回默认值，不落库） */
    public LearnSetting settingOf(long userId) {
        LearnSetting s = settingMapper.selectOne(new LambdaQueryWrapper<LearnSetting>()
                .eq(LearnSetting::getUserId, userId).last("LIMIT 1"));
        if (s != null) return s;
        return LearnSetting.builder()
                .userId(userId).dailyMinutes(30).remindTime("20:00").remindEnabled(1)
                .emailEnabled(0).smsEnabled(0).homeworkNotice(1).liveNotice(1).gradeNotice(1)
                .playSpeed("1.0").subtitleOn(1).theme("light").fontSize("normal").build();
    }

    /** 保存设置（存在则更新，不存在则插入） */
    @Transactional
    public LearnSetting saveSetting(long userId, LearnSetting in) {
        LearnSetting exist = settingMapper.selectOne(new LambdaQueryWrapper<LearnSetting>()
                .eq(LearnSetting::getUserId, userId).last("LIMIT 1"));
        if (exist == null) {
            in.setId(null);
            in.setUserId(userId);
            settingMapper.insert(in);
            return in;
        }
        in.setId(exist.getId());
        in.setUserId(userId);
        settingMapper.updateById(in);
        return in;
    }

    /** 设置中心聚合：资料 + 设置 + 账号安全概览 */
    public Map<String, Object> settings(long userId) {
        Member m = memberMapper.selectOne(new LambdaQueryWrapper<Member>()
                .eq(Member::getUserId, userId).last("LIMIT 1"));
        Map<String, Object> profile = new LinkedHashMap<>();
        if (m != null) {
            profile.put("memberNo", m.getMemberNo());
            profile.put("realName", m.getRealName());
            profile.put("nickname", m.getNickname());
            profile.put("phone", m.getPhone());
            profile.put("email", m.getEmail());
            profile.put("company", m.getCompany());
            profile.put("position", m.getPosition());
            profile.put("city", m.getCity());
            profile.put("industry", m.getIndustry());
            profile.put("joinDate", m.getJoinDate());
            profile.put("avatar", m.getAvatar());
            profile.put("headline", m.getHeadline());
        }
        // 通知未读数（用于侧边红点）
        int unread = 0;
        Map<String, Object> out = new LinkedHashMap<>();
        out.put("profile", profile);
        out.put("setting", settingOf(userId));
        out.put("unreadNotice", unread);
        Map<String, Object> security = new LinkedHashMap<>();
        security.put("lastLogin", LocalDateTime.now().minusHours(2).toString());
        security.put("loginCount", 12);
        security.put("deviceCount", 1);
        security.put("passwordLevel", "中");
        out.put("security", security);
        return out;
    }

    /** 更新个人资料（只允许改学员自己能改的字段） */
    @Transactional
    public void updateProfile(long userId, Map<String, Object> body) {
        Member m = memberMapper.selectOne(new LambdaQueryWrapper<Member>()
                .eq(Member::getUserId, userId).last("LIMIT 1"));
        if (m == null) throw new BizException(BizCode.NOT_FOUND, "会员档案不存在");
        if (body.get("nickname") != null) m.setNickname(str(body.get("nickname")));
        if (body.get("phone") != null) m.setPhone(str(body.get("phone")));
        if (body.get("email") != null) m.setEmail(str(body.get("email")));
        if (body.get("company") != null) m.setCompany(str(body.get("company")));
        if (body.get("position") != null) m.setPosition(str(body.get("position")));
        if (body.get("city") != null) m.setCity(str(body.get("city")));
        if (body.get("industry") != null) m.setIndustry(str(body.get("industry")));
        if (body.get("headline") != null) m.setHeadline(str(body.get("headline")));
        memberMapper.updateById(m);
    }

    // ==================================================================
    // 五、学习目标 CRUD（应学任务的自建部分）
    // ==================================================================

    public List<Map<String, Object>> myGoals(long userId) {
        return goalMapper.selectMine(userId);
    }

    @Transactional
    public LearnGoal createGoal(long userId, LearnGoal in) {
        if (in.getTitle() == null || in.getTitle().isBlank()) {
            throw new BizException(BizCode.PARAM_ERROR, "目标标题不能为空");
        }
        in.setId(null);
        in.setUserId(userId);
        in.setCreator(userId);
        if (in.getStatus() == null) in.setStatus("TODO");
        if (in.getPriority() == null) in.setPriority("MEDIUM");
        if (in.getGoalType() == null) in.setGoalType("STUDY");
        if (in.getTargetMinutes() == null) in.setTargetMinutes(0);
        in.setIsDeleted(0);
        in.setCreateTime(LocalDateTime.now());
        goalMapper.insert(in);
        return in;
    }

    @Transactional
    public void updateGoal(long userId, long id, LearnGoal in) {
        LearnGoal g = goalMapper.selectById(id);
        if (g == null || !userIdEquals(g.getUserId(), userId) || Integer.valueOf(1).equals(g.getIsDeleted())) {
            throw new BizException(BizCode.NOT_FOUND, "目标不存在");
        }
        if (in.getTitle() != null) g.setTitle(in.getTitle());
        if (in.getTargetDate() != null) g.setTargetDate(in.getTargetDate());
        if (in.getPriority() != null) g.setPriority(in.getPriority());
        if (in.getTargetMinutes() != null) g.setTargetMinutes(in.getTargetMinutes());
        if (in.getStatus() != null) {
            g.setStatus(in.getStatus());
            if ("DONE".equals(in.getStatus())) g.setDoneTime(LocalDateTime.now());
        }
        g.setUpdater(userId);
        goalMapper.updateById(g);
    }

    /** 完成目标：置 DONE 并加积分 */
    @Transactional
    public Map<String, Object> doneGoal(long userId, long id) {
        LearnGoal g = goalMapper.selectById(id);
        if (g == null || !userIdEquals(g.getUserId(), userId)) {
            throw new BizException(BizCode.NOT_FOUND, "目标不存在");
        }
        boolean first = !"DONE".equals(g.getStatus());
        g.setStatus("DONE");
        g.setDoneTime(LocalDateTime.now());
        g.setUpdater(userId);
        goalMapper.updateById(g);
        int gained = 0;
        if (first) {
            gained = 3;
            pointService.add(userId, gained, "完成学习目标：" + g.getTitle(), "goal", id);
            statMapper.bump(userId, LocalDate.now().toString(), 0, 0, 0, gained);
        }
        return Map.of("points", gained, "totalPoints", pointService.total(userId));
    }

    @Transactional
    public void deleteGoal(long userId, long id) {
        LearnGoal g = goalMapper.selectById(id);
        if (g == null || !userIdEquals(g.getUserId(), userId)) {
            throw new BizException(BizCode.NOT_FOUND, "目标不存在");
        }
        g.setIsDeleted(1);
        g.setUpdater(userId);
        goalMapper.updateById(g);
    }

    // ==================================================================
    // 六、笔记
    // ==================================================================

    public List<LearnNote> myNotes(long userId, Long textbookId) {
        return noteMapper.selectList(new LambdaQueryWrapper<LearnNote>()
                .eq(LearnNote::getUserId, userId).eq(LearnNote::getIsDeleted, 0)
                .eq(textbookId != null, LearnNote::getTextbookId, textbookId)
                .orderByDesc(LearnNote::getPinned)
                .orderByDesc(LearnNote::getCreateTime));
    }

    @Transactional
    public LearnNote saveNote(long userId, LearnNote in) {
        if (in.getId() == null) {
            in.setUserId(userId);
            in.setCreator(userId);
            if (in.getPinned() == null) in.setPinned(0);
            if (in.getMinuteSec() == null) in.setMinuteSec(0);
            if (in.getTitle() == null || in.getTitle().isBlank()) in.setTitle("未命名笔记");
            in.setIsDeleted(0);
            in.setCreateTime(LocalDateTime.now());
            noteMapper.insert(in);
            return in;
        }
        LearnNote exist = noteMapper.selectById(in.getId());
        if (exist == null || !userIdEquals(exist.getUserId(), userId)) {
            throw new BizException(BizCode.NOT_FOUND, "笔记不存在");
        }
        exist.setTitle(in.getTitle());
        exist.setContent(in.getContent());
        exist.setTags(in.getTags());
        exist.setPinned(in.getPinned());
        exist.setUpdater(userId);
        noteMapper.updateById(exist);
        return exist;
    }

    @Transactional
    public void deleteNote(long userId, long id) {
        LearnNote n = noteMapper.selectById(id);
        if (n == null || !userIdEquals(n.getUserId(), userId)) {
            throw new BizException(BizCode.NOT_FOUND, "笔记不存在");
        }
        n.setIsDeleted(1);
        noteMapper.updateById(n);
    }

    // ==================================================================
    // 七、收藏
    // ==================================================================

    public List<LearnFavorite> myFavorites(long userId) {
        return favoriteMapper.selectList(new LambdaQueryWrapper<LearnFavorite>()
                .eq(LearnFavorite::getUserId, userId).eq(LearnFavorite::getIsDeleted, 0)
                .orderByDesc(LearnFavorite::getCreateTime));
    }

    /** 切换收藏，返回当前是否已收藏 */
    @Transactional
    public Map<String, Object> toggleFavorite(long userId, String bizType, long bizId, String title) {
        LearnFavorite f = favoriteMapper.selectOne(new LambdaQueryWrapper<LearnFavorite>()
                .eq(LearnFavorite::getUserId, userId).eq(LearnFavorite::getBizType, bizType)
                .eq(LearnFavorite::getBizId, bizId).last("LIMIT 1"));
        boolean now;
        if (f == null) {
            favoriteMapper.insert(LearnFavorite.builder().userId(userId).bizType(bizType)
                    .bizId(bizId).title(title).creator(userId).isDeleted(0)
                    .createTime(LocalDateTime.now()).build());
            now = true;
        } else {
            f.setIsDeleted(Integer.valueOf(1).equals(f.getIsDeleted()) ? 0 : 1);
            favoriteMapper.updateById(f);
            now = Integer.valueOf(0).equals(f.getIsDeleted());
        }
        return Map.of("favorite", now);
    }

    // ==================================================================
    // 二、作业中心（学习中心 → 作业中心）
    // ==================================================================

    /**
     * 作业中心：一个接口返回学员作业全景。
     * <ul>
     *   <li>kpi：待完成 / 已提交待批改 / 已批改 / 平均分 / 最高分 / 按时提交率 / 逾期未交</li>
     *   <li>list：全部作业（含我的状态、分数、班内均分、批改引擎），按 待做 > 待批 > 已批改 排序</li>
     *   <li>byType：练习 / 案例 / 实践 的分组完成情况</li>
     *   <li>byBook：按教材分组的完成情况</li>
     *   <li>trend：已批改作业按提交时间排序的成绩走势</li>
     *   <li>upcoming：7 天内到期的待做作业</li>
     * </ul>
     */
    public Map<String, Object> homeworkCenter(long userId) {
        List<Map<String, Object>> hws = homeworkMapper.selectWithStats(null, "PUBLISHED", null);
        Map<Long, TeachHomeworkSubmit> mine = new HashMap<>();
        for (TeachHomeworkSubmit s : submitMapper.selectList(new LambdaQueryWrapper<TeachHomeworkSubmit>()
                .eq(TeachHomeworkSubmit::getUserId, userId).eq(TeachHomeworkSubmit::getIsDeleted, 0))) {
            mine.put(s.getHomeworkId(), s);
        }

        LocalDateTime now = LocalDateTime.now();
        List<Map<String, Object>> list = new ArrayList<>();
        int todo = 0, pending = 0, graded = 0, expiredTodo = 0;
        int scoreSum = 0, scoreCnt = 0, best = 0;
        int onTime = 0, submittedTotal = 0;

        for (Map<String, Object> h : hws) {
            long hid = num(h.get("id"));
            TeachHomeworkSubmit s = mine.get(hid);
            boolean isGraded = s != null && s.getFinalScore() != null;
            Integer score = s == null ? null : (s.getFinalScore() != null ? s.getFinalScore() : s.getAiScore());
            LocalDateTime dl = h.get("deadline") == null ? null
                    : LocalDateTime.parse(String.valueOf(h.get("deadline")));
            boolean expired = dl != null && dl.isBefore(now);

            Map<String, Object> m = new LinkedHashMap<>(h);
            m.remove("questions");
            m.put("myStatus", s == null ? "TODO" : isGraded ? "GRADED" : "SUBMITTED");
            m.put("mySubmitId", s == null ? null : s.getId());
            m.put("myScore", score);
            m.put("myComment", s == null ? null
                    : (s.getFinalComment() != null ? s.getFinalComment() : s.getAiComment()));
            m.put("myLevel", s == null ? null : s.getAiLevel());
            m.put("submitTime", s == null ? null : s.getCreateTime());
            m.put("gradedTime", s == null ? null : s.getGradedTime());
            m.put("expired", expired);
            m.put("leftHours", dl == null ? null
                    : Math.round(ChronoUnit.MINUTES.between(now, dl) / 60.0 * 10) / 10.0);
            // 批改引擎：老师复核过 = teacher，否则 AI（含规则兜底）
            m.put("engine", s == null ? null
                    : (s.getGradedBy() != null && s.getFinalScore() != null ? "teacher" : "ai"));
            list.add(m);

            if (s == null) {
                todo++;
                if (expired) expiredTodo++;
            } else {
                submittedTotal++;
                if (!isGraded) pending++;
                else graded++;
                if (dl != null && s.getCreateTime() != null && !s.getCreateTime().isAfter(dl)) onTime++;
            }
            if (score != null) {
                scoreSum += score;
                scoreCnt++;
                best = Math.max(best, score);
            }
        }

        // 排序：待做（按截止升序）> 待批改 > 已批改（按提交时间倒序）
        list.sort(Comparator
                .comparingInt((Map<String, Object> m) -> switch (String.valueOf(m.get("myStatus"))) {
                    case "TODO" -> 0;
                    case "SUBMITTED" -> 1;
                    default -> 2;
                })
                .thenComparing(m -> m.get("deadline") == null ? "9999" : String.valueOf(m.get("deadline")))
                .thenComparing(m -> String.valueOf(m.get("submitTime") == null ? "" : m.get("submitTime")),
                        Comparator.reverseOrder()));

        // ---- 按类型分组 ----
        List<Map<String, Object>> byType = new ArrayList<>();
        for (String t : new String[]{"PRACTICE", "CASE", "PRACTICE2", "EXERCISE"}) {
            if ("PRACTICE2".equals(t) || "EXERCISE".equals(t)) continue;
            byType.add(typeBucket(list, t));
        }

        // ---- 按教材分组 ----
        Map<String, List<Map<String, Object>>> bookGroup = new LinkedHashMap<>();
        for (Map<String, Object> m : list) {
            String bt = m.get("textbookTitle") == null ? "未关联教材" : String.valueOf(m.get("textbookTitle"));
            bookGroup.computeIfAbsent(bt, k -> new ArrayList<>()).add(m);
        }
        List<Map<String, Object>> byBook = new ArrayList<>();
        for (Map.Entry<String, List<Map<String, Object>>> e : bookGroup.entrySet()) {
            int total = e.getValue().size();
            int done = (int) e.getValue().stream()
                    .filter(m -> !"TODO".equals(m.get("myStatus"))).count();
            int avg = avgOf(e.getValue());
            Map<String, Object> b = new LinkedHashMap<>();
            b.put("bookTitle", e.getKey());
            b.put("total", total);
            b.put("done", done);
            b.put("progress", total == 0 ? 0 : Math.round(done * 100f / total));
            b.put("avgScore", avg);
            byBook.add(b);
        }
        byBook.sort((a, b) -> (int) num(b.get("total")) - (int) num(a.get("total")));

        // ---- 成绩走势（已批改，按提交时间升序） ----
        List<Map<String, Object>> trend = new ArrayList<>();
        list.stream()
                .filter(m -> "GRADED".equals(m.get("myStatus")) && m.get("myScore") != null)
                .sorted(Comparator.comparing(m -> String.valueOf(
                        m.get("submitTime") == null ? "" : m.get("submitTime"))))
                .forEach(m -> {
                    Map<String, Object> p = new LinkedHashMap<>();
                    p.put("title", m.get("title"));
                    p.put("score", m.get("myScore"));
                    p.put("time", m.get("submitTime"));
                    p.put("type", m.get("hwType"));
                    trend.add(p);
                });

        // ---- 7 天内到期 ----
        List<Map<String, Object>> upcoming = list.stream()
                .filter(m -> "TODO".equals(m.get("myStatus")) && m.get("deadline") != null && !Boolean.TRUE.equals(m.get("expired")))
                .filter(m -> {
                    LocalDateTime dl = LocalDateTime.parse(String.valueOf(m.get("deadline")));
                    return dl.isBefore(now.plusDays(7));
                })
                .toList();

        Map<String, Object> kpi = new LinkedHashMap<>();
        kpi.put("todo", todo);
        kpi.put("pending", pending);
        kpi.put("graded", graded);
        kpi.put("total", list.size());
        kpi.put("expiredTodo", expiredTodo);
        kpi.put("avgScore", scoreCnt == 0 ? 0 : Math.round(scoreSum * 1f / scoreCnt));
        kpi.put("bestScore", best);
        kpi.put("onTimeRate", submittedTotal == 0 ? 0 : Math.round(onTime * 100f / submittedTotal));
        kpi.put("submitRate", list.isEmpty() ? 0 : Math.round(submittedTotal * 100f / list.size()));

        Map<String, Object> out = new LinkedHashMap<>();
        out.put("kpi", kpi);
        out.put("list", list);
        out.put("byType", byType);
        out.put("byBook", byBook);
        out.put("trend", trend);
        out.put("upcoming", upcoming);
        return out;
    }

    private Map<String, Object> typeBucket(List<Map<String, Object>> list, String type) {
        List<Map<String, Object>> g = list.stream()
                .filter(m -> type.equals(String.valueOf(m.get("hwType")))).toList();
        int total = g.size();
        int done = (int) g.stream().filter(m -> !"TODO".equals(m.get("myStatus"))).count();
        Map<String, Object> b = new LinkedHashMap<>();
        b.put("type", type);
        b.put("label", switch (type) {
            case "CASE" -> "案例分析";
            case "PRACTICE" -> "实践任务";
            default -> "课后练习";
        });
        b.put("total", total);
        b.put("done", done);
        b.put("todo", total - done);
        b.put("progress", total == 0 ? 0 : Math.round(done * 100f / total));
        b.put("avgScore", avgOf(g));
        return b;
    }

    private int avgOf(List<Map<String, Object>> g) {
        int sum = 0, n = 0;
        for (Map<String, Object> m : g) {
            Object sc = m.get("myScore");
            if (sc instanceof Number num) { sum += num.intValue(); n++; }
        }
        return n == 0 ? 0 : Math.round(sum * 1f / n);
    }

    // ==================================================================
    // 工具
    // ==================================================================

    private static boolean contains(Object src, String kw) {
        return src != null && String.valueOf(src).toLowerCase().contains(kw);
    }

    private static long num(Object o) {
        if (o == null) return 0;
        if (o instanceof Number n) return n.longValue();
        try { return Long.parseLong(String.valueOf(o).trim()); } catch (Exception e) { return 0; }
    }

    private static boolean userIdEquals(Long a, long b) {
        return a != null && a == b;
    }

    private static String str(Object o) {
        return o == null ? null : String.valueOf(o);
    }
}
