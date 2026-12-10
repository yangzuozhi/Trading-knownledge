-- ============================================================
-- 演示种子数据（demo seed）
-- 依赖：schema.sql 已导入
-- 密码统一为 Admin@2024（BCrypt）
-- 执行：docker exec -i campus-mysql mysql -uroot -proot123 campus < demo-seed.sql
-- ============================================================
USE campus;

SET @PWD = '$2a$10$DP5DkC.edWkAh0n6bkMGluCLXfg2tgfJr6NROF2gxLzP89cpyQJ3u';

-- ---------- 1. 多角色账号 ----------
INSERT INTO sys_user (username, password, real_name, main_role_code, org_id, status, creator) VALUES
('admin',    @PWD, '平台管理员',   'admin',    1, 1, 0),
('auditor',  @PWD, '李审核',       'auditor',  1, 1, 1),
('coach01',  @PWD, '王教练',       'coach',    1, 1, 1),
('teacher01',@PWD, '张讲师',       'teacher',  1, 1, 1),
('talent01', @PWD, '刘同学',       'talent',   1, 1, 1),
('traffic01',@PWD, '陈运营',       'traffic',  1, 1, 1),
('decision01',@PWD,'赵决策',       'decision', 1, 1, 1)
ON DUPLICATE KEY UPDATE real_name = VALUES(real_name), main_role_code = VALUES(main_role_code), password = VALUES(password);

-- ---------- 2. 副角色（一人多岗演示） ----------
DELETE FROM sys_user_role;
INSERT INTO sys_user_role (user_id, role_id, is_main)
SELECT u.id, r.id, 0 FROM sys_user u JOIN sys_role r ON r.role_code='teacher' WHERE u.username='coach01';
INSERT INTO sys_user_role (user_id, role_id, is_main)
SELECT u.id, r.id, 0 FROM sys_user u JOIN sys_role r ON r.role_code='coach' WHERE u.username='teacher01';

