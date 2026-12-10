"""演说词生成：把每页/每段的要点写成一句可口播的话。

策略：
- SLIDES：抽取页面要点标签 → 口语化串联，配合过渡句与价值落点，40-85 字。
- DOCUMENT：默认以原文为演说词（按句读切到合适长度），保持作者语气。
- 若配置 CAMPUS_LLM_BASE，自动改用 LLM 润色（OpenAI 兼容接口）。
"""
from __future__ import annotations

import json
import os
import re
import urllib.request

PUNCT = "，。；：！？、,.!?;: \n\t"
NUM_PREFIX = re.compile(r"^\s*(?:\d+[.、)）]|[（(]\d+[)）]|[一二三四五六七八九十]+[、.]|[•·▪◦●○\-–—*])\s*")
EN = re.compile(r"[A-Za-z][A-Za-z0-9 &/\-]{1,40}")

LEADS = ["接下来我们看", "再往下是", "这一页讲", "继续往下看", "下一个部分是"]
CLOSERS = [
    "这一条先落到实处，比想清楚全部更重要。",
    "把它写进你的方案里，评审时能少被追问三个问题。",
    "记住这一句，比记住十个概念管用。",
    "回去对照自己的项目过一遍，缺口会自己冒出来。",
    "先做最小的一步，剩下的边做边校准。",
]


def clean_title(s: str) -> str:
    s = NUM_PREFIX.sub("", (s or "").strip())
    s = EN.sub("", s).strip(" ·-—|")
    s = re.sub(r"\s+", "", s)
    s = re.sub(r"[（(][^）)]{0,20}[）)]", "", s)
    return s.strip(PUNCT + " ")


def label(b: str, limit: int = 14) -> str:
    """取要点标签：冒号/破折号前的主干。"""
    s = NUM_PREFIX.sub("", (b or "").strip())
    s = re.sub(r"[（(][^）)]{0,24}[）)]", "", s).strip()
    for sep in ("：", ":", "——", "—"):
        if sep in s:
            head = s.split(sep)[0].strip()
            if 2 <= len(head) <= limit:
                return head.rstrip("。；， ")
    s = s.strip(PUNCT + " ")
    if len(s) > limit:
        cut = s[:limit]
        for p in ("，", "、", "；", " "):
            pos = cut.rfind(p)
            if pos >= limit * 0.5:
                return cut[:pos]
        return cut
    return s


def detail(b: str) -> str:
    """取要点后半句的解释。"""
    s = (b or "").strip()
    for sep in ("：", ":"):
        if sep in s:
            tail = s.split(sep, 1)[1].strip()
            if tail:
                return tail.rstrip("。；， ")
    return ""


def _sentences(text: str) -> list[str]:
    parts, buf = [], ""
    for ch in text or "":
        buf += ch
        if ch in "。！？!?；;":
            parts.append(buf.strip())
            buf = ""
    if buf.strip():
        parts.append(buf.strip())
    return [p for p in parts if p]


def _join(items: list[str]) -> str:
    items = [i for i in items if i]
    if len(items) <= 1:
        return "".join(items)
    return "；".join(items[:-1]) + "；以及" + items[-1]


def _bullets(page: dict) -> list[str]:
    out = []
    for b in page.get("bullets") or []:
        t = NUM_PREFIX.sub("", (b or "").strip())
        if len(t) >= 3:
            out.append(t)
    return out[:4]


