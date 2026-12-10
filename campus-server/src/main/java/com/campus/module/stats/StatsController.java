package com.campus.module.stats;

import com.campus.module.points.PointService;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import com.campus.common.R;
import java.util.LinkedHashMap;
import java.util.Map;

/** 运营数据看板（PRD 13）：素材漏斗 + 教材/学习/录播/积分聚合 */
@RestController
@RequestMapping("/api/stats")
public class StatsController {

    private final JdbcTemplate jdbc;
    private final PointService pointService;

    public StatsController(JdbcTemplate jdbc, PointService pointService) {
        this.jdbc = jdbc; this.pointService = pointService;
    }

    @GetMapping("/overview")
    @PreAuthorize("@ss.hasPerm('material:audit') or @ss.hasPerm('teach:all') or @ss.hasPerm('learn:study')")
    public R<Map<String, Object>> overview() {
        Map<String, Object> m = new LinkedHashMap<>();
        // 素材漏斗
        m.put("materialTotal", count("SELECT COUNT(*) FROM raw_material WHERE is_deleted=0"));
        m.put("materialPending", count("SELECT COUNT(*) FROM raw_material WHERE audit_status='PENDING'"));
        m.put("materialAuditing", count("SELECT COUNT(*) FROM raw_material WHERE audit_status='AUDITING'"));
        m.put("materialPassed", count("SELECT COUNT(*) FROM raw_material WHERE audit_status='PASSED'"));
        m.put("materialRejected", count("SELECT COUNT(*) FROM raw_material WHERE audit_status='REJECTED'"));
        // 教材
        m.put("textbookTotal", count("SELECT COUNT(*) FROM textbook WHERE is_deleted=0"));
        m.put("textbookOnline", count("SELECT COUNT(*) FROM textbook WHERE status=1"));
        // 学习
        m.put("learners", count("SELECT COUNT(DISTINCT user_id) FROM study_record"));
        m.put("studyFinished", count("SELECT COUNT(*) FROM study_record WHERE finished=1"));
        m.put("examPassRate", rate("SELECT COUNT(*) FROM exam_result",
                "SELECT COUNT(*) FROM exam_result WHERE passed=1"));
        // 录播：AUDITING 视为转码中，PASSED 视为可播放
        m.put("videoTotal", count("SELECT COUNT(*) FROM course_video WHERE is_deleted=0"));
        m.put("videoReady", count("SELECT COUNT(*) FROM course_video WHERE audit_status='PASSED'"));
        // 六维属性分布（教材数按 dao/fa/shu/qi/shi/xin）
        m.put("attrDistribution", jdbc.queryForList(
                "SELECT main_attr AS attr, COUNT(*) AS cnt FROM textbook WHERE is_deleted=0 GROUP BY main_attr"));
        // 学习进度趋势（近 14 天每日学习人次）
        m.put("studyTrend", jdbc.queryForList(
                "SELECT DATE(last_learn_at) AS d, COUNT(*) AS cnt FROM study_record " +
                "WHERE last_learn_at >= DATE_SUB(CURDATE(), INTERVAL 13 DAY) GROUP BY DATE(last_learn_at) ORDER BY d"));
        // 积分月榜 top5
        m.put("pointsTop5", pointService.topN(5));
        return R.ok(m);
    }

    /**
     * 我的工作台（每个角色登录后都能看到与自己相关的内容）。
     * 与 overview 的区别：只返回当前用户视角的数据，不做全平台经营指标暴露。
     */
    @GetMapping("/my")
    public R<Map<String, Object>> my() {
        long uid = com.campus.module.auth.Ss.currentUserId();
        Map<String, Object> m = new LinkedHashMap<>();

        // 我的积分与排名
        m.put("myPoints", count("SELECT COALESCE(SUM(`change`),0) FROM point_record WHERE user_id=" + uid));
        m.put("myRank", jdbc.queryForObject(
                "SELECT COUNT(*)+1 FROM (SELECT user_id, SUM(`change`) s FROM point_record GROUP BY user_id) t " +
                "WHERE t.s > (SELECT COALESCE(SUM(`change`),0) FROM point_record WHERE user_id=" + uid + ")", Long.class));

        // 我的素材
        m.put("myMaterialTotal", count("SELECT COUNT(*) FROM raw_material WHERE is_deleted=0 AND creator=" + uid));
        m.put("myMaterialPassed", count("SELECT COUNT(*) FROM raw_material WHERE is_deleted=0 AND creator=" + uid + " AND audit_status='PASSED'"));
        m.put("myMaterialPending", count("SELECT COUNT(*) FROM raw_material WHERE is_deleted=0 AND creator=" + uid + " AND audit_status IN ('PENDING','AUDITING')"));
        m.put("myMaterialRejected", count("SELECT COUNT(*) FROM raw_material WHERE is_deleted=0 AND creator=" + uid + " AND audit_status='REJECTED'"));

        // 我的学习
        m.put("myStudyCount", count("SELECT COUNT(*) FROM study_record WHERE user_id=" + uid));
        m.put("myStudyFinished", count("SELECT COUNT(*) FROM study_record WHERE user_id=" + uid + " AND finished=1"));
        m.put("myStudyMinutes", count("SELECT COALESCE(SUM(duration),0)/60 FROM study_record WHERE user_id=" + uid));
        m.put("myExamCount", count("SELECT COUNT(*) FROM exam_result WHERE user_id=" + uid));
        m.put("myExamPassed", count("SELECT COUNT(*) FROM exam_result WHERE user_id=" + uid + " AND passed=1"));

        // 我的待办：待我确认的智能体建议
        m.put("myAgentTasks", count("SELECT COUNT(*) FROM process_task WHERE status='WAIT_CONFIRM'"));

        // 我的最近动态（积分流水）
        m.put("myRecentPoints", jdbc.queryForList(
                "SELECT `change`, reason, DATE_FORMAT(create_time,'%m-%d %H:%i') AS ts FROM point_record " +
                "WHERE user_id=" + uid + " ORDER BY create_time DESC LIMIT 8"));

        // 我在学/可学的教材（按我的主角色适配）
        String roleCode = jdbc.queryForObject(
                "SELECT main_role_code FROM sys_user WHERE id=" + uid, String.class);
        m.put("myTextbooks", jdbc.queryForList(
                "SELECT t.id, t.title, t.main_attr, t.difficulty, t.content_type, t.duration " +
                "FROM textbook t JOIN textbook_role tr ON tr.textbook_id=t.id " +
                "WHERE t.is_deleted=0 AND t.status=1 AND tr.role_code=? ORDER BY t.id LIMIT 8", roleCode));

        // 我的闯关路径
        m.put("myPath", jdbc.queryForList(
                "SELECT sp.stage_no, sp.textbook_id, t.title, " +
                "  COALESCE((SELECT sr.progress FROM study_record sr WHERE sr.user_id=? AND sr.textbook_id=sp.textbook_id LIMIT 1),0) AS progress " +
                "FROM study_path sp JOIN textbook t ON t.id=sp.textbook_id " +
                "WHERE sp.role_code=? ORDER BY sp.stage_no", uid, roleCode));

        m.put("roleCode", roleCode);
        return R.ok(m);
    }

    private long count(String sql) {
        Long v = jdbc.queryForObject(sql, Long.class);
        return v == null ? 0 : v;
    }

    private double rate(String totalSql, String partSql) {
        long t = count(totalSql);
        return t == 0 ? 0 : Math.round(count(partSql) * 1000.0 / t) / 10.0;
    }
}