-- ---------- 3. 原始素材（覆盖审核状态机全状态） ----------
DELETE FROM raw_material WHERE id <= 12;
INSERT INTO raw_material (id, title, file_url, file_type, file_size, remark, secret_level, audit_status, source_loc, org_id, creator, create_time) VALUES
(1, '创业项目商业计划书撰写指南', 'materials/2026/01/bp-guide.pdf',            'pdf',   2411724, '教练团内部培训资料，讲BP十步法',                 'internal', 'PASSED',   'P12-第3章', 1, 3, DATE_SUB(NOW(), INTERVAL 26 DAY)),
(2, '商业模式画布实战拆解（含9个案例）', 'materials/2026/01/bmc-cases.pptx',    'ppt',   8912896, '九宫格画布逐格讲解，可直接用于课堂演练',           'public',   'PASSED',   'P1-P28',    1, 4, DATE_SUB(NOW(), INTERVAL 24 DAY)),
(3, '种子轮融资路演话术模板',           'materials/2026/01/pitch-script.docx', 'doc',   356515, '路演5分钟逐句台词，含投资人Q&A应答',             'position', 'PASSED',   'P2-附录A',  1, 3, DATE_SUB(NOW(), INTERVAL 22 DAY)),
(4, '用户增长：从0到1万种子用户',       'materials/2026/01/growth.mp4',        'video', 314572800,'录播课第3讲，时长42分钟',                       'public',   'PASSED',   '00:00-42:00',1, 6, DATE_SUB(NOW(), INTERVAL 20 DAY)),
(5, '财务报表三张表快速入门',           'materials/2026/02/finance-intro.pdf', 'pdf',   1887436, '面向非财务背景创业者，术语白话化',               'public',   'PASSED',   'P1-P45',    1, 4, DATE_SUB(NOW(), INTERVAL 18 DAY)),
(6, '股权分配与期权池设计',             'materials/2026/02/equity.docx',       'doc',   524288, '含4种典型股权结构对比与创始人稀释测算',           'internal', 'PASSED',   'P5-第2节',  1, 3, DATE_SUB(NOW(), INTERVAL 16 DAY)),
(7, '创业团队招聘与面试题库',           'materials/2026/02/hiring.docx',       'doc',   412672, '50道结构化面试题+评分标准',                    'internal', 'PASSED',   'P1-P30',    1, 4, DATE_SUB(NOW(), INTERVAL 14 DAY)),
(8, 'AI工具在创业中的应用场景',         'materials/2026/03/ai-tools.pptx',     'ppt',   6710886, '2026年最新AI工具盘点，含实操演示',               'public',   'AUDITING', 'P1-P36',    1, 5, DATE_SUB(NOW(), INTERVAL 5 DAY)),
(9, '线下创业沙龙录音（第七期）',       'materials/2026/03/salon7.m4a',        'audio', 157286400,'沙龙完整录音，待转写为文字素材',                 'internal', 'AUDITING', '00:00-95:00',1, 6, DATE_SUB(NOW(), INTERVAL 4 DAY)),
(10,'某竞品内部定价策略',               'materials/2026/03/competitor.xlsx',   'doc',   204800, '来源不明的竞品内部资料',                        'internal', 'REJECTED', 'S1',        1, 5, DATE_SUB(NOW(), INTERVAL 3 DAY)),
(11,'课程封面图（第二批）',             'materials/2026/03/covers.zip',        'img',   15728640,'含版权争议字体，需重新制作',                     'public',   'REJECTED', 'file-01',   1, 6, DATE_SUB(NOW(), INTERVAL 2 DAY)),
(12,'创业政策补贴申报实操',             'materials/2026/03/policy.docx',       'doc',   663552, '2026年最新补贴政策梳理，申报流程分步图解',         'public',   'PENDING',  'P1-P22',    1, 3, DATE_SUB(NOW(), INTERVAL 1 DAY)),
(13,'客户访谈记录汇总（20份）',         'materials/2026/03/interview.pdf',     'pdf',   3355443, '原始访谈记录，可用于需求分析教学案例',             'internal', 'PENDING',  'P1-P88',    1, 4, DATE_SUB(NOW(), INTERVAL 6 HOUR)),
(14,'直播带货复盘方法论',              'materials/2026/03/livestream.pdf',    'pdf',   2202010, '流量团实战复盘，含数据看板截图',                 'public',   'PENDING',  'P3-第5章',  1, 6, DATE_SUB(NOW(), INTERVAL 2 HOUR));

-- ---------- 4. 审核流水 ----------
DELETE FROM audit_log WHERE biz_type = 'material';
INSERT INTO audit_log (biz_type, biz_id, action, reason, auditor, create_time) VALUES
('material', 1, 'claim',   NULL,                         2, DATE_SUB(NOW(), INTERVAL 25 DAY)),
('material', 1, 'pass',    '内容结构清晰，可直接拆分使用', 2, DATE_SUB(NOW(), INTERVAL 25 DAY)),
('material', 2, 'claim',   NULL,                         2, DATE_SUB(NOW(), INTERVAL 23 DAY)),
('material', 2, 'pass',    '案例质量高，建议作为示范教材', 2, DATE_SUB(NOW(), INTERVAL 23 DAY)),
('material', 10,'claim',   NULL,                         2, DATE_SUB(NOW(), INTERVAL 3 DAY)),
('material', 10,'reject',  '资料来源不合法，涉及竞品商业机密，不得入库', 2, DATE_SUB(NOW(), INTERVAL 3 DAY)),
('material', 11,'claim',   NULL,                         2, DATE_SUB(NOW(), INTERVAL 2 DAY)),
('material', 11,'reject',  '字体存在版权风险，请替换为开源字体后重新提交', 2, DATE_SUB(NOW(), INTERVAL 2 DAY)),
('material', 8, 'claim',   NULL,                         2, DATE_SUB(NOW(), INTERVAL 4 DAY)),
('material', 9, 'claim',   NULL,                         2, DATE_SUB(NOW(), INTERVAL 3 DAY));

