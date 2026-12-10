"""文档解析：把 PPT / Word / PDF 拆成「页」或「段落块」，并识别原始文档形态。

统一输出结构：
{
  "docKind": "SLIDES" | "DOCUMENT",
  "detected": "PDF · 横版幻灯片 16:9",
  "reason": "页面平均宽度/高度比 1.78，单页字数 86，判定为演示文稿",
  "pageCount": 8,
  "pages": [{"no":1,"title":"...","bullets":[...],"text":"...","notes":"...","chars":120}]
}
"""
from __future__ import annotations

import re
from pathlib import Path

CJK = re.compile(r"[\u4e00-\u9fff]")
SENT_END = "。！？!?；;"
LIST_PREFIX = re.compile(r"^\s*(?:[•·▪◦●○\-–—*]|\d+[.、)）]|[（(]\d+[)）]|[一二三四五六七八九十]+[、.])\s*")


def _clean(s: str) -> str:
    s = (s or "").replace("\u200b", "").replace("\xa0", " ")
    s = re.sub(r"[ \t]+", " ", s)
    return s.strip()


def _merge_lines(lines: list[str]) -> str:
    """中文排版换行合并：行尾是中文则直接相接，否则补空格。"""
    out = ""
    for ln in lines:
        ln = _clean(ln)
        if not ln:
            continue
        if not out:
            out = ln
        elif CJK.search(out[-1:]) and CJK.search(ln[:1]):
            out += ln
        else:
            out += " " + ln
    return out


# ---------------------------------------------------------------- PPTX
def parse_pptx(path: Path) -> dict:
    from pptx import Presentation
    from pptx.util import Emu

    prs = Presentation(str(path))
    pages = []
    for idx, slide in enumerate(prs.slides, start=1):
        title = ""
        blocks: list[tuple[float, str]] = []
        for sh in slide.shapes:
            if not getattr(sh, "has_text_frame", False):
                continue
            txt = "\n".join(p.text for p in sh.text_frame.paragraphs).strip()
            txt = _clean(txt)
            if not txt:
                continue
            top = sh.top if isinstance(sh.top, (int, float)) or isinstance(sh.top, Emu) else 0
            try:
                top_val = float(top)
            except Exception:
                top_val = 0.0
            if not title and (sh.is_placeholder and "title" in str(sh.name).lower() or len(txt) <= 40):
                # 首个短文本块作为标题
                if not blocks:
                    title = txt.split("\n")[0]
                    rest = "\n".join(txt.split("\n")[1:]).strip()
                    if rest:
                        blocks.append((top_val, rest))
                    continue
            blocks.append((top_val, txt))

        blocks.sort(key=lambda x: x[0])
        bullets: list[str] = []
        body_parts: list[str] = []
        for _, txt in blocks:
            for line in txt.split("\n"):
                line = _clean(line)
                if not line:
                    continue
                if line == title:
                    continue
                bullets.append(LIST_PREFIX.sub("", line))
                body_parts.append(line)

        if not title and bullets:
            title = bullets.pop(0)
        notes = ""
        try:
            if slide.has_notes_slide:
                notes = _clean(slide.notes_slide.notes_text_frame.text)
        except Exception:
            notes = ""

        pages.append({
            "no": idx,
            "title": title or f"第 {idx} 页",
            "bullets": bullets[:8],
            "text": "\n".join(body_parts),
            "notes": notes,
            "chars": len("".join(bullets)),
        })

    ratio = prs.slide_width / prs.slide_height if prs.slide_height else 1.78
    return {
        "docKind": "SLIDES",
        "detected": f"PPT 演示文稿 · {'16:9' if abs(ratio - 1.778) < 0.05 else f'{ratio:.2f}:1'} · {len(pages)} 页",
        "reason": f"读取到 {len(pages)} 张幻灯片，版式比例 {ratio:.2f}，按页配演说词",
        "pageCount": len(pages),
        "pages": pages,
        "aspect": ratio,
    }


# ---------------------------------------------------------------- DOCX
def parse_docx(path: Path) -> dict:
    import docx
    from docx.table import Table
    from docx.text.paragraph import Paragraph

    doc = docx.Document(str(path))
    sections: list[dict] = [{"title": "", "paras": []}]
    table_text: list[str] = []

    body = doc.element.body
    for child in body.iterchildren():
        tag = child.tag.split("}")[-1]
        if tag == "p":
            p = Paragraph(child, doc)
            txt = _clean(p.text)
            if not txt:
                continue
            style = (p.style.name or "").lower()
            if style.startswith("heading") or style.startswith("title") or style == "subtitle":
                if sections[-1]["paras"] or sections[-1]["title"]:
                    sections.append({"title": txt, "paras": []})
                else:
                    sections[-1]["title"] = txt
            else:
                sections[-1]["paras"].append(txt)
        elif tag == "tbl":
            t = Table(child, doc)
            for row in t.rows:
                cells = [_clean(c.text) for c in row.cells if _clean(c.text)]
                if cells:
                    table_text.append(" | ".join(dict.fromkeys(cells)))

    pages = _chunk_document(sections, table_text, max_chars=240)
    total_chars = sum(p["chars"] for p in pages)
    return {
        "docKind": "DOCUMENT",
        "detected": f"Word 文档 · {len(pages)} 段 · 约 {total_chars} 字",
        "reason": f"文档为长文体裁，按语义段落切分为 {len(pages)} 个讲解单元，逐段配音",
        "pageCount": len(pages),
        "pages": pages,
        "aspect": 0.707,
    }


