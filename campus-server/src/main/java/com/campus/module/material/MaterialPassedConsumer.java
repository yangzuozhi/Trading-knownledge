package com.campus.module.material;

import com.campus.common.BizException;
import com.campus.module.textbook.TextbookService;
import com.campus.common.BizCode;
import org.springframework.amqp.rabbit.annotation.RabbitListener;
import org.springframework.amqp.rabbit.core.RabbitTemplate;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

/**
 * 入库消费者：监听 material.passed，把通过的原始素材登记进教材库（textbook 线索），
 * 并向通知交换机发一条精准通知（PRD 7.4 审核结果精准触达）。
 * P0 简化实现：入库动作 = 复制元信息并标记 material_id 溯源；生产替换为结构化拆条流水线。
 */
@Component
public class MaterialPassedConsumer {

    private final RawMaterialMapper materialMapper;
    private final RabbitTemplate mq;
    private final TextbookService textbookService;

    public MaterialPassedConsumer(RawMaterialMapper m, RabbitTemplate mq, TextbookService ts) {
        this.materialMapper = m; this.mq = mq; this.textbookService = ts;
    }

    @RabbitListener(bindings = @org.springframework.amqp.rabbit.annotation.QueueBinding(
            value = @org.springframework.amqp.rabbit.annotation.Queue(value = "campus.material.passed", durable = "true"),
            exchange = @org.springframework.amqp.rabbit.annotation.Exchange(value = "campus.topic", type = "topic"),
            key = "material.passed"))
    @Transactional
    public void onPassed(Long materialId) {
        RawMaterial src = materialMapper.selectById(materialId);
        if (src == null) throw new BizException(BizCode.NOT_FOUND, "素材不存在: " + materialId);
        if (!"PASSED".equals(src.getAuditStatus())) return; // 幂等保护
        mq.convertAndSend("campus.notify", "material.passed",
                "素材已通过审核并入库: " + src.getTitle() + " (id=" + materialId + ")");
        // 自动生成教材草稿（下架态，教研编辑六维分类后发布）
        textbookService.createDraftFromMaterial(materialId, src.getTitle(),
                src.getFileType(), src.getFileUrl(), src.getCreator());
        // TODO(P1): 调用智能体引擎做自动拆条/打标建议（process_task 待人工确认）
    }
}
