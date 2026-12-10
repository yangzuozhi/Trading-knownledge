"""文字稿整理：段落切分、关键句萃取、大纲与讲义幻灯片规划。

把 ASR 的逐句结果整理成「可直接阅读的文字稿」和「可讲的 PPT 大纲」，
全程规则引擎，不依赖外部大模型，保证离线可用、耗时可预期。
"""
from __future__ import annotations

import re

# 句末标点
SENT_END = "。？！；"
# 关键句提示词（讲解型内容的信号）
CUE_WORDS = [
    "第一", "第二", "第三", "首先", "其次", "最后", "核心", "关键", "本质",
    "记住", "注意", "重点", "总结", "一句话", "说白了", "意思是", "意味着",
    "三个", "两条", "四种", "步骤", "方法", "原则", "所以", "因此", "结论",
]
STOPWORDS = set("""
我们 你们 他们 这个 那个 这些 那些 什么 怎么 就是 不是 可以 一个 这样 那样
大家 今天 这一 那一 然后 因为 所以 但是 如果 还是 已经 需要 应该 可能 自己
没有 知道 觉得 其实 真的 非常 比较 一下 时候 东西 事情 地方 部分 内容 问题
""".split())


def split_paragraphs(segments: list[dict], min_chars: int = 80, max_chars: int = 240) -> list[dict]:
    """把逐句 ASR 结果合并为语义段落，保留起止时间。"""
    paras: list[dict] = []
    buf, start = "", 0.0
    for seg in segments:
        if not buf:
            start = seg["start"]
        buf += seg["text"]
        end = seg["end"]
        closed = buf and buf[-1] in SENT_END and len(buf) >= min_chars
        if closed or len(buf) >= max_chars:
            paras.append({"start": start, "end": end, "text": buf})
            buf = ""
    if buf.strip():
        if paras and len(buf) < 25:
            paras[-1]["text"] += buf
            paras[-1]["end"] = segments[-1]["end"]
        else:
            paras.append({"start": start, "end": segments[-1]["end"], "text": buf})
    # 编号
    for i, p in enumerate(paras, start=1):
        p["no"] = i
    return paras


def keywords(text: str, top_k: int = 12) -> list[str]:
    """jieba 词性过滤版关键词抽取：只保留名词类，滤掉虚词与高频口水词。"""
    try:
        import jieba.posseg as pseg
        freq: dict[str, int] = {}
        keep_pos = {"n", "nz", "nr", "ns", "nt", "nw", "vn", "an", "nrt"}
        for w, pos in pseg.lcut(text[:4000]):
            if pos in keep_pos and len(w) >= 2 and w not in STOPWORDS:
                freq[w] = freq.get(w, 0) + 1
        return [w for w, _ in sorted(freq.items(), key=lambda x: -x[1])[:top_k]]
    except Exception:
        try:
            import jieba.analyse
            raw = jieba.analyse.extract_tags(text, topK=top_k * 2)
            return [w for w in raw if len(w) >= 2 and w not in STOPWORDS][:top_k]
        except Exception:
            freq = {}
            for w in re.findall(r"[\u4e00-\u9fa5]{2,4}", text):
                if w not in STOPWORDS:
                    freq[w] = freq.get(w, 0) + 1
            return [w for w, _ in sorted(freq.items(), key=lambda x: -x[1])[:top_k]]


def split_sentences(text: str) -> list[str]:
    parts = re.split(r"(?<=[。？！；])", text)
    return [p.strip() for p in parts if len(p.strip()) >= 6]


def score_sentence(s: str, kw: list[str], idx: int, total: int) -> float:
    score = 0.0
    n = len(s)
    if 10 <= n <= 38:
        score += 2.0
    elif n > 55:
        score -= 1.5
    if re.search(r"\d", s):
        score += 0.8
    score += sum(0.9 for w in CUE_WORDS if w in s)
    score += sum(0.45 for k in kw if k in s)
    if idx == 0:
        score += 0.6          # 段首通常是主题句
    if idx == total - 1:
        score += 0.3          # 段末通常是结论
    return score


