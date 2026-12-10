-- V3.5 会员中心：会员主页 / 会员简介 / 会员详情 三档展示所需的档案字段
-- 说明：会员中心的名片与档案字段统一沉淀到 member 表（结构化、可筛选可排序），
--       V3.4 的内置动态字段（行业/自我介绍/照片/微信/创业阶段/院校）数据在此回填后停用，
--       自定义扩展字段仍走 member_field_def / member_field_value。

-- ---------- 1. 幂等加列 ----------
DROP PROCEDURE IF EXISTS `add_column_if_absent`;
DELIMITER $$
CREATE PROCEDURE `add_column_if_absent`(IN tbl VARCHAR(64), IN col VARCHAR(64), IN ddl TEXT)
BEGIN
  IF NOT EXISTS (SELECT 1 FROM information_schema.COLUMNS
                 WHERE TABLE_SCHEMA = DATABASE() AND TABLE_NAME = tbl AND COLUMN_NAME = col) THEN
    SET @s = CONCAT('ALTER TABLE `', tbl, '` ADD COLUMN ', ddl);
    PREPARE stmt FROM @s; EXECUTE stmt; DEALLOCATE PREPARE stmt;
  END IF;
END$$
DELIMITER ;

-- 形象与基本
CALL add_column_if_absent('member','avatar',        "`avatar` VARCHAR(255) DEFAULT NULL COMMENT '头像 URL'");
CALL add_column_if_absent('member','photo',         "`photo` VARCHAR(255) DEFAULT NULL COMMENT '形象照 / 项目图'");
CALL add_column_if_absent('member','nickname',      "`nickname` VARCHAR(32) DEFAULT NULL COMMENT '昵称/花名'");
CALL add_column_if_absent('member','gender',        "`gender` VARCHAR(8) NOT NULL DEFAULT 'unknown' COMMENT '性别 unknown/male/female'");
CALL add_column_if_absent('member','birthday',      "`birthday` DATE DEFAULT NULL COMMENT '生日'");
CALL add_column_if_absent('member','work_years',    "`work_years` INT DEFAULT NULL COMMENT '从业年限'");
-- 职业与项目
CALL add_column_if_absent('member','title',         "`title` VARCHAR(64) DEFAULT NULL COMMENT '对外头衔，如 商业模式教练·连续创业者'");
CALL add_column_if_absent('member','industry',      "`industry` VARCHAR(64) DEFAULT NULL COMMENT '所属行业'");
CALL add_column_if_absent('member','startup_stage', "`startup_stage` VARCHAR(32) DEFAULT NULL COMMENT '创业阶段 idea/seed/pre_a/series_a/growth/mature'");
CALL add_column_if_absent('member','company_intro', "`company_intro` VARCHAR(500) DEFAULT NULL COMMENT '公司/项目简介'");
CALL add_column_if_absent('member','school',        "`school` VARCHAR(128) DEFAULT NULL COMMENT '毕业院校'");
-- 简介展示
CALL add_column_if_absent('member','headline',      "`headline` VARCHAR(64) DEFAULT NULL COMMENT '一句话介绍（名片标语）'");
CALL add_column_if_absent('member','intro',         "`intro` TEXT DEFAULT NULL COMMENT '个人详细介绍'");
CALL add_column_if_absent('member','expertise',     "`expertise` VARCHAR(255) DEFAULT NULL COMMENT '擅长领域，逗号分隔'");
CALL add_column_if_absent('member','offer',         "`offer` VARCHAR(255) DEFAULT NULL COMMENT '可提供的资源'");
CALL add_column_if_absent('member','need',          "`need` VARCHAR(255) DEFAULT NULL COMMENT '需要的资源/诉求'");
CALL add_column_if_absent('member','tags',          "`tags` VARCHAR(255) DEFAULT NULL COMMENT '个人标签，逗号分隔'");
-- 联系方式
CALL add_column_if_absent('member','wechat',        "`wechat` VARCHAR(64) DEFAULT NULL COMMENT '微信'");
CALL add_column_if_absent('member','website',       "`website` VARCHAR(255) DEFAULT NULL COMMENT '个人主页/公众号/社交链接'");
-- 运营位
CALL add_column_if_absent('member','view_count',    "`view_count` INT NOT NULL DEFAULT 0 COMMENT '名片访问量'");
CALL add_column_if_absent('member','featured',      "`featured` TINYINT NOT NULL DEFAULT 0 COMMENT '是否推荐到会员主页'");

