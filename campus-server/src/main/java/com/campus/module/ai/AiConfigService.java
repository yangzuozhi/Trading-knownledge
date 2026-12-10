package com.campus.module.ai;

import com.campus.common.BizCode;
import com.campus.common.BizException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.LinkedHashMap;
import java.util.Map;

/**
 * AI 模型配置服务：读写配置、连通性测试。
 *
 * <p>安全约定：API Key 只写不读——接口永远不返回明文，前端提交时若留空表示「保持不变」。</p>
 */
@Service
public class AiConfigService {

    private final AiConfigMapper mapper;
    private final LlmClient llm;

    public AiConfigService(AiConfigMapper m, LlmClient l) {
        this.mapper = m;
        this.llm = l;
    }

    /** 设置页数据 */
    public Map<String, Object> detail() {
        AiConfig db = load();
        Map<String, Object> out = new LinkedHashMap<>();
        out.put("config", llm.describe());
        out.put("presets", LlmClient.presets());
        out.put("lastTestAt", db.getLastTestAt());
        out.put("lastTestOk", db.getLastTestOk());
        out.put("lastTestMsg", db.getLastTestMsg());
        out.put("dbRow", Map.of(
                "provider", nz(db.getProvider()),
                "baseUrl", nz(db.getBaseUrl()),
                "model", nz(db.getModel()),
                "temperature", db.getTemperature() == null ? 0.3 : db.getTemperature().doubleValue(),
                "timeoutSec", db.getTimeoutSec() == null ? 60 : db.getTimeoutSec(),
                "enabled", db.getEnabled() == null ? 0 : db.getEnabled(),
                "graderEnabled", db.getGraderEnabled() == null ? 1 : db.getGraderEnabled(),
                "generatorEnabled", db.getGeneratorEnabled() == null ? 1 : db.getGeneratorEnabled(),
                "hasKey", db.getApiKey() != null && !db.getApiKey().isBlank()
        ));
        return out;
    }

    @Transactional
    public Map<String, Object> save(long userId, Map<String, Object> body) {
        AiConfig db = load();

        Object enabled = body.get("enabled");
        if (enabled != null) db.setEnabled(toInt(enabled));

        String provider = str(body.get("provider"));
        if (provider != null) db.setProvider(provider);

        String baseUrl = str(body.get("baseUrl"));
        if (baseUrl != null) db.setBaseUrl(baseUrl.trim());

        String model = str(body.get("model"));
        if (model != null) db.setModel(model.trim());

        // 只有显式传了非空 key 才覆盖；传空串表示「不变」
        String key = str(body.get("apiKey"));
        if (key != null && !key.isBlank()) {
            db.setApiKey(key.trim());
        }
        if (Boolean.TRUE.equals(body.get("clearKey"))) {
            db.setApiKey("");
        }

        Object temp = body.get("temperature");
        if (temp != null) {
            try {
                db.setTemperature(BigDecimal.valueOf(Double.parseDouble(String.valueOf(temp))));
            } catch (Exception ignored) { }
        }
        Object timeout = body.get("timeoutSec");
        if (timeout != null) db.setTimeoutSec(Math.max(5, Math.min(300, toInt(timeout))));
        Object ge = body.get("graderEnabled");
        if (ge != null) db.setGraderEnabled(toInt(ge));
        Object ge2 = body.get("generatorEnabled");
        if (ge2 != null) db.setGeneratorEnabled(toInt(ge2));

        if (Integer.valueOf(1).equals(db.getEnabled())
                && (db.getApiKey() == null || db.getApiKey().isBlank())
                && (db.getBaseUrl() == null || db.getBaseUrl().isBlank())) {
            throw new BizException(BizCode.PARAM_ERROR, "启用前请先填写 Base URL 与 API Key");
        }

        db.setUpdater(userId);
        db.setUpdateTime(LocalDateTime.now());
        mapper.updateById(db);
        llm.invalidate();
        return detail();
    }

    /** 连通性测试：可传未保存的临时配置 */
    @Transactional
    public Map<String, Object> test(long userId, Map<String, Object> body) {
        AiConfig db = load();
        String provider = strOr(body.get("provider"), db.getProvider());
        String baseUrl = strOr(body.get("baseUrl"), db.getBaseUrl());
        String model = strOr(body.get("model"), db.getModel());
        String key = str(body.get("apiKey"));
        if (key == null || key.isBlank()) key = db.getApiKey();
        double temp = 0.0;
        int timeout = db.getTimeoutSec() == null ? 60 : db.getTimeoutSec();

        LlmClient.Config cfg = new LlmClient.Config(true, provider, baseUrl, key, model,
                temp, Math.min(timeout, 30), true, true);
        long t0 = System.currentTimeMillis();
        LlmClient.Result r = llm.ping(cfg);
        long cost = System.currentTimeMillis() - t0;

        db.setLastTestAt(LocalDateTime.now());
        db.setLastTestOk(r.ok() ? 1 : 0);
        db.setLastTestMsg(r.ok()
                ? ("连通正常，耗时 " + cost + " ms，回复：" + trim(r.content(), 60))
                : trim(r.error(), 300));
        db.setUpdater(userId);
        db.setUpdateTime(LocalDateTime.now());
        mapper.updateById(db);

        Map<String, Object> out = new LinkedHashMap<>();
        out.put("ok", r.ok());
        out.put("costMs", cost);
        out.put("message", db.getLastTestMsg());
        out.put("reply", trim(r.content(), 200));
        return out;
    }

    public AiConfig load() {
        AiConfig db = mapper.selectById(1L);
        if (db == null) {
            db = AiConfig.builder().id(1L).enabled(0).provider("openai")
                    .baseUrl("https://api.openai.com/v1").apiKey("").model("gpt-4o-mini")
                    .temperature(BigDecimal.valueOf(0.3)).timeoutSec(60)
                    .graderEnabled(1).generatorEnabled(1).isDeleted(0)
                    .createTime(LocalDateTime.now()).build();
            mapper.insert(db);
        }
        return db;
    }

    private static String nz(String s) { return s == null ? "" : s; }

    private static String str(Object o) {
        if (o == null) return null;
        return String.valueOf(o);
    }

    private static String strOr(Object o, String def) {
        if (o == null) return def;
        String s = String.valueOf(o);
        return s.isBlank() ? def : s;
    }

    private static int toInt(Object o) {
        if (o instanceof Number n) return n.intValue();
        try { return (int) Double.parseDouble(String.valueOf(o)); } catch (Exception e) { return 0; }
    }

    private static String trim(String s, int max) {
        if (s == null) return "";
        s = s.replaceAll("\\s+", " ").trim();
        return s.length() <= max ? s : s.substring(0, max) + "…";
    }
}
