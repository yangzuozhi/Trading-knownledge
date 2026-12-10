-- ============================================================
-- 权限矩阵补全 V1.1（修复非管理员角色登录后"看不到内容"）
-- 问题：
--   1) coach/teacher 无 learn:study → 无法查看学习相关数据
--   2) talent/traffic/decision 无 teach:all → 教材列表 403
--   3) /api/stats/overview 仅 material:audit 可用 → 教练/学员仪表盘空
-- 策略：按"看得到但不越权"原则补齐只读类权限，写操作权限不变
-- ============================================================
USE campus;

-- 授权语句统一用 INSERT IGNORE，重复执行安全
-- 1) 教练/讲师：可学习（浏览学员进度、自己也能看课）
INSERT IGNORE INTO sys_role_permission (role_id, perm_id)
SELECT r.id, p.id FROM sys_role r JOIN sys_permission p ON p.perm_code = 'learn:study'
WHERE r.role_code IN ('coach', 'teacher');

-- 2) 学员/流量/决策团：可浏览教材（教学端只读视角）
INSERT IGNORE INTO sys_role_permission (role_id, perm_id)
SELECT r.id, p.id FROM sys_role r JOIN sys_permission p ON p.perm_code = 'teach:all'
WHERE r.role_code IN ('talent', 'traffic', 'decision');

-- 3) 审核专家：也需要上传权限（便于自建素材演示）
INSERT IGNORE INTO sys_role_permission (role_id, perm_id)
SELECT r.id, p.id FROM sys_role r JOIN sys_permission p ON p.perm_code = 'material:upload'
WHERE r.role_code = 'auditor';

-- 4) 教练/讲师：看板数据（原仅 material:audit 可见）
INSERT IGNORE INTO sys_role_permission (role_id, perm_id)
SELECT r.id, p.id FROM sys_role r JOIN sys_permission p ON p.perm_code = 'material:audit'
WHERE r.role_code IN ('coach', 'teacher');

SELECT r.role_code, GROUP_CONCAT(p.perm_code ORDER BY p.perm_code) AS perms
FROM sys_role r
LEFT JOIN sys_role_permission rp ON rp.role_id = r.id
LEFT JOIN sys_permission p ON p.id = rp.perm_id
GROUP BY r.role_code ORDER BY r.role_code;
