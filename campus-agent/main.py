"""智能体引擎 API（FastAPI）：供后台查询/确认任务结果。"""
from fastapi import FastAPI

app = FastAPI(title="campus-agent", version="1.0")

@app.get("/health")
def health():
    return {"ok": True}

@app.get("/tasks/{material_id}")
def list_tasks(material_id: int):
    """返回该素材的查重/打标/拆分建议任务列表（供审核工作台右侧面板渲染）"""
    return {"material_id": material_id, "tasks": []}

@app.post("/tasks/{task_id}/confirm")
def confirm(task_id: int, corrected: dict | None = None):
    """专家确认（可修正智能体建议）→ CONFIRMED → 触发入库"""
    return {"task_id": task_id, "status": "CONFIRMED"}
