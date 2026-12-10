package com.campus.module.audit;

import com.campus.common.R;
import com.campus.module.auth.Ss;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/audit")
public class AuditController {

    private final AuditService auditService;

    public AuditController(AuditService auditService) { this.auditService = auditService; }

    /** 领取审核任务: PENDING -> AUDITING */
    @PostMapping("/material/{id}/claim")
    @PreAuthorize("@ss.hasPerm('material:audit')")
    public R<Void> claim(@PathVariable long id) {
        auditService.transition(AuditService.BizType.MATERIAL, id, "AUDITING", Ss.currentUserId(), null);
        return R.ok(null);
    }

    /** 审核通过: AUDITING -> PASSED，触发入库 */
    @PostMapping("/material/{id}/pass")
    @PreAuthorize("@ss.hasPerm('material:audit')")
    public R<Void> pass(@PathVariable long id) {
        auditService.transition(AuditService.BizType.MATERIAL, id, "PASSED", Ss.currentUserId(), null);
        return R.ok(null);
    }

    /** 审核驳回: AUDITING -> REJECTED，需填写理由（会精准通知上传人） */
    @PostMapping("/material/{id}/reject")
    @PreAuthorize("@ss.hasPerm('material:audit')")
    public R<Void> reject(@PathVariable long id, @RequestParam String reason) {
        auditService.transition(AuditService.BizType.MATERIAL, id, "REJECTED", Ss.currentUserId(), reason);
        return R.ok(null);
    }

    /** 审核流水（全量留痕，PRD 10.3） */
    @GetMapping("/material/{id}/history")
    @PreAuthorize("@ss.hasPerm('material:audit')")
    public R<java.util.List<java.util.Map<String, Object>>> history(@PathVariable long id) {
        return R.ok(auditService.history("material", id));
    }

    /** 待审队列（先到先审，含上传人姓名） */
    @GetMapping("/queue")
    @PreAuthorize("@ss.hasPerm('material:audit')")
    public R<java.util.List<java.util.Map<String, Object>>> queue(@RequestParam(defaultValue = "50") long limit) {
        return R.ok(auditService.queue(limit));
    }

    /** 重新提交: REJECTED -> PENDING */
    @PostMapping("/material/{id}/resubmit")
    @PreAuthorize("@ss.hasPerm('material:upload')")
    public R<Void> resubmit(@PathVariable long id) {
        auditService.transition(AuditService.BizType.MATERIAL, id, "PENDING", Ss.currentUserId(), null);
        return R.ok(null);
    }
}
