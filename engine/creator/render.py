"""画面渲染：文档转 PDF → PNG → 统一画布；以及讲义 PPT 生成。"""
from __future__ import annotations

import os
import uuid
from pathlib import Path

from .util import PDFTOPPM, SOFFICE, VIDEO_H, VIDEO_W, ensure_dir, run

BG_TOP = (10, 17, 32)
BG_BOTTOM = (17, 32, 56)


def to_pdf(src: Path, outdir: Path) -> Path:
    ensure_dir(outdir)
    profile = f"file:///tmp/lo-profile-{uuid.uuid4().hex[:8]}"
    r = run([SOFFICE, f"-env:UserInstallation={profile}", "--headless", "--norestore",
             "--convert-to", "pdf", "--outdir", str(outdir), str(src)], timeout=300)
    pdf = outdir / (src.stem + ".pdf")
    if not pdf.exists():
        cands = list(outdir.glob("*.pdf"))
        if cands:
            pdf = cands[0]
        else:
            raise RuntimeError(f"Office 转 PDF 失败: {r.stderr[-300:]} | {r.stdout[-300:]}")
    return pdf


def pdf_to_pngs(pdf: Path, outdir: Path, dpi: int = 144) -> list[Path]:
    ensure_dir(outdir)
    prefix = outdir / "raw"
    for old in outdir.glob("raw-*.png"):
        old.unlink(missing_ok=True)
    r = run([PDFTOPPM, "-png", "-r", str(dpi), str(pdf), str(prefix)], timeout=600)
    files = sorted(outdir.glob("raw-*.png"))
    if not files:
        raise RuntimeError(f"PDF 转图片失败: {r.stderr[-300:]}")
    return files


def _bg(size: tuple[int, int]):
    from PIL import Image
    w, h = size
    img = Image.new("RGB", (1, h))
    px = img.load()
    for y in range(h):
        t = y / max(1, h - 1)
        px[0, y] = tuple(int(BG_TOP[i] + (BG_BOTTOM[i] - BG_TOP[i]) * t) for i in range(3))
    return img.resize((w, h))


def compose(src: Path, out: Path, mode: str = "SLIDE", caption: str = "", page_no: int = 0, total: int = 0):
    """把任意页面图合成到 1920x1080 的统一画布。"""
    from PIL import Image, ImageDraw, ImageFilter, ImageFont

    W, H = VIDEO_W, VIDEO_H
    canvas = _bg((W, H)).convert("RGB")
    draw = ImageDraw.Draw(canvas)

    img = Image.open(src).convert("RGB")
    iw, ih = img.size

    if mode == "SLIDE":
        # 幻灯片：等比铺满，留 24px 边
        pad = 24
        scale = min((W - pad * 2) / iw, (H - pad * 2) / ih)
        nw, nh = int(iw * scale), int(ih * scale)
        img = img.resize((nw, nh), Image.LANCZOS)
        x, y = (W - nw) // 2, (H - nh) // 2
        # 投影
        shadow = Image.new("RGBA", (nw + 40, nh + 40), (0, 0, 0, 0))
        sd = ImageDraw.Draw(shadow)
        sd.rounded_rectangle([20, 20, nw + 20, nh + 20], radius=18, fill=(0, 0, 0, 120))
        shadow = shadow.filter(ImageFilter.GaussianBlur(14))
        canvas.paste(shadow, (x - 20, y - 20), shadow)
        canvas.paste(img, (x, y))
    else:
        # 文档：纸张卡片居中偏左，右侧留白放标题与进度
        pad_v = 60
        max_h = H - pad_v * 2
        max_w = int(W * 0.56)
        scale = min(max_w / iw, max_h / ih)
        nw, nh = int(iw * scale), int(ih * scale)
        img = img.resize((nw, nh), Image.LANCZOS)
        x, y = 72, (H - nh) // 2
        shadow = Image.new("RGBA", (nw + 60, nh + 60), (0, 0, 0, 0))
        sd = ImageDraw.Draw(shadow)
        sd.rounded_rectangle([30, 30, nw + 30, nh + 30], radius=10, fill=(0, 0, 0, 150))
        shadow = shadow.filter(ImageFilter.GaussianBlur(18))
        canvas.paste(shadow, (x - 30, y - 30), shadow)
        canvas.paste(img, (x, y))

        font_path = "/usr/share/fonts/opentype/noto/NotoSansCJK-Regular.ttc"
        if not os.path.exists(font_path):
            font_path = "/usr/share/fonts/opentype/noto/NotoSerifCJK-Regular.ttc"
        try:
            f_title = ImageFont.truetype(font_path, 46)
            f_meta = ImageFont.truetype(font_path, 22)
        except Exception:
            f_title = f_meta = ImageFont.load_default()

        rx = x + nw + 64
        rw = W - rx - 64
        if rw > 260:
            # 竖线装饰
            draw.rectangle([rx, y + 10, rx + 4, y + 96], fill=(56, 189, 248))
            _wrap_text(draw, caption, f_title, (rx + 24, y + 6), rw - 24, 56, (241, 245, 249), max_lines=4)
            draw.text((rx + 24, y + 6 + 6 * 62 + 18), f"{page_no:02d} / {total:02d}",
                      font=f_meta, fill=(148, 163, 184))

    return canvas