def write_generated(page: dict, idx: int, total: int, topic: str, seed: int = 0) -> str:
    T = clean_title(page.get("title", "")) or topic
    B = _bullets(page)
    labels = [label(b) for b in B]
    labels = [x for x in labels if len(x) >= 2][:3]
    pick = (seed + idx) % len(CLOSERS)

    if idx == 0:
        if T == clean_title(topic) or T in clean_title(topic):
            s = f"大家好，这一讲我们聊《{topic}》。一共 {total} 个部分，先把整体框架过一遍。"
        else:
            s = f"大家好，这一讲我们聊《{topic}》，从{T}开始。"
        if labels:
            s += f"这里有 {len(labels)} 个要点，{_join(labels)}。"
        return s

    if idx == total - 1:
        s = f"最后一部分，{T}。"
        if len(labels) >= 3:
            s += f"三件事：{_join(labels)}。"
        elif labels:
            s += f"{_join(labels)}。"
        s += CLOSERS[pick]
        return s

    lead = LEADS[idx % len(LEADS)]
    if len(labels) >= 3:
        d0 = detail(B[0]) if B else ""
        tail = f"先说第一条，{labels[0]}，说白了就是{d0}。" if (d0 and len(d0) <= 28) else ""
        pool = [
            f"{lead}{T}。它由三件事构成：{_join(labels)}。{tail or '三条都对上，这一步才算真正成立。'}",
            f"{lead}{T}。三个关键动作：{_join(labels)}。少一条，效果就会打折。",
            f"{lead}{T}，重点是三条——{_join(labels)}。{tail or '顺序是从前提推到结果，不能跳。'}",
            f"{lead}{T}。{labels[0]}；{labels[1]}；{labels[2]}。这三件事决定这一页的成败。",
        ]
        return pool[idx % len(pool)]

    if len(labels) == 2:
        pool = [
            f"{lead}{T}。一是{labels[0]}，二是{labels[1]}。顺序别反过来，先解决前者，后者才有意义。",
            f"{lead}{T}。关键是{labels[0]}，以及{labels[1]}。两件事同时做到，方案才站得住。",
            f"{lead}{T}。很多人卡在{labels[0]}，真正的突破口在{labels[1]}。",
        ]
        return pool[(idx + seed) % len(pool)]

    if len(labels) == 1:
        d0 = detail(B[0]) if B else ""
        s = f"{lead}{T}。核心一句：{labels[0]}"
        if d0:
            s += f"，也就是{d0}"
        return s + "。这一点最容易被跳过，却最影响结果。"

    text = (page.get("text") or "").strip()
    first = _sentences(text)[0] if _sentences(text) else ""
    s = f"{lead}{T}。"
    if first and len(first) <= 40:
        s += first
    else:
        s += "这一部分没有展开的要点，但它是前后内容衔接的关键。"
    return s


def write_original(page: dict, topic: str, limit: int = 150) -> str:
    """原文口播：保留原文表达，按句子边界截断到适合口播的长度。"""
    text = (page.get("text") or "").strip()
    if not text:
        text = "。".join(page.get("bullets") or [])
    text = re.sub(r"\s+", "", text)
    if len(text) <= limit:
        return text if text.endswith(tuple("。！？")) else text + "。"
    chosen, size = "", 0
    for s in _sentences(text):
        if size + len(s) > limit and chosen:
            break
        chosen += s
        size += len(s)
    if not chosen:
        chosen = text[:limit]
    if not chosen.endswith(tuple("。！？")):
        chosen += "。"
    return chosen


def build_scripts(pages: list[dict], topic: str, source: str = "GENERATED") -> list[str]:
    total = len(pages)
    out = []
    for i, p in enumerate(pages):
        if source == "ORIGINAL":
            out.append(write_original(p, topic))
        else:
            out.append(write_generated(p, i, total, topic, seed=i))
    return out


# ---------------------------------------------------------------- 可选：LLM 改写
def polish_with_llm(scripts: list[str], pages: list[dict], topic: str) -> list[str]:
    base = os.getenv("CAMPUS_LLM_BASE", "").strip()
    key = os.getenv("CAMPUS_LLM_KEY", "").strip()
    model = os.getenv("CAMPUS_LLM_MODEL", "gpt-4o-mini")
    if not base or not key:
        return scripts
    payload = {
        "model": model,
        "temperature": 0.6,
        "messages": [
            {"role": "system", "content":
             "你是中文课程主讲人。把每页要点写成一句口语化演说词，40-80字，自然、有信息量、不说空话。"
             "只输出 JSON 数组，元素形如 {\"script\":\"...\"}，顺序与输入一致。"},
            {"role": "user", "content": json.dumps({"topic": topic, "pages": [
                {"title": p.get("title"), "bullets": p.get("bullets"), "draft": s}
                for p, s in zip(pages, scripts)
            ]}, ensure_ascii=False)},
        ],
    }
    try:
        req = urllib.request.Request(
            base.rstrip("/") + "/chat/completions",
            data=json.dumps(payload).encode(),
            headers={"Content-Type": "application/json", "Authorization": f"Bearer {key}"},
        )
        with urllib.request.urlopen(req, timeout=90) as r:
            content = json.loads(r.read())["choices"][0]["message"]["content"]
        data = json.loads(re.sub(r"^```(json)?|```$", "", content.strip(), flags=re.M))
        if isinstance(data, dict):
            data = data.get("items", [])
        if len(data) == len(scripts):
            return [str(x.get("script", s)) for x, s in zip(data, scripts)]
    except Exception:
        pass
    return scripts
