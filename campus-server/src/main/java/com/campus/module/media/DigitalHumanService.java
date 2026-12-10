package com.campus.module.media;

import com.campus.common.BizCode;
import com.campus.common.BizException;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import java.util.Map;
import java.util.UUID;

/**
 * 数字人服务（PRD 6.4.4-6.4.8）：Provider 适配器模式，底层供应商可替换不锁定。
 * P0 内置 MockProvider（联调用）；P2 接 SaaS（腾讯智影/硅基智能）或自研
 * （LivePortrait + CosyVoice），按《录课系统技术方案》§3.3 结论渐进切换。
 */
@Service
public class DigitalHumanService {

    /** 供应商适配器接口：统一入参出参，屏蔽底层差异 */
    public interface DigitalHumanProvider {
        String submit(String script, String figureCode, String voiceCode);
        Map<String, Object> query(String providerTaskId);
    }

    /** P0 Mock：直接返回完成（联调打通全链路） */
    static class MockProvider implements DigitalHumanProvider {
        public String submit(String script, String figureCode, String voiceCode) {
            return "mock-" + UUID.randomUUID();
        }
        public Map<String, Object> query(String providerTaskId) {
            return Map.of("status", "DONE", "videoUrl",
                    "https://media.campus.local/dh/" + providerTaskId + ".mp4");
        }
    }

    private final DigitalHumanProvider provider;

    public DigitalHumanService(@Value("${campus.dh.provider:mock}") String providerName) {
        this.provider = switch (providerName) {
            case "mock" -> new MockProvider();
            // case "saas-tencent" -> new TencentZhiyingProvider(...);  P2 扩展点
            default -> throw new BizException(BizCode.PARAM_ERROR, "未知数字人供应商: " + providerName);
        };
    }

    /** 提交文本驱动的数字人合成任务 */
    public Map<String, Object> createTask(String script, String figureCode, String voiceCode) {
        if (script == null || script.isBlank())
            throw new BizException(BizCode.PARAM_ERROR, "讲稿不能为空");
        String providerTaskId = provider.submit(script, figureCode, voiceCode);
        return Map.of("providerTaskId", providerTaskId, "provider", provider.getClass().getSimpleName());
    }

    public Map<String, Object> query(String providerTaskId) {
        return provider.query(providerTaskId);
    }
}
