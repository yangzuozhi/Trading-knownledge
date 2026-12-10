package com.campus.module.audit;

import com.campus.common.BizCode;
import com.campus.common.BizException;
import org.springframework.amqp.rabbit.core.RabbitTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import java.util.Map;
import java.util.Set;

/**
 * 审核状态机（PRD 10.3）：
 * PENDING -> AUDITING(领取) -> PASSED(通过,发MQ入库) / PENDING(退回)
 * REJECTED -> PENDING(重新提交后重审)
 * 每次流转写 audit_log 全量留痕。
 */
@Service
public class AuditService {

    public enum BizType { MATERIAL, TEXTBOOK, VIDEO }
    public enum Action { CLAIM, PASS, REJECT, RESUBMIT }

    private static final Map<String, Set<String>> TRANSITIONS = Map.of(
            "PENDING",  Set.of("AUDITING"),
            "AUDITING", Set.of("PASSED", "PENDING"),
            "REJECTED", Set.of("PENDING"));

    private final AuditMapper auditMapper;
    private final RabbitTemplate mq;

    public AuditService(AuditMapper auditMapper, RabbitTemplate mq) {
        this.auditMapper = auditMapper; this.mq = mq;
    }

    @Transactional
    public void transition(BizType type, long bizId, String target, long auditor, String reason) {
        if (type != BizType.MATERIAL) throw new BizException(BizCode.PARAM_ERROR, "P0 仅支持素材审核");
        String cur = auditMapper.selectMaterialStatus(bizId);
        if (cur == null) throw new BizException(BizCode.NOT_FOUND, "素材不存在: " + bizId);
        if (!TRANSITIONS.getOrDefault(cur, Set.of()).contains(target)) {
            throw new BizException(BizCode.ILLEGAL_STATE, "非法状态流转: " + cur + " -> " + target);
        }
        String action = switch (target) {
            case "AUDITING" -> "claim"; case "PASSED" -> "pass";
            case "REJECTED" -> "reject"; default -> "resubmit";
        };
        auditMapper.updateMaterialStatus(bizId, target);
        auditMapper.insertLog(type.name().toLowerCase(), bizId, action, reason, auditor);
        if ("PASSED".equals(target)) {
            mq.convertAndSend("campus.topic", "material.passed", bizId); // 触发入库 + 精准通知
        } else if ("REJECTED".equals(target)) {
            mq.convertAndSend("campus.topic", "material.rejected", bizId);
        }
    }

    public java.util.List<java.util.Map<String, Object>> history(String type, long bizId) {
        return auditMapper.selectHistory(type, bizId);
    }

    public java.util.List<java.util.Map<String, Object>> queue(long limit) {
        return auditMapper.selectAuditQueue("PENDING", limit);
    }
}
