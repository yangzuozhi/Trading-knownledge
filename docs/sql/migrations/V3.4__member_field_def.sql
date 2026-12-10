-- V3.4 会员字段管理：系统设置中可增删改查的会员扩展字段（行业 / 自我介绍 / 照片等）
-- 字段定义表 + 字段值表（member 动态扩展档案）

CREATE TABLE IF NOT EXISTS `member_field_def` (
  `id`          BIGINT       NOT NULL AUTO_INCREMENT,
  `field_key`   VARCHAR(64)  NOT NULL COMMENT '字段键（唯一，存取值用）',
  `field_name`  VARCHAR(64)  NOT NULL COMMENT '字段名（如：行业）',
  `field_type`  VARCHAR(16)  NOT NULL DEFAULT 'text' COMMENT '类型 text/textarea/select/number/date/image',
  `options`     VARCHAR(500)          DEFAULT NULL COMMENT 'select 类型的选项，逗号分隔',
  `placeholder` VARCHAR(128)          DEFAULT NULL,
  `required`    TINYINT      NOT NULL DEFAULT 0 COMMENT '注册/编辑时是否必填',
  `show_register` TINYINT    NOT NULL DEFAULT 1 COMMENT '是否出现在注册表单',
  `enabled`     TINYINT      NOT NULL DEFAULT 1,
  `sort_no`     INT          NOT NULL DEFAULT 0,
  `system`      TINYINT      NOT NULL DEFAULT 0 COMMENT '内置字段不可删，可停用',
  `remark`      VARCHAR(255)          DEFAULT NULL,
  `create_time` DATETIME     NOT NULL DEFAULT CURRENT_TIMESTAMP,
  `update_time` DATETIME     NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
  PRIMARY KEY (`id`),
  UNIQUE KEY `uk_field_key` (`field_key`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_general_ci COMMENT='会员扩展字段定义';

CREATE TABLE IF NOT EXISTS `member_field_value` (
  `id`         BIGINT      NOT NULL AUTO_INCREMENT,
  `member_id`  BIGINT      NOT NULL,
  `field_id`   BIGINT      NOT NULL,
  `field_key`  VARCHAR(64) NOT NULL,
  `value`      TEXT                 DEFAULT NULL,
  `update_time` DATETIME   NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
  PRIMARY KEY (`id`),
  UNIQUE KEY `uk_mv` (`member_id`, `field_id`),
  KEY `idx_mv_member` (`member_id`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_general_ci COMMENT='会员扩展字段值';

-- 预置字段（幂等）
INSERT INTO `member_field_def` (`field_key`, `field_name`, `field_type`, `options`, `placeholder`, `required`, `show_register`, `enabled`, `sort_no`, `system`, `remark`)
SELECT * FROM (SELECT 'industry' AS a, '行业' AS b, 'select' AS c,
    '互联网/软件,教育/培训,消费/零售,制造/硬件,医疗/健康,金融/投资,文化传媒,能源/环保,餐饮/生活服务,其他' AS d,
    '请选择所在行业' AS e, 0 AS f, 1 AS g, 1 AS h, 10 AS i, 1 AS j, '下拉选择，选项可在设置中调整' AS k) t
WHERE NOT EXISTS (SELECT 1 FROM member_field_def WHERE field_key='industry');

INSERT INTO `member_field_def` (`field_key`, `field_name`, `field_type`, `placeholder`, `required`, `show_register`, `enabled`, `sort_no`, `system`, `remark`)
SELECT * FROM (SELECT 'bio' AS a, '自我介绍' AS b, 'textarea' AS c,
    '一句话介绍自己的背景与资源' AS d, 0 AS e, 1 AS f, 1 AS g, 20 AS h, 1 AS i, '长文本' AS j) t
WHERE NOT EXISTS (SELECT 1 FROM member_field_def WHERE field_key='bio');

INSERT INTO `member_field_def` (`field_key`, `field_name`, `field_type`, `placeholder`, `required`, `show_register`, `enabled`, `sort_no`, `system`, `remark`)
SELECT * FROM (SELECT 'photo' AS a, '照片' AS b, 'image' AS c,
    '粘贴图片链接，或上传后填入地址' AS d, 0 AS e, 1 AS f, 1 AS g, 30 AS h, 1 AS i, '头像/形象照' AS j) t
WHERE NOT EXISTS (SELECT 1 FROM member_field_def WHERE field_key='photo');

INSERT INTO `member_field_def` (`field_key`, `field_name`, `field_type`, `placeholder`, `required`, `show_register`, `enabled`, `sort_no`, `system`, `remark`)
SELECT * FROM (SELECT 'wechat' AS a, '微信号' AS b, 'text' AS c,
    '方便团长与同学联系' AS d, 0 AS e, 1 AS f, 1 AS g, 40 AS h, 0 AS i, NULL AS j) t
WHERE NOT EXISTS (SELECT 1 FROM member_field_def WHERE field_key='wechat');

INSERT INTO `member_field_def` (`field_key`, `field_name`, `field_type`, `placeholder`, `required`, `show_register`, `enabled`, `sort_no`, `system`, `remark`)
SELECT * FROM (SELECT 'startup_stage' AS a, '创业阶段' AS b, 'select' AS c,
    '想法验证期,产品打磨期,已上线运营,规模化增长,成熟企业' AS d,
    '当前项目所处阶段' AS e, 0 AS f, 1 AS g, 1 AS h, 50 AS i, 0 AS j, NULL AS k) t
WHERE NOT EXISTS (SELECT 1 FROM member_field_def WHERE field_key='startup_stage');

INSERT INTO `member_field_def` (`field_key`, `field_name`, `field_type`, `placeholder`, `required`, `show_register`, `enabled`, `sort_no`, `system`, `remark`)
SELECT * FROM (SELECT 'school' AS a, '毕业院校' AS b, 'text' AS c,
    '如：清华大学' AS d, 0 AS e, 0 AS f, 1 AS g, 60 AS h, 0 AS i, NULL AS j) t
WHERE NOT EXISTS (SELECT 1 FROM member_field_def WHERE field_key='school');