-- ---------- 5. 教材库 ----------
DELETE FROM textbook;
INSERT INTO textbook (id, title, description, content_type, difficulty, view_permission, file_url, duration, source_material_id, source_loc, main_attr, org_id, creator, create_time, status) VALUES
(1, '商业计划书十步法',       '从痛点验证到财务预测，一步步写出投资人愿意读的BP',           'pdf',  'primary', 'all',      'textbook/bp-10steps.pdf',  45, 1, 'P12-第3章', 'fa', 1, 3, DATE_SUB(NOW(), INTERVAL 24 DAY), 1),
(2, '商业模式画布实战',       '九宫格逐格拆解，配9个真实创业项目案例',                       'ppt',  'primary', 'all',      'textbook/bmc.pptx',        60, 2, 'P1-P28',    'dao',1, 4, DATE_SUB(NOW(), INTERVAL 22 DAY), 1),
(3, '5分钟路演话术',          '逐句台词+投资人Q&A应答库，练完就能上台',                      'doc',  'middle',  'role',     'textbook/pitch.docx',      30, 3, 'P2-附录A',  'shu',1, 3, DATE_SUB(NOW(), INTERVAL 20 DAY), 1),
(4, '从0到1万种子用户',       '增长的四个杠杆：渠道、内容、裂变、留存',                      'video','middle',  'role',     'textbook/growth.mp4',      42, 4, '00:00-42:00','shi',1, 6, DATE_SUB(NOW(), INTERVAL 18 DAY), 1),
(5, '财务报表三张表入门',     '资产负债表、利润表、现金流量表的白话解读',                     'pdf',  'primary', 'all',      'textbook/finance.pdf',     50, 5, 'P1-P45',    'shu',1, 4, DATE_SUB(NOW(), INTERVAL 16 DAY), 1),
(6, '股权分配与期权池设计',   '4种典型股权结构对比，创始人稀释测算模型',                     'doc',  'high',    'role',     'textbook/equity.docx',     35, 6, 'P5-第2节',  'fa', 1, 3, DATE_SUB(NOW(), INTERVAL 14 DAY), 1),
(7, '结构化面试与招聘',       '50道面试题与评分标准，搭团队不再靠感觉',                       'doc',  'middle',  'role',     'textbook/hiring.docx',     40, 7, 'P1-P30',    'xin',1, 4, DATE_SUB(NOW(), INTERVAL 12 DAY), 0),
(8, '创业者的心力管理',       '高压环境下的情绪调节与决策疲劳应对',                          'audio','high',    'password', 'textbook/mindset.mp3',     55, NULL,'P1-P18',    'xin',1, 3, DATE_SUB(NOW(), INTERVAL 8 DAY),  0);

-- ---------- 6. 教材角色适配 ----------
DELETE FROM textbook_role;
INSERT INTO textbook_role (textbook_id, role_code) VALUES
(1,'coach'),(1,'teacher'),(1,'talent'),
(2,'coach'),(2,'teacher'),
(3,'coach'),(3,'talent'),
(4,'traffic'),(4,'talent'),
(5,'talent'),(5,'decision'),
(6,'coach'),(6,'decision'),
(7,'coach'),
(8,'teacher'),(8,'talent');

-- ---------- 7. 六维属性标签 ----------
DELETE FROM textbook_attr;
INSERT INTO textbook_attr (textbook_id, attr_code, is_aux) VALUES
(1,'fa',1),(1,'shu',1),(2,'dao',1),(2,'fa',1),(3,'shu',1),(3,'qi',1),
(4,'shi',1),(4,'qi',1),(5,'shu',1),(6,'fa',1),(6,'dao',1),(7,'xin',1),(7,'shu',1),(8,'xin',1);