# ---------------------------------------------------------------- PDF
def parse_pdf(path: Path) -> dict:
    import fitz

    doc = fitz.open(str(path))
    raw_pages = []
    for i in range(doc.page_count):
        page = doc[i]
        w, h = page.rect.width, page.rect.height
        txt = page.get_text("text") or ""
        lines = [ln for ln in txt.splitlines() if ln.strip()]
        imgs = page.get_images(full=True)
        raw_pages.append({
            "w": w, "h": h,
            "text": _merge_lines(lines),
            "lines": lines,
            "imgCount": len(imgs),
        })
    doc.close()

    if not raw_pages:
        raise RuntimeError("PDF 无可解析页面")

    avg_ratio = sum(p["w"] / p["h"] for p in raw_pages) / len(raw_pages)
    avg_chars = sum(len(p["text"]) for p in raw_pages) / len(raw_pages)
    slide_like = avg_ratio > 1.25 and avg_chars < 900

    if slide_like:
        pages = []
        for i, p in enumerate(raw_pages, start=1):
            lines = [_clean(x) for x in p["lines"] if _clean(x)]
            title = lines[0][:60] if lines else f"第 {i} 页"
            bullets = [LIST_PREFIX.sub("", ln) for ln in lines[1:9]]
            pages.append({
                "no": i, "title": title, "bullets": bullets,
                "text": p["text"], "notes": "", "chars": len(p["text"]),
            })
        return {
            "docKind": "SLIDES",
            "detected": f"PDF · 横版幻灯片（{avg_ratio:.2f}:1）· {len(pages)} 页",
            "reason": f"页面宽高比 {avg_ratio:.2f}、单页均 {avg_chars:.0f} 字，判定为演示文稿导出件，按页配演说词",
            "pageCount": len(pages),
            "pages": pages,
            "aspect": avg_ratio,
        }

    # 文档型：先按页收集行，再按空行/标题切块
    sections: list[dict] = []
    for i, p in enumerate(raw_pages, start=1):
        lines = [_clean(x) for x in p["lines"] if _clean(x)]
        lines = [ln for ln in lines if not re.fullmatch(r"[-—\s]*\d{1,3}[-—\s]*", ln)]
        buf: list[str] = []
        for ln in lines:
            buf.append(ln)
        text = _merge_lines(buf)
        # 识别全大写/短行标题
        title = ""
        if buf and len(buf[0]) <= 30 and not buf[0].endswith(tuple(SENT_END)):
            title = buf[0]
            text = _merge_lines(buf[1:])
        sections.append({"title": title or f"第 {i} 页", "paras": _split_sentences(text)})

    pages = _chunk_document(sections, [], max_chars=240)
    return {
        "docKind": "DOCUMENT",
        "detected": f"PDF · 竖版文档（{avg_ratio:.2f}:1）· {len(pages)} 段",
        "reason": f"页面宽高比 {avg_ratio:.2f}、单页均 {avg_chars:.0f} 字，判定为文档排版，按段落切分配音",
        "pageCount": len(pages),
        "pages": pages,
        "aspect": avg_ratio,
    }


# ---------------------------------------------------------------- 公共
def _split_sentences(text: str) -> list[str]:
    if not text:
        return []
    parts, buf = [], ""
    for ch in text:
        buf += ch
        if ch in SENT_END:
            parts.append(buf.strip())
            buf = ""
    if buf.strip():
        parts.append(buf.strip())
    return [p for p in parts if p]


def _chunk_document(sections: list[dict], extra: list[str], max_chars: int = 240) -> list[dict]:
    """把标题+段落聚合成讲解单元，每单元不超过 max_chars 字。"""
    chunks: list[dict] = []
    for sec in sections:
        title = sec["title"]
        paras = sec["paras"]
        if not title and not paras:
            continue
        buf: list[str] = []
        buf_len = 0
        for para in paras:
            if buf_len + len(para) > max_chars and buf:
                chunks.append(_mk_chunk(title, buf, len(chunks)))
                buf, buf_len = [], 0
                title = title or ""
            buf.append(para)
            buf_len += len(para)
        if buf:
            chunks.append(_mk_chunk(title, buf, len(chunks)))
        elif title:
            chunks.append(_mk_chunk(title, [], len(chunks)))
    for t in extra:
        chunks.append(_mk_chunk("要点梳理", [t], len(chunks)))
    if not chunks:
        chunks.append({"no": 1, "title": "内容概览", "bullets": [], "text": "", "notes": "", "chars": 0})
    return chunks


def _mk_chunk(title: str, paras: list[str], idx: int) -> dict:
    text = "".join(paras)
    first = paras[0] if paras else ""
    t = _clean(title) or (first[:22] + ("…" if len(first) > 22 else "")) or f"第 {idx + 1} 段"
    bullets = []
    for p in paras:
        for s in _split_sentences(p):
            if 12 <= len(s) <= 60:
                bullets.append(s)
    return {
        "no": idx + 1,
        "title": t,
        "bullets": bullets[:5],
        "text": text,
        "notes": "",
        "chars": len(text),
    }


def parse(path: str | Path, file_type: str = "") -> dict:
    p = Path(path)
    ext = (file_type or p.suffix.lstrip(".")).lower()
    ext = {"ppt": "pptx", "doc": "docx", "word": "docx"}.get(ext, ext)
    if ext == "pptx":
        return parse_pptx(p)
    if ext == "docx":
        return parse_docx(p)
    if ext == "pdf":
        return parse_pdf(p)
    raise RuntimeError(f"暂不支持的文档类型：{ext}")
