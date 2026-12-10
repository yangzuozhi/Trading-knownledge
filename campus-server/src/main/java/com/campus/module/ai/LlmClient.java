package com.campus.module.ai;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.ArrayNode;
import com.fasterxml.jackson.databind.node.ObjectNode;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

import java.math.BigDecimal;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * 大模型客户端（OpenAI 兼容协议 + Anthropic 协议）。
 *
 * <p>配置来源优先级：sys_ai_config 表 &gt; 环境变量 CAMPUS_LLM_* &gt; application.yml。
 * 任何异常都不会向上抛：统一返回 {@link Result#ok()} = false，由调用方回落到规则引擎，
 * 保证「大模型挂了，作业照样能批」。</p>
 */
@Component
public class LlmClient {

    private static final ObjectMapper JSON = new ObjectMapper();

    /** 运行期配置 */
    public record Config(boolean enabled, String provider, String baseUrl, String apiKey,
                         String model, double temperature, int timeoutSec,
                         boolean graderEnabled, boolean generatorEnabled) {
        public boolean usable() {
            return enabled && notBlank(baseUrl) && notBlank(apiKey) && notBlank(model);
        }
        public boolean usableForGrader() { return usable() && graderEnabled; }
        public boolean usableForGenerator() { return usable() && generatorEnabled; }
    }

    /** 调用结果：ok=false 时 error 带原因 */
    public record Result(boolean ok, String content, String error, long costMs) {
        public static Result fail(String msg) { return new Result(false, null, msg, 0); }
    }

    private final AiConfigMapper configMapper;
    private final HttpClient http = HttpClient.newBuilder()
            .connectTimeout(Duration.ofSeconds(10))
            .followRedirects(HttpClient.Redirect.NORMAL)
            .build();

    @Value("${campus.llm.base-url:}")
    private String envBaseUrl;
    @Value("${campus.llm.api-key:}")
    private String envApiKey;
    @Value("${campus.llm.model:}")
    private String envModel;
    @Value("${campus.llm.provider:openai}")
    private String envProvider;

    /** 配置缓存，避免每次批改都查库（10 秒） */
    private volatile Config cache;
    private volatile long cacheAt = 0;

    public LlmClient(AiConfigMapper m) {
        this.configMapper = m;
    }

    public synchronized void invalidate() {
        cache = null;
        cacheAt = 0;
    }

    /** 当前生效配置：DB &gt; 环境变量 &gt; 默认 */
    public Config config() {
        Config c = cache;
        if (c != null && System.currentTimeMillis() - cacheAt < 10_000) return c;

        AiConfig db = null;
        try {
            db = configMapper.selectById(1L);
        } catch (Exception ignored) {
            // 表还没建好等情况：走环境变量
        }

        boolean enabled;
        String provider, baseUrl, apiKey, model;
        double temp = 0.3;
        int timeout = 60;
        boolean grader = true, generator = true;

        boolean dbHasKey = db != null && notBlank(db.getApiKey());
        boolean envHasKey = notBlank(envApiKey);

        if (dbHasKey || (db != null && Integer.valueOf(1).equals(db.getEnabled()))) {
            enabled = Integer.valueOf(1).equals(db.getEnabled());
            provider = or(db.getProvider(), "openai");
            baseUrl = or(db.getBaseUrl(), envBaseUrl);
            apiKey = notBlank(db.getApiKey()) ? db.getApiKey() : envApiKey;
            model = or(db.getModel(), envModel);
            if (db.getTemperature() != null) temp = db.getTemperature().doubleValue();
            if (db.getTimeoutSec() != null && db.getTimeoutSec() > 0) timeout = db.getTimeoutSec();
            grader = !Integer.valueOf(0).equals(db.getGraderEnabled());
            generator = !Integer.valueOf(0).equals(db.getGeneratorEnabled());
        } else if (envHasKey) {
            enabled = true;
            provider = or(envProvider, "openai");
            baseUrl = or(envBaseUrl, "https://api.openai.com/v1");
            apiKey = envApiKey;
            model = envModel;
        } else {
            // 未启用：仍然把库里已填的地址/模型回显出来，方便用户在设置页继续编辑
            enabled = false;
            provider = db != null ? or(db.getProvider(), "openai") : or(envProvider, "openai");
            baseUrl = db != null ? or(db.getBaseUrl(), envBaseUrl) : (envBaseUrl == null ? "" : envBaseUrl);
            apiKey = db != null ? (db.getApiKey() == null ? "" : db.getApiKey()) : "";
            model = db != null ? or(db.getModel(), envModel) : (envModel == null ? "" : envModel);
            if (db != null) {
                if (db.getTemperature() != null) temp = db.getTemperature().doubleValue();
                if (db.getTimeoutSec() != null && db.getTimeoutSec() > 0) timeout = db.getTimeoutSec();
                grader = !Integer.valueOf(0).equals(db.getGraderEnabled());
                generator = !Integer.valueOf(0).equals(db.getGeneratorEnabled());
            }
        }

        Config built = new Config(enabled, provider, baseUrl, apiKey, model, temp, timeout, grader, generator);
        cache = built;
        cacheAt = System.currentTimeMillis();
        return built;
    }

    /** 供设置页展示（Key 打码） */
    public Map<String, Object> describe() {
        Config c = config();
        String masked = notBlank(c.apiKey())
                ? (c.apiKey().length() <= 8 ? "****"
                    : c.apiKey().substring(0, 4) + "****" + c.apiKey().substring(c.apiKey().length() - 4))
                : "";
        Map<String, Object> out = new LinkedHashMap<>();
        out.put("enabled", c.enabled());
        out.put("provider", c.provider());
        out.put("baseUrl", c.baseUrl());
        out.put("apiKeyMasked", masked);
        out.put("hasKey", notBlank(c.apiKey()));
        out.put("model", c.model());
        out.put("temperature", c.temperature());
        out.put("timeoutSec", c.timeoutSec());
        out.put("graderEnabled", c.graderEnabled());
        out.put("generatorEnabled", c.generatorEnabled());
        out.put("ready", c.usable());
        out.put("readyForGrader", c.usableForGrader());
        out.put("readyForGenerator", c.usableForGenerator());
        return out;
    }

    /** 要求模型输出 JSON 的一次对话 */
    public Result chatJson(String systemPrompt, String userPrompt, int maxTokens) {
        return chatJson(config(), systemPrompt, userPrompt, maxTokens);
    }

    public Result chatJson(Config cfg, String systemPrompt, String userPrompt, int maxTokens) {
        if (!cfg.usable()) return Result.fail("未配置可用的大模型");
        Result r = send(cfg, systemPrompt, userPrompt, maxTokens, true);
        // 部分兼容服务不认 response_format，400 时去掉该字段重试一次
        if (!r.ok() && r.error() != null && r.error().contains("400")) {
            Result r2 = send(cfg, systemPrompt, userPrompt, maxTokens, false);
            if (r2.ok()) return r2;
            return new Result(false, null, r.error() + " / 重试：" + r2.error(), r2.costMs());
        }
        return r;
    }

    private Result send(Config cfg, String systemPrompt, String userPrompt, int maxTokens, boolean jsonFormat) {
        long t0 = System.currentTimeMillis();
        try {
            HttpRequest req;
            String body;
            if ("anthropic".equalsIgnoreCase(cfg.provider())) {
                body = anthropicBody(cfg, systemPrompt, userPrompt, maxTokens);
                req = HttpRequest.newBuilder()
                        .uri(URI.create(trimSlash(cfg.baseUrl()) + "/v1/messages"))
                        .timeout(Duration.ofSeconds(cfg.timeoutSec()))
                        .header("Content-Type", "application/json")
                        .header("x-api-key", cfg.apiKey())
                        .header("anthropic-version", "2023-06-01")
                        .POST(HttpRequest.BodyPublishers.ofString(body, StandardCharsets.UTF_8))
                        .build();
            } else {
                body = openAiBody(cfg, systemPrompt, userPrompt, maxTokens, jsonFormat);
                req = HttpRequest.newBuilder()
                        .uri(URI.create(trimSlash(cfg.baseUrl()) + "/chat/completions"))
                        .timeout(Duration.ofSeconds(cfg.timeoutSec()))
                        .header("Content-Type", "application/json")
                        .header("Authorization", "Bearer " + cfg.apiKey())
                        .POST(HttpRequest.BodyPublishers.ofString(body, StandardCharsets.UTF_8))
                        .build();
            }

            HttpResponse<String> resp = http.send(req, HttpResponse.BodyHandlers.ofString(StandardCharsets.UTF_8));
            long cost = System.currentTimeMillis() - t0;
            if (resp.statusCode() / 100 != 2) {
                String msg = safeMessage(resp.body());
                return new Result(false, null, "模型返回 " + resp.statusCode() + "：" + msg, cost);
            }
            String content = extractContent(cfg.provider(), resp.body());
            if (content == null || content.isBlank()) {
                return new Result(false, null, "模型返回内容为空", cost);
            }
            return new Result(true, content, null, cost);
        } catch (java.net.http.HttpTimeoutException e) {
            return new Result(false, null, "模型调用超时（" + cfg.timeoutSec() + "s）",
                    System.currentTimeMillis() - t0);
        } catch (Exception e) {
            return new Result(false, null, "模型调用失败：" + e.getClass().getSimpleName()
                    + (e.getMessage() == null ? "" : " " + trim(e.getMessage(), 120)),
                    System.currentTimeMillis() - t0);
        }
    }

    /** 连通性测试：发一个极小的请求，验证 URL / Key / 模型名 */
    public Result ping(Config cfg) {
        if (!notBlank(cfg.baseUrl()) || !notBlank(cfg.model())) {
            return Result.fail("请先填写 Base URL 与模型名");
        }
        Config probe = new Config(true, cfg.provider(), cfg.baseUrl(), cfg.apiKey(), cfg.model(),
                0.0, Math.min(cfg.timeoutSec(), 30), true, true);
        if (!notBlank(cfg.apiKey())) return Result.fail("请先填写 API Key");
        return chatJson(probe, "你是连通性测试助手。", "只回复两个字：正常", 32);
    }

    // ---------------- 私有 ----------------

    private String openAiBody(Config c, String sys, String user, int maxTokens, boolean jsonFormat) throws Exception {
        ObjectNode root = JSON.createObjectNode();
        root.put("model", c.model());
        root.put("temperature", c.temperature());
        root.put("max_tokens", maxTokens);
        root.put("stream", false);
        ArrayNode msgs = root.putArray("messages");
        msgs.addObject().put("role", "system").put("content", sys);
        msgs.addObject().put("role", "user").put("content", user);
        if (jsonFormat) {
            // 提示模型输出 JSON 对象；部分兼容服务不支持该字段会报 400，调用方会重试
            ObjectNode fmt = root.putObject("response_format");
            fmt.put("type", "json_object");
        }
        return JSON.writeValueAsString(root);
    }

    private String anthropicBody(Config c, String sys, String user, int maxTokens) throws Exception {
        ObjectNode root = JSON.createObjectNode();
        root.put("model", c.model());
        root.put("max_tokens", maxTokens);
        root.put("temperature", c.temperature());
        root.put("system", sys);
        ArrayNode msgs = root.putArray("messages");
        msgs.addObject().put("role", "user").put("content", user);
        return JSON.writeValueAsString(root);
    }

    private String extractContent(String provider, String raw) {
        try {
            JsonNode n = JSON.readTree(raw);
            if ("anthropic".equalsIgnoreCase(provider)) {
                JsonNode content = n.path("content");
                if (content.isArray() && content.size() > 0) {
                    StringBuilder sb = new StringBuilder();
                    content.forEach(b -> {
                        if ("text".equals(b.path("type").asText())) sb.append(b.path("text").asText(""));
                    });
                    return sb.length() > 0 ? sb.toString() : null;
                }
                return null;
            }
            JsonNode choices = n.path("choices");
            if (choices.isArray() && choices.size() > 0) {
                JsonNode msg = choices.get(0).path("message");
                String c = msg.path("content").asText(null);
                if (c == null || c.isBlank()) {
                    // 部分模型把内容放在 reasoning_content
                    c = msg.path("reasoning_content").asText(null);
                }
                return c;
            }
            return null;
        } catch (Exception e) {
            return null;
        }
    }

    private String safeMessage(String body) {
        try {
            JsonNode n = JSON.readTree(body);
            String m = n.path("error").path("message").asText(null);
            if (m == null) m = n.path("message").asText(null);
            if (m == null) m = body;
            return trim(m, 200);
        } catch (Exception e) {
            return trim(body, 200);
        }
    }

    private static String trim(String s, int max) {
        if (s == null) return "";
        s = s.replaceAll("\\s+", " ").trim();
        return s.length() <= max ? s : s.substring(0, max) + "…";
    }

    private static String trimSlash(String s) {
        if (s == null) return "";
        s = s.trim();
        while (s.endsWith("/")) s = s.substring(0, s.length() - 1);
        return s;
    }

    private static boolean notBlank(String s) {
        return s != null && !s.isBlank();
    }

    private static String or(String a, String b) {
        return notBlank(a) ? a : (b == null ? "" : b);
    }

    /** 从模型回复里抽出 JSON 对象（兼容 ```json 围栏与前后废话） */
    public static String extractJson(String content) {
        if (content == null) return null;
        String s = content.trim();
        if (s.startsWith("```")) {
            int nl = s.indexOf('\n');
            if (nl > 0) s = s.substring(nl + 1);
            int fence = s.lastIndexOf("```");
            if (fence >= 0) s = s.substring(0, fence);
            s = s.trim();
        }
        int l = s.indexOf('{');
        int r = s.lastIndexOf('}');
        if (l >= 0 && r > l) return s.substring(l, r + 1);
        return s;
    }

    /** 常用提供商预设，前端下拉用 */
    public static List<Map<String, String>> presets() {
        return List.of(
                Map.of("key", "openai", "label", "OpenAI", "baseUrl", "https://api.openai.com/v1", "model", "gpt-4o-mini"),
                Map.of("key", "deepseek", "label", "DeepSeek", "baseUrl", "https://api.deepseek.com/v1", "model", "deepseek-chat"),
                Map.of("key", "moonshot", "label", "Kimi (Moonshot)", "baseUrl", "https://api.moonshot.cn/v1", "model", "moonshot-v1-8k"),
                Map.of("key", "qwen", "label", "通义千问 (DashScope)", "baseUrl", "https://dashscope.aliyuncs.com/compatible-mode/v1", "model", "qwen-plus"),
                Map.of("key", "zhipu", "label", "智谱 GLM", "baseUrl", "https://open.bigmodel.cn/api/paas/v4", "model", "glm-4-flash"),
                Map.of("key", "ollama", "label", "本地 Ollama", "baseUrl", "http://localhost:11434/v1", "model", "qwen2.5:7b"),
                Map.of("key", "anthropic", "label", "Anthropic Claude", "baseUrl", "https://api.anthropic.com", "model", "claude-3-5-sonnet-latest"),
                Map.of("key", "custom", "label", "自定义（兼容 OpenAI）", "baseUrl", "", "model", "")
        );
    }

    /** 供调试：把 BigDecimal 温度转 double（保持签名对称，避免调用方判空） */
    public static double tempOf(BigDecimal t, double def) {
        return t == null ? def : t.doubleValue();
    }
}