-- ---------- 8. 学习路径（教练团闯关） ----------
DELETE FROM study_path;
INSERT INTO study_path (id, role_code, stage_no, textbook_id, prev_stage_id) VALUES
(1, 'coach', 1, 2, NULL),
(2, 'coach', 2, 1, 1),
(3, 'coach', 3, 6, 2),
(4, 'talent', 1, 5, NULL),
(5, 'talent', 2, 3, 4),
(6, 'traffic', 1, 4, NULL);

-- ---------- 9. 试题 ----------
DELETE FROM exam_question WHERE textbook_id IN (1,2,4,5);
INSERT INTO exam_question (textbook_id, q_type, content, options_json, answer, score, analysis) VALUES
(1,'single','商业计划书中，投资人最先看的是哪一页？','["团队介绍","一句话价值主张","财务预测","市场分析"]','B',20,'投资人平均只花3分钟看BP，一句话价值主张决定是否继续读。'),
(1,'judge','BP 中的财务预测越乐观越好。','["正确","错误"]','B',20,'过度乐观的预测会直接损害可信度，建议给出保守/中性/乐观三档。'),
(1,'single','以下哪项不属于 BP 十步法的必需内容？','["痛点验证","解决方案","竞品详细参数对比表","盈利模式"]','C',20,'参数对比表是产品手册内容，BP 中只需一句话差异化说明。'),
(1,'multi','BP 中"市场"部分应包含哪些要素？','["市场规模(TAM/SAM/SOM)","增长趋势","进入时机","团队简历"]','A,B,C',20,'团队简历属于团队部分。'),
(1,'short','请用一句话写出你项目的价值主张（格式：为____提供____，解决____）。',NULL,NULL,20,'评分要点：目标用户明确、价值点具体、痛点真实。'),
(2,'single','商业模式画布中"价值主张"位于哪个位置？','["左上角","正中间","右下角","底部"]','B',25,'画布中心是价值主张，左右分别为供给端与需求端。'),
(2,'judge','商业模式画布一次只能画一个版本。','["正确","错误"]','B',25,'建议按不同客群分别画多版本，再比较取舍。'),
(4,'single','以下哪个不是种子期有效的增长杠杆？','["渠道合作","内容种草","大规模品牌广告","老带新裂变"]','C',25,'种子期预算有限，大规模品牌投放ROI极低。'),
(4,'multi','提升留存率的常见手段包括？','["新手引导优化","关键行为激励","拉新补贴","流失用户召回"]','A,B,D',25,'拉新补贴影响的是获客而非留存。'),
(5,'single','资产负债表反映的是？','["某一期间的经营成果","某一时点的财务状况","现金流入流出","股东权益变动明细"]','B',25,'资产负债表是时点数，利润表是期间数。'),
(5,'judge','利润为正就意味着公司现金流健康。','["正确","错误"]','B',25,'应收账款、存货都会占用现金，利润与现金流常背离。');

-- ---------- 10. 学习记录 ----------
DELETE FROM study_record;
INSERT INTO study_record (user_id, textbook_id, chapter_id, progress, duration, finished, last_learn_at, creator, create_time) VALUES
(3, 2, NULL, 100, 3600, 1, DATE_SUB(NOW(), INTERVAL 10 DAY), 3, DATE_SUB(NOW(), INTERVAL 12 DAY)),
(3, 1, NULL, 100, 2700, 1, DATE_SUB(NOW(), INTERVAL 8 DAY),  3, DATE_SUB(NOW(), INTERVAL 9 DAY)),
(3, 6, NULL, 45,  1200, 0, DATE_SUB(NOW(), INTERVAL 1 DAY),  3, DATE_SUB(NOW(), INTERVAL 3 DAY)),
(4, 2, NULL, 100, 3300, 1, DATE_SUB(NOW(), INTERVAL 9 DAY),  4, DATE_SUB(NOW(), INTERVAL 11 DAY)),
(4, 1, NULL, 70,  1800, 0, DATE_SUB(NOW(), INTERVAL 2 DAY),  4, DATE_SUB(NOW(), INTERVAL 5 DAY)),
(5, 5, NULL, 100, 3000, 1, DATE_SUB(NOW(), INTERVAL 7 DAY),  5, DATE_SUB(NOW(), INTERVAL 10 DAY)),
(5, 3, NULL, 100, 1800, 1, DATE_SUB(NOW(), INTERVAL 4 DAY),  5, DATE_SUB(NOW(), INTERVAL 6 DAY)),
(5, 8, NULL, 30,  900,  0, DATE_SUB(NOW(), INTERVAL 1 DAY),  5, DATE_SUB(NOW(), INTERVAL 2 DAY)),
(6, 4, NULL, 100, 2520, 1, DATE_SUB(NOW(), INTERVAL 6 DAY),  6, DATE_SUB(NOW(), INTERVAL 8 DAY)),
(6, 1, NULL, 55,  900,  0, DATE_SUB(NOW(), INTERVAL 3 DAY),  6, DATE_SUB(NOW(), INTERVAL 4 DAY)),
(7, 5, NULL, 100, 3000, 1, DATE_SUB(NOW(), INTERVAL 5 DAY),  7, DATE_SUB(NOW(), INTERVAL 7 DAY));

