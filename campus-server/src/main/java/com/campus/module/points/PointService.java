package com.campus.module.points;


import org.apache.ibatis.annotations.Param;

import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import java.util.List;
import java.util.Map;

/** 积分服务（PRD 9）：流水入 point_record，排行榜 Redis ZSet（月榜 key 按月滚动） */
@Service
public class PointService {

    private final PointRecordMapper pointMapper;
    private final StringRedisTemplate redis;

    public PointService(PointRecordMapper pointMapper, StringRedisTemplate redis) {
        this.pointMapper = pointMapper; this.redis = redis;
    }

    private String monthKey() {
        return "rank:points:" + java.time.LocalDate.now().toString().substring(0, 7);
    }

    @Transactional
    public void add(long userId, int change, String reason, String bizType, long bizId) {
        pointMapper.insert(userId, change, reason, bizType, bizId);
        redis.opsForZSet().incrementScore(monthKey(), String.valueOf(userId), change);
    }

    public int total(long userId) { return pointMapper.totalOf(userId); }

    /** 我的积分流水（最新 N 条） */
    public List<Map<String, Object>> recentFlow(long userId, int limit) {
        return pointMapper.recentOf(userId, limit);
    }

    /** 月榜 key（对外暴露，便于运维排查/重建） */
    public String currentMonthKey() { return monthKey(); }

    /**
     * 从 point_record 流水重建当月 ZSet 榜（Redis 重启/数据迁移后补偿用）。
     * 幂等：先 DEL 再全量回填。
     */
    public int rebuildMonthRank() {
        String key = monthKey();
        redis.delete(key);
        List<Map<String, Object>> rows = pointMapper.sumByUserInMonth(
                java.time.LocalDate.now().withDayOfMonth(1).toString());
        for (Map<String, Object> r : rows) {
            Object uid = r.get("user_id");
            Object sum = r.get("total");
            if (uid == null || sum == null) continue;
            redis.opsForZSet().add(key, String.valueOf(uid), ((Number) sum).doubleValue());
        }
        return rows.size();
    }

    /** 月度排行榜 top N：member=userId, score=积分；附带真实姓名便于看板直接展示 */
    public List<Map<String, Object>> topN(int n) {
        var tuples = redis.opsForZSet().reverseRangeWithScores(monthKey(), 0, n - 1L);
        List<Map<String, Object>> out = new java.util.ArrayList<>();
        if (tuples == null || tuples.isEmpty()) {
            // 榜单缺失（如 Redis 首次启动）自动从流水重建，保证看板不空
            rebuildMonthRank();
            tuples = redis.opsForZSet().reverseRangeWithScores(monthKey(), 0, n - 1L);
        }
        if (tuples == null) return out;
        int rank = 1;
        for (var t : tuples) {
            String uid = String.valueOf(t.getValue());
            Map<String, Object> item = new java.util.LinkedHashMap<>();
            item.put("rank", rank++);
            item.put("userId", uid);
            item.put("realName", pointMapper.nameOf(Long.parseLong(uid)));
            item.put("points", t.getScore() == null ? 0 : t.getScore().intValue());
            out.add(item);
        }
        return out;
    }
}