def pick_key_sentences(text: str, kw: list[str], limit: int = 3) -> list[str]:
    sents = split_sentences(text)
    if not sents:
        return []
    ranked = sorted(
        ((score_sentence(s, kw, i, len(sents)), i, s) for i, s in enumerate(sents)),
        key=lambda x: (-x[0], x[1]),
    )
    picked: list[tuple[int, str]] = []
    for _, i, s in ranked:
        if any(abs(i - j) <= 1 for j, _ in picked):
            continue
        picked.append((i, s))
        if len(picked) >= limit:
            break
    return [s for _, s in sorted(picked, key=lambda x: x[0])]


def trim(s: str, limit: int = 30) -> str:
    s = s.rstrip("。？！；")
    return s if len(s) <= limit else s[: limit - 1] + "…"


def make_outline(title: str, paras: list[dict], total_chars: int,
                 target_pages: int = 7) -> dict:
    """产出 {summary, keywords, points[], pages[]}"""
    full = "".join(p["text"] for p in paras)
    kw = keywords(full, 14)

    # 摘要：取前 2 段的高分句 + 关键词
    lead = "".join(p["text"] for p in paras[:2])
    lead_sents = pick_key_sentences(lead, kw, limit=2)
    summary = "".join(lead_sents) if lead_sents else trim(lead, 80)
    if summary and summary[-1] not in SENT_END:
        summary += "。"

    # 分页：按段落聚合成 target_pages 个内容块
    n_page = max(3, min(target_pages, max(3, len(paras))))
    blocks: list[list[dict]] = []
    if len(paras) <= n_page:
        blocks = [[p] for p in paras]
    else:
        per = len(paras) / n_page
        for i in range(n_page):
            lo, hi = round(i * per), round((i + 1) * per)
            blocks.append(paras[lo:max(hi, lo + 1)])

    pages = []
    # 概览页
    overview_points = []
    for b in blocks[:4]:
        sents = pick_key_sentences("".join(p["text"] for p in b), kw, limit=1)
        if sents:
            overview_points.append(trim(sents[0], 26))
    pages.append({
        "title": "内容概览",
        "bullets": overview_points[:4] or [trim(summary, 26) for _ in range(1)],
        "voice": summary,
    })

    for b in blocks:
        text = "".join(p["text"] for p in b)
        bkw = keywords(text, 4)
        sents = pick_key_sentences(text, kw, limit=3)
        head = "·".join(bkw[:2]) if bkw else trim(sents[0] if sents else "要点", 14)
        pages.append({
            "title": head,
            "bullets": [trim(s, 28) for s in sents] or [trim(text, 28)],
            "voice": "".join(sents) if sents else text,
        })

    # 收尾页：全文最关键的 3 句
    tail = pick_key_sentences(full, kw, limit=3)
    pages.append({
        "title": "要点回顾",
        "bullets": [trim(s, 26) for s in tail],
        "voice": "回顾一下今天讲的几个要点。" + "".join(tail),
    })

    points = [trim(s, 34) for s in pick_key_sentences(full, kw, limit=6)]
    return {"summary": summary, "keywords": kw, "points": points, "pages": pages}


def to_srt(paras: list[dict]) -> str:
    def ts(sec: float) -> str:
        h, m = int(sec // 3600), int((sec % 3600) // 60)
        s, ms = int(sec % 60), int((sec - int(sec)) * 1000)
        return f"{h:02d}:{m:02d}:{s:02d},{ms:03d}"

    lines = []
    for i, p in enumerate(paras, start=1):
        lines += [str(i), f"{ts(p['start'])} --> {ts(p['end'])}", p["text"], ""]
    return "\n".join(lines)


def fmt_time(sec: float) -> str:
    m, s = int(sec // 60), int(sec % 60)
    return f"{m:02d}:{s:02d}"
