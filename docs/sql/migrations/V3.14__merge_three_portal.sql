-- ============================================================
-- V3.14 三端合一：管理端（运营/教学）与学习端合并为同一应用
-- 管理员需要能进入学习端查看/配置学员视角 → 给 admin 角色补 learn:study
-- 幂等：已存在则跳过
-- ============================================================
INSERT INTO `sys_role_permission` (`role_id`,`perm_id`)
SELECT r.id, p.id
FROM `sys_role` r
JOIN `sys_permission` p ON p.perm_code = 'learn:study'
WHERE r.role_code = 'admin'
  AND NOT EXISTS (
    SELECT 1 FROM `sys_role_permission` rp WHERE rp.role_id = r.id AND rp.perm_id = p.id
  );

-- 三端合一后收敛权限：
-- 学员侧角色（人才/流量/决策团）只保留 learn:study，登录后直达学习端，
-- 避免早期联调时授予的 teach:all 让学员误落运营/教学端。
DELETE rp FROM `sys_role_permission` rp
JOIN `sys_role` r ON r.id = rp.role_id
JOIN `sys_permission` p ON p.id = rp.perm_id
WHERE r.role_code IN ('talent','traffic','decision')
  AND p.perm_code = 'teach:all';