DROP PROCEDURE IF EXISTS `add_column_if_absent`;

-- ---------- 2. 回填 V3.4 内置动态字段的历史数据 ----------
UPDATE member m
  JOIN member_field_value v ON v.member_id = m.id
  JOIN member_field_def d ON d.id = v.field_id
SET m.industry = v.value
WHERE d.field_key = 'industry' AND v.value IS NOT NULL AND v.value <> '' AND (m.industry IS NULL OR m.industry = '');

UPDATE member m
  JOIN member_field_value v ON v.member_id = m.id
  JOIN member_field_def d ON d.id = v.field_id
SET m.intro = v.value
WHERE d.field_key = 'bio' AND v.value IS NOT NULL AND v.value <> '' AND (m.intro IS NULL OR m.intro = '');

UPDATE member m
  JOIN member_field_value v ON v.member_id = m.id
  JOIN member_field_def d ON d.id = v.field_id
SET m.photo = v.value
WHERE d.field_key = 'photo' AND v.value IS NOT NULL AND v.value <> '' AND (m.photo IS NULL OR m.photo = '');

UPDATE member m
  JOIN member_field_value v ON v.member_id = m.id
  JOIN member_field_def d ON d.id = v.field_id
SET m.wechat = v.value
WHERE d.field_key = 'wechat' AND v.value IS NOT NULL AND v.value <> '' AND (m.wechat IS NULL OR m.wechat = '');

UPDATE member m
  JOIN member_field_value v ON v.member_id = m.id
  JOIN member_field_def d ON d.id = v.field_id
SET m.startup_stage = v.value
WHERE d.field_key = 'startup_stage' AND v.value IS NOT NULL AND v.value <> '' AND (m.startup_stage IS NULL OR m.startup_stage = '');

UPDATE member m
  JOIN member_field_value v ON v.member_id = m.id
  JOIN member_field_def d ON d.id = v.field_id
SET m.school = v.value
WHERE d.field_key = 'school' AND v.value IS NOT NULL AND v.value <> '' AND (m.school IS NULL OR m.school = '');

-- 内置字段已并入核心档案，停用（保留定义可随时查看/恢复）
UPDATE member_field_def
SET enabled = 0,
    remark = '已并入会员档案核心字段，统一在会员中心维护'
WHERE field_key IN ('industry','bio','photo','wechat','startup_stage','school') AND enabled = 1;

-- ---------- 3. 名片辅助索引 ----------
DROP PROCEDURE IF EXISTS `add_index_if_absent`;
DELIMITER $$
CREATE PROCEDURE `add_index_if_absent`(IN tbl VARCHAR(64), IN idx VARCHAR(64), IN cols VARCHAR(255))
BEGIN
  IF NOT EXISTS (SELECT 1 FROM information_schema.STATISTICS
                 WHERE TABLE_SCHEMA = DATABASE() AND TABLE_NAME = tbl AND INDEX_NAME = idx) THEN
    SET @s = CONCAT('ALTER TABLE `', tbl, '` ADD INDEX `', idx, '` (', cols, ')');
    PREPARE stmt FROM @s; EXECUTE stmt; DEALLOCATE PREPARE stmt;
  END IF;
END$$
DELIMITER ;
CALL add_index_if_absent('member','idx_member_industry', '`industry`');
CALL add_index_if_absent('member','idx_member_stage', '`startup_stage`');
CALL add_index_if_absent('member','idx_member_featured', '`featured`');
DROP PROCEDURE IF EXISTS `add_index_if_absent`;

-- ---------- 4. 演示数据：填充七个会员的名片信息 ----------
UPDATE member SET
  nickname='老王', gender='male', work_years=12, level='senior', city='杭州',
  title='商业模式教练 · 连续创业者', industry='互联网/软件', startup_stage='mature',
  company='星火创业孵化器', position='联合创始人 / 创业教练', school='浙江大学',
  headline='帮 30+ 团队把想法做成生意',
  company_intro='聚焦早期项目的孵化与陪跑，累计孵化 30 余个团队，覆盖 SaaS、教育、消费三个方向。',
  expertise='商业模式设计,团队搭建,融资辅导',
  offer='早期项目诊断,投资机构对接,孵化空间',
  need='优质创业项目,AI 方向的技术合伙人',
  tags='商业模式,一对一辅导,杭州', wechat='coach_wang', website='https://example.com/wang',
  view_count=186, featured=1
