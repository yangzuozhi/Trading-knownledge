package com.campus.module.material;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.campus.common.BizCode;
import com.campus.common.BizException;
import com.campus.common.R;
import com.campus.module.auth.Ss;
import com.campus.module.auth.PermissionService;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;

import java.util.Map;

/** 素材查询：详情（有权限者任意看/否则仅自己的）、我的上传 */
@RestController
@RequestMapping("/api/materials")
public class MaterialQueryController {

    private final RawMaterialMapper materialMapper;
    private final PermissionService permissionService;

    public MaterialQueryController(RawMaterialMapper m, PermissionService p) {
        this.materialMapper = m; this.permissionService = p;
    }

    /** 我上传的素材（PRD 7.2 上传人视角：可看自己素材的审核进度） */
    @GetMapping("/mine")
    @PreAuthorize("@ss.hasPerm('material:upload')")
    public R<Page<RawMaterial>> mine(@RequestParam(defaultValue = "1") long page,
                                     @RequestParam(defaultValue = "20") long size,
                                     @RequestParam(required = false) String auditStatus) {
        return R.ok(materialMapper.selectPage(new Page<>(page, size),
                new LambdaQueryWrapper<RawMaterial>()
                        .eq(RawMaterial::getCreator, Ss.currentUserId())
                        .eq(auditStatus != null && !auditStatus.isBlank(), RawMaterial::getAuditStatus, auditStatus)
                        .orderByDesc(RawMaterial::getId)));
    }

    /** 详情：所属库可见者+本人可看；审核权限者可看全部（防越权，PRD 12.2） */
    @GetMapping("/{id}")
    @PreAuthorize("@ss.hasPerm('material:upload')")
    public R<Map<String, Object>> detail(@PathVariable long id) {
        Map<String, Object> m = materialMapper.selectDetailById(id);
        if (m == null) throw new BizException(BizCode.NOT_FOUND, "素材不存在");
        Object creator = m.get("creator");
        boolean isOwner = creator != null && ((Number) creator).longValue() == Ss.currentUserId();
        if (!isOwner && !permissionService.hasPerm(Ss.currentUserId(), "material:audit")) {
            throw new BizException(BizCode.FORBIDDEN, "无权查看他人素材");
        }
        return R.ok(m);
    }
}
