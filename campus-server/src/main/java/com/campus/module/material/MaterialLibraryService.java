package com.campus.module.material;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.campus.common.BizCode;
import com.campus.common.BizException;
import com.campus.module.auth.PermissionService;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Year;
import java.util.*;

/**
 * 素材库服务（V3.0）：建立「素材库 → 素材列表」两级结构。
 *
 * <p>业务动因：素材上传后直接进列表，素材一多就散。素材库是素材的组织容器——
 * 一次训练营、一门课程、一个专题各建一个库，素材先入库、再在库内以列表浏览，
 * 审核、供给统计、教材创作都能以库为单位进行。</p>
 *
 * <p>权限模型：建库/改库/移库 = material:upload（内容生产者）；
 * 跨库浏览全部库 = material:audit（审核者/管理者），否则只看自己负责或创建的库。</p>
 */
@Service
public class MaterialLibraryService {

    /** 库分类字典（可扩展，前端同源渲染） */
    public static final Map<String, String> CATEGORIES = new LinkedHashMap<>() {{
        put("business", "商业模式");
        put("product", "产品技术");
        put("resource", "资源对接");
        put("case", "案例复盘");
        put("media", "媒体素材");
        put("other", "其他");
    }};

    private final MaterialLibraryMapper libraryMapper;
    private final RawMaterialMapper materialMapper;
    private final PermissionService permissionService;

    public MaterialLibraryService(MaterialLibraryMapper l, RawMaterialMapper m, PermissionService p) {
        this.libraryMapper = l; this.materialMapper = m; this.permissionService = p;
    }

    /** 库列表（带实时统计）。scope=mine 只看我创建/负责的库 */
    public List<Map<String, Object>> list(long userId, String keyword, String category, boolean mineOnly) {
        boolean all = permissionService.hasPerm(userId, "material:audit") && !mineOnly;
        List<Map<String, Object>> typeDist = libraryMapper.selectAllTypeDist();
        Map<Long, List<Map<String, Object>>> distMap = new HashMap<>();
        for (Map<String, Object> d : typeDist) {
            long libId = ((Number) d.get("libraryId")).longValue();
            distMap.computeIfAbsent(libId, k -> new ArrayList<>()).add(d);
        }
        List<Map<String, Object>> result = new ArrayList<>();
        for (Map<String, Object> row : libraryMapper.selectWithStats()) {
            Long ownerId = row.get("ownerId") == null ? null : ((Number) row.get("ownerId")).longValue();
            Long creator = row.get("creator") == null ? null : ((Number) row.get("creator")).longValue();
            if (!all && !Objects.equals(ownerId, userId) && !Objects.equals(creator, userId)) continue;
            String name = String.valueOf(row.getOrDefault("name", ""));
            String desc = String.valueOf(row.getOrDefault("description", ""));
            if (keyword != null && !keyword.isBlank()
                    && !name.contains(keyword) && !desc.contains(keyword)) continue;
            if (category != null && !category.isBlank()
                    && !category.equals(row.get("category"))) continue;
            Long libId = ((Number) row.get("id")).longValue();
            row.put("typeDist", distMap.getOrDefault(libId, List.of()));
            result.add(row);
        }
        return result;
    }

    /** 库下拉选项（上传页/筛选器用，轻量版） */
    public List<Map<String, Object>> options(long userId) {
        boolean all = permissionService.hasPerm(userId, "material:audit");
        List<Map<String, Object>> opts = new ArrayList<>();
        for (Map<String, Object> row : list(userId, null, null, false)) {
            if (!all) {
                Long ownerId = row.get("ownerId") == null ? null : ((Number) row.get("ownerId")).longValue();
                Long creator = row.get("creator") == null ? null : ((Number) row.get("creator")).longValue();
                if (!Objects.equals(ownerId, userId) && !Objects.equals(creator, userId)) continue;
            }
            opts.add(Map.of(
                    "id", row.get("id"),
                    "libCode", row.get("libCode"),
                    "name", row.get("name"),
                    "category", row.get("category"),
                    "materialCount", row.get("materialCount")));
        }
        return opts;
    }

    public Map<String, Object> detail(long userId, long libraryId) {
        MaterialLibrary lib = requireLib(userId, libraryId);
        Map<String, Object> data = new LinkedHashMap<>();
        data.put("id", lib.getId());
        data.put("libCode", lib.getLibCode());
        data.put("name", lib.getName());
        data.put("description", lib.getDescription());
        data.put("category", lib.getCategory());
        data.put("categoryName", CATEGORIES.getOrDefault(lib.getCategory(), "其他"));
        data.put("ownerId", lib.getOwnerId());
        data.put("secretLevel", lib.getSecretLevel());
        data.put("createTime", lib.getCreateTime());
        long total = materialMapper.countDetail(libraryId, null, null, null, null, null, null);
        long passed = materialMapper.countDetail(libraryId, "PASSED", null, null, null, null, null);
        long pending = materialMapper.countDetail(libraryId, "PENDING", null, null, null, null, null);
        long auditing = materialMapper.countDetail(libraryId, "AUDITING", null, null, null, null, null);
        long rejected = materialMapper.countDetail(libraryId, "REJECTED", null, null, null, null, null);
        data.put("materialCount", total);
        data.put("passedCount", passed);
        data.put("pendingCount", pending);
        data.put("auditingCount", auditing);
        data.put("rejectedCount", rejected);
        data.put("typeDist", libraryMapper.selectTypeDist(libraryId));
        return data;
    }

