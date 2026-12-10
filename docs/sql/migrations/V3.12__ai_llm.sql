-- ============================================================
-- V3.12 大模型接入（AI 批改 / 出题）+ 学员作业草稿
-- ============================================================

-- AI 模型配置（单行配置表，优先于环境变量）
create table if not exists sys_ai_config (
    id              bigint       not null auto_increment,
    enabled         tinyint      not null default 0        comment '总开关 1=启用大模型',
    provider        varchar(32)  not null default 'openai' comment 'openai/deepseek/moonshot/qwen/custom',
    base_url        varchar(255) not null default ''        comment '兼容 OpenAI 协议的 Base URL',
    api_key         varchar(255) not null default ''        comment 'API Key（返回前端时打码）',
    model           varchar(64)  not null default ''        comment '模型名，如 deepseek-chat',
    temperature     decimal(3,2) not null default 0.30,
    timeout_sec     int          not null default 60,
    grader_enabled  tinyint      not null default 1         comment '批改是否走大模型',
    generator_enabled tinyint    not null default 1         comment '出题是否走大模型',
    last_test_at    datetime     null,
    last_test_ok    tinyint      null,
    last_test_msg   varchar(500) null,
    creator         bigint       null,
    create_time     datetime     not null default CURRENT_TIMESTAMP,
    updater         bigint       null,
    update_time     datetime     null,
    is_deleted      tinyint      not null default 0,
    primary key (id)
) engine = InnoDB default charset = utf8mb4 comment 'AI 模型配置';

insert into sys_ai_config (id, enabled, provider, base_url, api_key, model, temperature, timeout_sec,
                           grader_enabled, generator_enabled, create_time, is_deleted)
select 1, 0, 'openai', 'https://api.openai.com/v1', '', 'gpt-4o-mini', 0.30, 60, 1, 1, now(), 0
where not exists (select 1 from sys_ai_config where id = 1);

-- 学员作业草稿（自动保存，交卷后清理）
create table if not exists learn_homework_draft (
    id           bigint   not null auto_increment,
    homework_id  bigint   not null,
    user_id      bigint   not null,
    answers_json text     null comment '[{no,text}]',
    elapsed_sec  int      not null default 0 comment '本次作答累计秒数',
    version      int      not null default 1,
    create_time  datetime not null default CURRENT_TIMESTAMP,
    update_time  datetime null,
    primary key (id),
    unique key uk_hw_user (homework_id, user_id)
) engine = InnoDB default charset = utf8mb4 comment '学员作业草稿';
