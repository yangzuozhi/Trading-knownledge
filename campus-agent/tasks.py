"""智能体引擎异步任务（Celery + 大模型 API + 向量库）。
职责：仅做「建议」，人工精审确认后才入库 —— 对应 PRD 1.3 设计原则。

V1.0 实装：
- Celery 任务：suggest_tags / suggest_split / suggest_dedup（参数含 taskId，可回写状态）
- LLM 建议产出，HTTP 回调 campus-server 内部接口
  POST /api/agent-tasks/internal/result  (X-Agent-Token)
"""
import os
import json
import requests
from celery import Celery

agent_app = Celery("agent", broker=os.getenv("MQ_URL", "amqp://campus:campus123@localhost/"))

SERVER_BASE = os.getenv("SERVER_BASE", "http://localhost:8080")
AGENT_TOKEN = os.getenv("AGENT_TOKEN", "internal-agent-token")
LLM_API_KEY = os.getenv("LLM_API_KEY", "")

TAXONOMY = {
    "main_attr": ["dao", "fa", "shu", "qi", "shi", "xin"],
    "difficulty": ["primary", "middle", "high"],
    "roles": ["coach", "teacher", "talent", "traffic", "decision"],
}


# ---------------- 对接 campus-server ----------------

def save_task(task_id: int, material_id: int, result: dict, status: str):
    """把建议写回 server（process_task 状态机: RUNNING -> WAIT_CONFIRM）。"""
    if status != "WAIT_CONFIRM":
        return  # 仅回调待确认结果
    resp = requests.post(
        f"{SERVER_BASE}/api/agent-tasks/internal/result",
        headers={"X-Agent-Token": AGENT_TOKEN},
        params={"taskId": task_id},
        data=json.dumps(result, ensure_ascii=False),
        timeout=10,
    )
    resp.raise_for_status()


def fetch_material(material_id: int) -> dict:
    """从 server 拉取素材元信息（P1: server 增加内部只读接口）。"""
    raise NotImplementedError("P1: server 提供内部只读接口 /internal/materials/{id}")


# ---------------- LLM 能力 ----------------

def llm_classify(text: str) -> dict:
    """调用大模型做六维分类建议；无 API Key 时返回规则兜底建议。"""
    if not LLM_API_KEY:
        return {"main_attr": "shi", "difficulty": "middle",
                "roles": ["talent"], "confidence": 0.0, "note": "rule-fallback"}
    # TODO(P1): 接入具体 LLM SDK（DeepSeek/Qwen），system prompt 内置六维定义
    raise NotImplementedError


def llm_split(text: str) -> list:
    """按知识点拆条（300-1500 字/片段），每个片段附 source_loc 回溯。"""
    if not LLM_API_KEY:
        return [{"content": text[:500], "source_loc": "auto", "suggested_attr": "shi"}]
    raise NotImplementedError


# ---------------- Celery 任务 ----------------

@agent_app.task
def suggest_tags(task_id: int, material_id: int):
    """打标建议：六维分类 + 适配角色 → WAIT_CONFIRM 等专家确认。"""
    # P0: 摘要由 MQ 消息携带；P1: fetch_material(material_id) 拉全文做向量化查重
    result = llm_classify("")
    save_task(task_id, material_id, result, "WAIT_CONFIRM")


@agent_app.task
def suggest_split(task_id: int, material_id: int):
    """拆条建议：按六维拆到知识点级（300-1500 字/片段），附 source_loc。"""
    fragments = llm_split("")
    save_task(task_id, material_id, {"fragments": fragments}, "WAIT_CONFIRM")


@agent_app.task
def suggest_dedup(task_id: int, material_id: int):
    """查重建议：向量相似度 > 0.92 判定疑似重复。"""
    # TODO(P1): 向量库接入（pgvector / milvus）
    save_task(task_id, material_id, {"duplicate": False, "confidence": 0.0}, "WAIT_CONFIRM")
