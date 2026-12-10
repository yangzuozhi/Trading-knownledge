package com.campus.module.agent;

import com.campus.common.R;
import com.campus.module.auth.Ss;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;

/** 智能体建议：教研触发/确认/驳回（admin/auditor/coach/teacher） */
@RestController
@RequestMapping("/api/agent-tasks")
public class AgentTaskController {

    private final AgentTaskService agentTaskService;

    public AgentTaskController(AgentTaskService s) { this.agentTaskService = s; }

    @PostMapping("/materials/{materialId}/{taskType}")
    @PreAuthorize("@ss.hasPerm('material:audit')")
    public R<java.util.Map<String, Long>> create(@PathVariable long materialId,
                                                 @PathVariable String taskType) {
        return R.ok(java.util.Map.of("taskId", agentTaskService.create(Ss.currentUserId(), materialId, taskType)));
    }

    /** 待确认建议列表（教研工作台） */
    @GetMapping
    @PreAuthorize("@ss.hasPerm('material:audit')")
    public R<?> list(@RequestParam(required = false) String taskType) {
        return R.ok(agentTaskService.waitConfirm(taskType));
    }

    @PostMapping("/{id}/confirm")
    @PreAuthorize("@ss.hasPerm('material:audit')")
    public R<ProcessTask> confirm(@PathVariable long id) {
        return R.ok(agentTaskService.confirm(Ss.currentUserId(), id));
    }

    @PostMapping("/{id}/reject")
    @PreAuthorize("@ss.hasPerm('material:audit')")
    public R<Void> reject(@PathVariable long id) {
        agentTaskService.reject(Ss.currentUserId(), id);
        return R.ok(null);
    }

    /** campus-agent 内部回调（不走 @ss，token 鉴权） */
    @PostMapping("/internal/result")
    public R<Void> internalResult(@RequestHeader("X-Agent-Token") String token,
                                  @RequestParam long taskId,
                                  @RequestBody String resultJson) {
        agentTaskService.acceptResult(token, taskId, resultJson);
        return R.ok(null);
    }
}
