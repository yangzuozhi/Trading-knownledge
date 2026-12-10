package com.campus.module.learning;

import com.campus.common.BizCode;
import com.campus.common.BizException;
import com.campus.module.learn.LearnDailyStatMapper;
import com.campus.module.points.PointService;
import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Map;

/**
 * 学练测闭环（PRD 5.4 学→测→反馈→进阶）：
 * 心跳上报进度（单调递增防作弊）→ 考试判分（60 分及格）→ 通过则记 finished 并解锁下一关 → 通过加积分。
 */
@Service
public class LearningService {

    public static final int PASS_SCORE = 60;
    public static final int POINTS_PASS = 10; // 通过一关 +10 积分

    private final StudyRecordMapper recordMapper;
    private final StudyPathMapper pathMapper;
    private final ExamMapper examMapper;
    private final PointService pointService;
    private final LearnDailyStatMapper statMapper;

    public LearningService(StudyRecordMapper r, StudyPathMapper p, ExamMapper e, PointService ps,
                           LearnDailyStatMapper ds) {
        this.recordMapper = r; this.pathMapper = p; this.examMapper = e; this.pointService = ps;
        this.statMapper = ds;
    }

    /** 心跳：进度单调递增（防回退刷进度），累计时长累加 */
    @Transactional
    public void heartbeat(long userId, long tbId, Long chapterId, int progress, int durationSec) {
        progress = Math.max(0, Math.min(100, progress));
        StudyRecord exist = recordMapper.selectOne(new LambdaQueryWrapper<StudyRecord>()
                .eq(StudyRecord::getUserId, userId)
                .eq(StudyRecord::getTextbookId, tbId)
                .eq(chapterId == null, StudyRecord::getChapterId, null)
                .eq(chapterId != null, StudyRecord::getChapterId, chapterId)
                .last("LIMIT 1"));
        if (exist == null) {
            recordMapper.insert(StudyRecord.builder()
                    .userId(userId).textbookId(tbId).chapterId(chapterId)
                    .progress(progress).duration(durationSec)
                    .finished(progress >= 100 ? 1 : 0)
                    .lastLearnAt(LocalDateTime.now()).creator(userId).isDeleted(0).build());
            return;
        }
        if (progress > exist.getProgress()) exist.setProgress(progress);
        exist.setDuration(exist.getDuration() + Math.max(0, durationSec));
        exist.setFinished(exist.getProgress() >= 100 ? 1 : 0);
        exist.setLastLearnAt(LocalDateTime.now());
        exist.setUpdater(userId);
        recordMapper.updateById(exist);
        // 每日学习时长打点（数据中心打卡日历 / 趋势图数据源）
        if (durationSec > 0) {
            statMapper.bump(userId, LocalDate.now().toString(), durationSec / 60, 0, 0, 0);
        }
    }

    /** 拉取某关考试题（不含答案） */
    public List<Map<String, Object>> questions(long tbId) {
        return examMapper.selectQuestions(tbId);
    }

    /** 交卷判分：客观题比对答案，60 分通过 → finished + 解锁下一关 + 积分 */
    @Transactional
    public Map<String, Object> submitExam(long userId, long tbId, Map<Long, String> answers) {
        List<ExamQuestion> questions = examMapper.selectAnswers(tbId);
        if (questions.isEmpty()) throw new BizException(BizCode.NOT_FOUND, "该教材暂无试题");
        int score = 0;
        for (ExamQuestion q : questions) {
            String given = answers.get(q.getId());
            if (given != null && q.getAnswer() != null && normalize(given).equals(normalize(q.getAnswer()))) {
                score += q.getScore() == null ? 10 : q.getScore();
            }
        }
        boolean passed = score >= PASS_SCORE;
        examMapper.insertResult(userId, tbId, answers.toString(), score, passed ? 1 : 0);
        if (passed) {
            touchFinished(userId, tbId);
            pointService.add(userId, POINTS_PASS, "通过关卡验证 tb=" + tbId, "exam", tbId);
        }
        return Map.of("score", score, "passed", passed, "passLine", PASS_SCORE);
    }

    /** 下一关：路径按 stage_no 排序，返回第一个未 finished 的关卡；全部完成则 finished=true */
    public Map<String, Object> nextStage(long userId, String roleCode) {
        List<StudyPath> path = pathMapper.pathOf(roleCode);
        for (StudyPath stage : path) {
            Long cnt = recordMapper.selectCount(new LambdaQueryWrapper<StudyRecord>()
                    .eq(StudyRecord::getUserId, userId)
                    .eq(StudyRecord::getTextbookId, stage.getTextbookId())
                    .eq(StudyRecord::getFinished, 1));
            if (cnt == 0) {
                return Map.of("finished", false, "stageNo", stage.getStageNo(),
                        "textbookId", stage.getTextbookId(), "prevStageId", stage.getPrevStageId());
            }
        }
        return Map.of("finished", true, "stageNo", path.size(), "textbookId", 0);
    }

    private void touchFinished(long userId, long tbId) {
        StudyRecord r = recordMapper.selectMain(userId, tbId);
        if (r == null) {
            recordMapper.insert(StudyRecord.builder()
                    .userId(userId).textbookId(tbId).progress(100).duration(0)
                    .finished(1).lastLearnAt(LocalDateTime.now()).creator(userId).isDeleted(0).build());
        } else if (r.getFinished() == 0) {
            r.setFinished(1);
            r.setUpdater(userId);
            recordMapper.updateById(r);
        }
    }

    private String normalize(String s) {
        return s.trim().toUpperCase().replaceAll("\\s+", "");
    }
}