def _wrap_text(draw, text, font, xy, max_w, line_h, fill, max_lines=4):
    if not text:
        return
    x, y = xy
    line, lines = "", []
    for ch in text:
        if draw.textlength(line + ch, font=font) > max_w:
            lines.append(line)
            line = ch
            if len(lines) >= max_lines:
                break
        else:
            line += ch
    if line and len(lines) < max_lines:
        lines.append(line)
    if len(lines) == max_lines and len("".join(lines)) < len(text):
        lines[-1] = lines[-1][:-1] + "…"
    for i, ln in enumerate(lines):
        draw.text((x, y + i * line_h), ln, font=font, fill=fill)


def build_deck(pages: list[dict], scripts: list[str], title: str, out_pptx: Path,
               subtitle: str | None = None, footer_prefix: str = "口播 · ") -> Path:
    """把文档段落重排为 16:9 讲义 PPT（深色主题）。"""
    from pptx import Presentation
    from pptx.dml.color import RGBColor
    from pptx.enum.text import PP_ALIGN
    from pptx.util import Emu, Pt

    prs = Presentation()
    prs.slide_width = Emu(12192000)
    prs.slide_height = Emu(6858000)
    SW, SH = prs.slide_width, prs.slide_height
    blank = prs.slide_layouts[6]

    INK = RGBColor(0xF8, 0xFA, 0xFC)
    MUTED = RGBColor(0x94, 0xA3, 0xB8)
    ACCENT = RGBColor(0x38, 0xBD, 0xF8)
    DARK = RGBColor(0x0B, 0x12, 0x20)

    def bg(slide, c1=(11, 18, 32), c2=(19, 35, 60)):
        from pptx.enum.shapes import MSO_SHAPE
        rect = slide.shapes.add_shape(MSO_SHAPE.RECTANGLE, 0, 0, SW, SH)
        rect.line.fill.background()
        rect.fill.solid()
        rect.fill.fore_color.rgb = RGBColor(*c1)
        # 右下角装饰块
        deco = slide.shapes.add_shape(MSO_SHAPE.OVAL, int(SW * 0.72), int(SH * 0.55), int(SW * 0.5), int(SW * 0.5))
        deco.line.fill.background()
        deco.fill.solid()
        deco.fill.fore_color.rgb = RGBColor(*c2)

    def tb(slide, text, left, top, width, height, size, color=INK, bold=False, align=PP_ALIGN.LEFT, spacing=1.3):
        box = slide.shapes.add_textbox(left, top, width, height)
        tf = box.text_frame
        tf.word_wrap = True
        p = tf.paragraphs[0]
        p.alignment = align
        p.line_spacing = spacing
        r = p.add_run()
        r.text = text
        r.font.size = Pt(size)
        r.font.bold = bold
        r.font.name = "Noto Sans CJK SC"
        r.font.color.rgb = color
        return box

    # 封面
    s = prs.slides.add_slide(blank)
    bg(s, (8, 14, 26), (16, 42, 74))
    bar = s.shapes.add_shape(1, int(SW * 0.09), int(SH * 0.30), Emu(76200), Emu(900000))
    bar.line.fill.background()
    bar.fill.solid()
    bar.fill.fore_color.rgb = ACCENT
    tb(s, "训练营知识库 · 智能讲义", int(SW * 0.12), int(SH * 0.29), int(SW * 0.7), Emu(400000), 16, ACCENT)
    tb(s, title, int(SW * 0.12), int(SH * 0.36), int(SW * 0.78), Emu(1500000), 40, INK, True)
    tb(s, subtitle or f"共 {len(pages)} 讲 · 自动生成演说词与配音", int(SW * 0.12), int(SH * 0.62), int(SW * 0.78), Emu(400000), 16, MUTED)

    for i, (pg, sc) in enumerate(zip(pages, scripts), start=1):
        s = prs.slides.add_slide(blank)
        bg(s)
        bar = s.shapes.add_shape(1, int(SW * 0.075), int(SH * 0.17), Emu(63500), Emu(560000))
        bar.line.fill.background()
        bar.fill.solid()
        bar.fill.fore_color.rgb = ACCENT

        head = pg.get("title") or f"第 {i} 讲"
        tb(s, f"{i:02d}", int(SW * 0.075), int(SH * 0.09), Emu(700000), Emu(400000), 14, ACCENT, True)
        tb(s, head[:38], int(SW * 0.115), int(SH * 0.115), int(SW * 0.75), Emu(800000), 30, INK, True)

        bullets = pg.get("bullets") or []
        body = pg.get("text") or ""
        if bullets:
            lines = bullets[:5]
        else:
            lines = [x for x in body.replace("。", "。\n").split("\n") if x.strip()][:5]
        body_top = int(SH * 0.30)
        for j, ln in enumerate(lines):
            dot = s.shapes.add_shape(1, int(SW * 0.085), body_top + j * int(SH * 0.115) + Emu(90000), Emu(82000), Emu(82000))
            dot.line.fill.background()
            dot.fill.solid()
            dot.fill.fore_color.rgb = ACCENT if j == 0 else RGBColor(0x47, 0x55, 0x69)
            tb(s, ln[:60], int(SW * 0.105), body_top + j * int(SH * 0.115), int(SW * 0.78),
               Emu(500000), 18 if len(ln) < 40 else 16, INK if j == 0 else RGBColor(0xCB, 0xD5, 0xE1))

        # 底部演说词提示
        tb(s, f"{footer_prefix}{sc[:70]}", int(SW * 0.075), int(SH * 0.88), int(SW * 0.85), Emu(400000), 10, RGBColor(0x64, 0x74, 0x8B))
        tb(s, f"{i:02d} / {len(pages):02d}", int(SW * 0.87), int(SH * 0.90), Emu(900000), Emu(300000), 10, MUTED, align=PP_ALIGN.RIGHT)

    out_pptx.parent.mkdir(parents=True, exist_ok=True)
    prs.save(str(out_pptx))
    return out_pptx


