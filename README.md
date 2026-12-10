# Trading-knownledge

# 创业训练营智能教材素材管理平台 — 代码骨架（P0）

> 依据：《产品需求文档 V2.0》+《系统功能设计文档 V1.0》
> 架构：Vue3 三端 SPA + Spring Boot 单体分模块 + MySQL/Redis/MinIO + 智能体引擎（MQ 异步）

## 目录结构

```
campus-platform/
├── docs/sql/schema.sql           # 全量建表 DDL（22 张表）
├── campus-server/                # Spring Boot 3 后端（Java 17）
│   ├── pom.xml
│   └── src/main/java/com/campus/
│       ├── common/R.java                   # 统一响应体
│       ├── config/SecurityConfig.java      # JWT + RBAC 安全配置
│       ├── module/auth/Ss.java             # 权限判定 Bean（主副角色并集）
│       ├── module/audit/AuditStateMachine.java  # 审核状态机（防非法流转+流水留痕）
│       ├── module/material/MaterialUploadService.java # 分片上传
│       ├── module/learning/StudyController.java       # 学习心跳+闯关
│       └── module/media/TranscodeCallbackController.java # 转码回调
├── campus-agent/                 # 智能体引擎（Python FastAPI + Celery）
│   ├── main.py                   # API
│   └── tasks.py                  # 查重/打标/拆分建议（异步任务）
├── campus-web/
│   ├── admin-web/src/permission.ts  # 后端端路由守卫示例
│   └── learn-web/src/permission.ts  # 学员端路由守卫（角色过滤）
└── deploy/docker-compose.yml     # P0 单机部署编排
```

## 快速启动

```bash
# 1. 数据库
mysql -uroot -p < docs/sql/schema.sql

# 2. 基础设施
cd deploy && docker compose up -d   # redis/minio/rabbitmq

# 3. 后端
cd campus-server && mvn spring-boot:run

# 4. 智能体引擎
cd campus-agent && pip install -r requirements.txt && celery -A tasks worker -l info

# 5. 前端（三端任选）
cd campus-web/admin-web && pnpm i && pnpm dev
```

## P0 里程碑对照

| 阶段 | 本骨架覆盖 |
|---|---|
| P0（8-10 周） | 双库体系、上传、审核状态机、RBAC、学习验证、通知 —— 全部核心类已给出 |
| P1 | 智能体任务（campus-agent 已有任务骨架） |
| P2 | 录课媒体（media 模块回调已预留） |

- [docs/录课系统技术方案.md](docs/录课系统技术方案.md) — 四种录制模式、FFmpeg/ASR 后处理流水线、数字人采购评估（PRD §6.4）
## admin-web（后端运营端，已完成）

技术栈：Vue3 + TS + Vite + Element Plus + Pinia + ECharts。

```bash
cd campus-web/admin-web
pnpm install && pnpm dev   # http://localhost:5173，/api 代理到 8080
pnpm build                 # 类型检查 + 产物构建
```

页面：数据看板（ECharts 漏斗/分布/积分榜）、素材上传（5MB 分片+进度）、我的上传、
审核工作台（领取/通过/驳回+流水时间线）、教材管理（六维分类编辑+上下架）、
智能体建议确认、用户管理。菜单按角色权限过滤，与后端 @ss.hasPerm 同源。