WHERE id = 1;

UPDATE member SET
  nickname='张老师', gender='female', work_years=9,
  title='产品与增长讲师', industry='教育/培训', startup_stage='growth',
  company='知远教育科技', position='课程产品负责人', school='华东师范大学',
  headline='把复杂的产品方法，讲成人人能用的课',
  company_intro='面向职业教育的内容科技公司，自研 40+ 门产品与增长课程。',
  expertise='产品设计,增长实验,课程设计',
  offer='课程打磨,讲师培训,教学素材共建',
  need='真实企业案例,现场授课机会',
  tags='产品,增长,授课', wechat='teacher_zhang',
  view_count=132, featured=1
WHERE id = 2;

UPDATE member SET
  nickname='小刘', gender='male', work_years=1,
  title='校园创业者 · AI 笔记工具', industry='互联网/软件', startup_stage='idea',
  company='校猿笔记（筹备中）', position='创始人', school='杭州电子科技大学',
  headline='大二在做一个帮学生整理课堂笔记的 AI 工具',
  company_intro='把课堂录音转成结构化笔记，已在 3 个班级试用，日活 60+。',
  expertise='前端开发,AI 应用落地',
  offer='校园渠道,学生用户调研',
  need='技术合伙人,种子资金,产品指导',
  tags='AI,校园创业,笔记工具', wechat='liu_campus',
  view_count=98, featured=1
WHERE id = 3;

UPDATE member SET
  nickname='陈姐', gender='female', work_years=7,
  title='私域增长操盘手', industry='文化传媒', startup_stage='growth',
  company='引力文化传媒', position='运营负责人',
  headline='0 到 10 万粉，跑通过 5 个账号',
  company_intro='内容与私域代运营团队，服务过 20+ 消费品牌。',
  expertise='私域运营,内容策划,活动增长',
  offer='流量投放,账号冷启动,社群运营 SOP',
  need='可长期孵化的项目,优质内容供给',
  tags='私域,增长,内容', wechat='chen_growth',
  view_count=151
WHERE id = 4;

UPDATE member SET
  nickname='赵总', gender='male', work_years=15,
  title='早期投资人 · 关注硬科技', industry='金融/投资', startup_stage='mature',
  company='峰岭创投', position='投资总监',
  headline='看早期，投人，投认知',
  company_intro='专注天使到 A 轮的早期基金，管理规模 5 亿元，已投 40+ 项目。',
  expertise='早期投资,尽职调查,投后管理',
  offer='融资对接,战略梳理,财务规范建议',
  need='优质早期项目,产业方合作',
  tags='投资,硬科技,融资', wechat='zhao_vc',
  view_count=203, featured=1
WHERE id = 5;

UPDATE member SET
  nickname='李老师', gender='male', work_years=10,
  title='孵化器创业导师', industry='教育/培训', startup_stage='mature',
  company='星火孵化器', position='创业导师', school='武汉大学',
  headline='陪跑过 200 个早期团队',
  company_intro='国家级科技企业孵化器，提供空间、政策与投融资一站式服务。',
  expertise='商业计划书,路演辅导,政策申报',
  offer='孵化空间,政策资源,路演舞台',
  need='有技术壁垒的早期团队',
  tags='孵化器,路演,政策', wechat='li_incubator',
  view_count=176
WHERE id = 8;

UPDATE member SET
  nickname='周末', gender='female', work_years=1,
  title='校园社团负责人 · 二手交易项目', industry='消费/零售', startup_stage='idea',
  company='校园创业社团', position='负责人', school='浙江工商大学',
  headline='把校园二手交易做成可持续的生意',
  company_intro='覆盖 2 所高校的二手交易社群，月成交 300 单。',
  expertise='社群运营,校园地推',
  offer='校园渠道,学生社群',
  need='产品合伙人,校园推广预算',
  tags='校园,二手交易,社群', wechat='zhou_campus',
  view_count=64
WHERE id = 9;

-- 会员 3 的历史扩展值（行业/自我介绍/照片）已在步骤 2 回填，此处仅补头像
UPDATE member SET avatar = photo WHERE id = 1 AND avatar IS NULL AND photo IS NOT NULL;