def render_pages(src: Path, src_type: str, workdir: Path, mode: str = "ORIGINAL",
                 pages: list[dict] | None = None, scripts: list[str] | None = None,
                 deck_title: str = "") -> list[Path]:
    """返回每页的画面 PNG（已合成到 1920x1080）。

    文档模式（DOC）下画面张数与「讲解段数」对齐：
    段落数 != 原始页数时，按比例映射原始页图，保证画面与配音一一对应。
    """
    workdir = ensure_dir(workdir)
    pdf_dir = ensure_dir(workdir / "pdf")
    png_dir = ensure_dir(workdir / "png")

    if mode == "SLIDES" and pages is not None:
        deck = workdir / "deck.pptx"
        build_deck(pages, scripts or [], deck_title or src.stem, deck)
        pdf = to_pdf(deck, pdf_dir)
        raws = pdf_to_pngs(pdf, png_dir, dpi=110)
        kind = "SLIDE"
    else:
        if src_type == "pdf":
            pdf = src
        else:
            pdf = to_pdf(src, pdf_dir)
        raws = pdf_to_pngs(pdf, png_dir, dpi=110)
        kind = "SLIDE" if src_type == "ppt" else "DOC"

    if kind == "DOC" and pages:
        # 段落 → 原始页映射，输出与段落数一致的画面
        n_seg, n_raw = len(pages), len(raws)
        outs = []
        for i, pg in enumerate(pages):
            if n_raw == 1:
                raw = raws[0]
            elif n_seg == 1:
                raw = raws[0]
            else:
                raw = raws[min(n_raw - 1, round(i * (n_raw - 1) / (n_seg - 1)))]
            out = png_dir / f"page-{i + 1:02d}.jpg"
            compose(raw, out, "DOC", caption=pg.get("title", ""),
                    page_no=i + 1, total=n_seg).save(str(out), "JPEG", quality=85)
            outs.append(out)
        return outs

    outs = []
    total = len(raws)
    for i, rp in enumerate(raws, start=1):
        title = ""
        if pages and i - 1 < len(pages):
            title = pages[i - 1].get("title", "")
        out = png_dir / f"page-{i:02d}.jpg"
        compose(rp, out, kind, caption=title, page_no=i, total=total).save(str(out), "JPEG", quality=85)
        outs.append(out)
    return outs