-- ---------- 11. 考试成绩 ----------
DELETE FROM exam_result;
INSERT INTO exam_result (user_id, textbook_id, score, passed, creator, create_time) VALUES
(3, 1, 80, 1, 3, DATE_SUB(NOW(), INTERVAL 8 DAY)),
(4, 2, 75, 1, 4, DATE_SUB(NOW(), INTERVAL 9 DAY)),
(5, 5, 100,1, 5, DATE_SUB(NOW(), INTERVAL 7 DAY)),
(5, 3, 60, 1, 5, DATE_SUB(NOW(), INTERVAL 4 DAY)),
(6, 4, 50, 0, 6, DATE_SUB(NOW(), INTERVAL 6 DAY)),
(7, 5, 75, 1, 7, DATE_SUB(NOW(), INTERVAL 5 DAY));

-- ---------- 12. 积分流水 ----------
DELETE FROM point_record;
INSERT INTO point_record (user_id, `change`, reason, biz_type, biz_id, creator, create_time) VALUES
(3, 50,  '上传素材通过审核：商业计划书撰写指南', 'material', 1,  3, DATE_SUB(NOW(), INTERVAL 25 DAY)),
(3, 30,  '通过考试：商业计划书十步法',           'exam',     1,  3, DATE_SUB(NOW(), INTERVAL 8 DAY)),
(3, 20,  '完成教材学习：商业模式画布实战',       'study',    2,  3, DATE_SUB(NOW(), INTERVAL 10 DAY)),
(4, 50,  '上传素材通过审核：商业模式画布实战',   'material', 2,  4, DATE_SUB(NOW(), INTERVAL 23 DAY)),
(4, 20,  '完成教材学习：商业模式画布实战',       'study',    2,  4, DATE_SUB(NOW(), INTERVAL 9 DAY)),
(5, 30,  '通过考试：财务报表三张表入门',         'exam',     5,  5, DATE_SUB(NOW(), INTERVAL 7 DAY)),
(5, 20,  '完成教材学习：财务报表三张表入门',     'study',    5,  5, DATE_SUB(NOW(), INTERVAL 7 DAY)),
(5, -10, '素材被驳回：竞品内部定价策略',         'material', 10, 5, DATE_SUB(NOW(), INTERVAL 3 DAY)),
(6, 50,  '上传素材通过审核：用户增长',           'material', 4,  6, DATE_SUB(NOW(), INTERVAL 20 DAY)),
(6, 20,  '完成教材学习：从0到1万种子用户',       'study',    4,  6, DATE_SUB(NOW(), INTERVAL 6 DAY)),
(7, 30,  '通过考试：财务报表三张表入门',         'exam',     5,  7, DATE_SUB(NOW(), INTERVAL 5 DAY)),
(3, 10,  '每日签到',                             'sign',     NULL,3, DATE_SUB(NOW(), INTERVAL 2 DAY)),
(5, 10,  '每日签到',                             'sign',     NULL,5, DATE_SUB(NOW(), INTERVAL 1 DAY));

