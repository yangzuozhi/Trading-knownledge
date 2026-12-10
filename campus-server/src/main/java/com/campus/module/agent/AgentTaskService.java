package com.campus.module.agent;

import com.campus.common.BizCode;
import com.campus.common.BizException;
import org.springframework.amqp.rabbit.core.RabbitTemplate;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import java.util.Map;
import java.util.Set;

/**
 * 智能体建议确认流（PRD 7.3 人机协同）：
 * 教研触发建议任务 → MQ 通知 campus-agent → agent 产出建议回调本服务（内部 token 鉴权）
 * → WAIT_CONFIRM → 教研人工确认/驳回 → CONFIRMED 后由业务侧消费建议结果。
 */
@Service
public class AgentTaskService {

    private static final Set<String> TYPES = Set.of("dedup", "tag", "split", "convert", "compose");

    private final ProcessTaskMapper taskMapper;
    private final RabbitTemplate mq;

    @Value("${campus.agent.token:internal-agent-token}")
    private String agentToken;

    public AgentTaskService(ProcessTaskMapper taskMapper, RabbitTemplate mq) {
        this.taskMapper = taskMapper; this.mq = mq;
    }

    /** 触发建议任务（dedup/tag/split/convert），返回 taskId */
    @Transactional
    public long create(long operatorId, long materialId, String taskType) {
        if (!TYPES.contains(taskType)) throw new BizException(BizCode.PARAM_ERROR, "非法任务类型: " + taskType);
        ProcessTask t = ProcessTask.builder()
                .materialId(materialId).taskType(taskType)
                .status("RUNNING").creator(operatorId).build();
        taskMapper.insert(t);
        mq.convertAndSend("campus.topic", "agent.task.created",
                Map.of("taskId", t.getId(), "materialId", materialId, "taskType", taskType));
        return t.getId();
    }

    /** campus-agent 回调：写入建议结果（内部 token 鉴权） */
    @Transactional
    public void acceptResult(String token, long taskId, String resultJson) {
        if (!agentToken.equals(token)) throw new BizException(BizCode.FORBIDDEN, "非法内部调用");
        acceptInternal(taskId, resultJson);
    }

    /** 模块内直调（如创作中心同步引擎），无需 token */
    @Transactional
    public void acceptInternal(long taskId, String resultJson) {
        ProcessTask t = require(taskId);
        if (!"RUNNING".equals(t.getStatus())) return; // 幂等
        t.setResultJson(resultJson);
        t.setStatus("WAIT_CONFIRM");
        taskMapper.updateById(t);
    }

    /** 人工确认：WAIT_CONFIRM -> CONFIRMED */
    @Transactional
    public ProcessTask confirm(long operatorId, long taskId) {
        ProcessTask t = require(taskId);
        if (!"WAIT_CONFIRM".equals(t.getStatus()))
            throw new BizException(BizCode.ILLEGAL_STATE, "任务不在待确认状态: " + t.getStatus());
        t.setStatus("CONFIRMED");
        t.setConfirmor(operatorId);
        taskMapper.updateById(t);
        return t;
    }

    /** 人工驳回：建议废弃（保留留痕，状态置 FAILED） */
    @Transactional
    public void reject(long operatorId, long taskId) {
        ProcessTask t = require(taskId);
        if (!"WAIT_CONFIRM".equals(t.getStatus()))
            throw new BizException(BizCode.ILLEGAL_STATE, "任务不在待确认状态: " + t.getStatus());
        t.setStatus("FAILED");
        t.setConfirmor(operatorId);
        taskMapper.updateById(t);
    }

    public java.util.List<ProcessTask> waitConfirm(String taskType) {
        var w = new com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper<ProcessTask>()
                .eq(ProcessTask::getStatus, "WAIT_CONFIRM")
                .eq(taskType != null && !taskType.isBlank(), ProcessTask::getTaskType, taskType)
                .orderByDesc(ProcessTask::getId);
        return taskMapper.selectList(w);
    }

    private ProcessTask require(long id) {
        ProcessTask t = taskMapper.selectById(id);
        if (t == null) throw new BizException(BizCode.NOT_FOUND, "加工任务不存在: " + id);
        return t;
    }
}