    @Transactional
    public long create(long userId, String name, String description, String category,
                       Long ownerId, String secretLevel) {
        if (name == null || name.isBlank()) throw new BizException(BizCode.PARAM_ERROR, "素材库名称不能为空");
        if (name.length() > 100) throw new BizException(BizCode.PARAM_ERROR, "素材库名称不超过 100 字");
        long dup = libraryMapper.selectCount(new LambdaQueryWrapper<MaterialLibrary>()
                .eq(MaterialLibrary::getName, name.trim()).eq(MaterialLibrary::getIsDeleted, 0));
        if (dup > 0) throw new BizException(BizCode.PARAM_ERROR, "已存在同名素材库：" + name.trim());

        MaterialLibrary lib = new MaterialLibrary();
        lib.setLibCode(nextCode());
        lib.setName(name.trim());
        lib.setDescription(description);
        lib.setCategory(category == null || category.isBlank() ? "other" : category);
        lib.setOwnerId(ownerId == null ? userId : ownerId);
        lib.setSecretLevel(secretLevel == null || secretLevel.isBlank() ? "internal" : secretLevel);
        lib.setOrgId(1L);
        lib.setCreator(userId);
        lib.setUpdater(userId);
        lib.setIsDeleted(0);
        libraryMapper.insert(lib);
        return lib.getId();
    }

    /** 生成库编号 MAT-YYYY-NNN（同事务内 count+1，冲突由唯一索引兜底重试一次） */
    private String nextCode() {
        int year = Year.now().getValue();
        int seq = libraryMapper.countByYear(year) + 1;
        String code = String.format("MAT-%d-%03d", year, seq);
        while (libraryMapper.selectCount(new LambdaQueryWrapper<MaterialLibrary>()
                .eq(MaterialLibrary::getLibCode, code)) > 0) {
            seq++;
            code = String.format("MAT-%d-%03d", year, seq);
        }
        return code;
    }

    @Transactional
    public void update(long userId, long libraryId, String name, String description,
                       String category, Long ownerId, String secretLevel) {
        MaterialLibrary lib = requireLib(userId, libraryId);
        if (!canManage(userId, lib)) throw new BizException(BizCode.FORBIDDEN, "无权修改该素材库");
        if (name != null && !name.isBlank()) {
            long dup = libraryMapper.selectCount(new LambdaQueryWrapper<MaterialLibrary>()
                    .eq(MaterialLibrary::getName, name.trim())
                    .eq(MaterialLibrary::getIsDeleted, 0)
                    .ne(MaterialLibrary::getId, libraryId));
            if (dup > 0) throw new BizException(BizCode.PARAM_ERROR, "已存在同名素材库：" + name.trim());
            lib.setName(name.trim());
        }
        if (description != null) lib.setDescription(description);
        if (category != null && !category.isBlank()) lib.setCategory(category);
        if (ownerId != null) lib.setOwnerId(ownerId);
        if (secretLevel != null && !secretLevel.isBlank()) lib.setSecretLevel(secretLevel);
        lib.setUpdater(userId);
        libraryMapper.updateById(lib);
    }

    /** 删除库：仅空库可删（有素材必须先移走，防误删素材） */
    @Transactional
    public void delete(long userId, long libraryId) {
        MaterialLibrary lib = requireLib(userId, libraryId);
        if (!canManage(userId, lib)) throw new BizException(BizCode.FORBIDDEN, "无权删除该素材库");
        long cnt = materialMapper.countDetail(libraryId, null, null, null, null, null, null);
        if (cnt > 0) {
            throw new BizException(BizCode.ILLEGAL_STATE,
                    "该库下还有 " + cnt + " 个素材，请先移出或删除素材后再删除库");
        }
        lib.setIsDeleted(1);
        lib.setUpdater(userId);
        libraryMapper.updateById(lib);
    }

    /** 批量移库（素材在多库之间归档） */
    @Transactional
    public int moveMaterials(long userId, long targetLibraryId, List<Long> materialIds) {
        requireLib(userId, targetLibraryId);
        if (materialIds == null || materialIds.isEmpty()) return 0;
        List<RawMaterial> list = materialMapper.selectBatchIds(materialIds);
        int n = 0;
        for (RawMaterial m : list) {
            if (!canTouch(userId, m)) continue;
            m.setLibraryId(targetLibraryId);
            materialMapper.updateById(m);
            n++;
        }
        return n;
    }

    /** 库负责人候选（建库时选择） */
    public List<Map<String, Object>> ownerCandidates() {
        return libraryMapper.selectOwnerCandidates();
    }

    public MaterialLibrary requireLib(long userId, long libraryId) {        MaterialLibrary lib = libraryMapper.selectById(libraryId);
        if (lib == null || Objects.equals(lib.getIsDeleted(), 1)) {
            throw new BizException(BizCode.NOT_FOUND, "素材库不存在");
        }
        boolean all = permissionService.hasPerm(userId, "material:audit");
        if (!all && !Objects.equals(lib.getOwnerId(), userId) && !Objects.equals(lib.getCreator(), userId)) {
            throw new BizException(BizCode.FORBIDDEN, "无权访问该素材库");
        }
        return lib;
    }

    /** 上传时必须显式指定库并校验可见性 */
    public MaterialLibrary requireForUpload(long userId, Long libraryId) {
        if (libraryId == null) throw new BizException(BizCode.PARAM_ERROR, "请先选择素材库（素材必须先入库）");
        return requireLib(userId, libraryId);
    }

    private boolean canManage(long userId, MaterialLibrary lib) {
        return permissionService.hasPerm(userId, "material:audit")
                || Objects.equals(lib.getOwnerId(), userId)
                || Objects.equals(lib.getCreator(), userId);
    }

    private boolean canTouch(long userId, RawMaterial m) {
        return permissionService.hasPerm(userId, "material:audit")
                || Objects.equals(m.getCreator(), userId);
    }
}