-- ---------- 13. 录播课 ----------
DELETE FROM course_video;
INSERT INTO course_video (title, raw_url, play_url, duration, audit_status, textbook_id, record_mode, creator, create_time) VALUES
('第1讲 商业模式画布总览', 'videos/lesson1.mp4', '{"hls":"videos/lesson1/index.m3u8"}', 2520, 'PASSED', 2, 'screen_camera', 6, DATE_SUB(NOW(), INTERVAL 20 DAY)),
('第2讲 价值主张设计',     'videos/lesson2.mp4', '{"hls":"videos/lesson2/index.m3u8"}', 2880, 'PASSED', 2, 'screen_camera', 6, DATE_SUB(NOW(), INTERVAL 18 DAY)),
('第3讲 从0到1万种子用户','videos/lesson3.mp4', '{"hls":"videos/lesson3/index.m3u8"}', 2520, 'PASSED', 4, 'screen_camera', 6, DATE_SUB(NOW(), INTERVAL 15 DAY)),
('第4讲 财务三张表',       'videos/lesson4.mp4', NULL, 3000, 'AUDITING', 5, 'screen_only', 6, DATE_SUB(NOW(), INTERVAL 1 DAY)),
('第5讲 股权设计实务',     'videos/lesson5.mp4', NULL, NULL, 'PENDING', 6, 'digital_human', 6, DATE_SUB(NOW(), INTERVAL 3 HOUR));

-- ---------- 14. 数字人配置 ----------
DELETE FROM digital_human_config;
INSERT INTO digital_human_config (figure_code, figure_name, layout, scale, action_mode, status) VALUES
('F01', '讲师形象-小林（女）', 'bottom_right', 'medium', 'sitting',       1),
('F02', '教练形象-老周（男）', 'bottom_left',  'medium', 'standing',      1),
('F03', '讲师形象-全景',       'full_screen',  'large',  'gesture_assist',0);

-- ---------- 15. 智能体加工任务 ----------
DELETE FROM process_task;
INSERT INTO process_task (material_id, task_type, status, result_json, creator, create_time) VALUES
(8,  'suggest_tags',  'WAIT_CONFIRM', '{"tags":["dao","shi"],"reason":"内容偏方法论与趋势判断"}', 1, DATE_SUB(NOW(), INTERVAL 1 DAY)),
(9,  'suggest_split', 'WAIT_CONFIRM', '{"segments":[{"title":"沙龙开场","range":"00:00-08:30"},{"title":"嘉宾分享A","range":"08:30-42:10"},{"title":"问答环节","range":"42:10-95:00"}]}', 1, DATE_SUB(NOW(), INTERVAL 6 HOUR)),
(12, 'suggest_tags',  'RUNNING',      NULL, 1, DATE_SUB(NOW(), INTERVAL 10 MINUTE)),
(13, 'suggest_dedup', 'CONFIRMED',    '{"duplicates":[],"similar":[7],"note":"与7号素材主题相近，建议合并案例部分"}', 1, DATE_SUB(NOW(), INTERVAL 2 DAY));

-- ---------- 3.1 创作中心演示素材（V1.1 追加） ----------
DELETE FROM raw_material WHERE id IN (15, 20);
INSERT INTO raw_material (id, title, file_url, file_type, file_size, remark, secret_level, audit_status, org_id, creator) VALUES
(15, '私域流量运营实战技巧与工具', 'materials/2026/03/private-domain.pdf', 'pdf', 2048000, '微信私域运营全链路：引流、承接、转化、复购，含社群SOP模板', 'public', 'PASSED', 1, 6),
(20, 'OKR目标管理方法与落地工具',   'materials/2026/03/okr.pdf',            'pdf', 1024000, '从制定到复盘的OKR完整方法论，含对齐工具与评分模板',           'public', 'PASSED', 1, 3);

SELECT '演示数据导入完成' AS result;
