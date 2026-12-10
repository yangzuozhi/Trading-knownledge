"""创作引擎 CLI。

用法：
  python3 -m creator.cli parse --file x.pptx --type ppt --out parse.json
  python3 -m creator.cli build --job job.json
"""
from __future__ import annotations

import argparse
import json
import shutil
import sys
import traceback
from pathlib import Path

from . import document, outline, render, script as script_mod, speech, tts, video as video_mod
from .util import cleanup_dir, concat_audio, emit, ensure_dir, media_duration_ms


def cmd_parse(args):
    data = document.parse(args.file, args.type)
    if args.out:
        Path(args.out).write_text(json.dumps(data, ensure_ascii=False, indent=1), encoding="utf-8")
    print("__RESULT__" + json.dumps(data, ensure_ascii=False))


def cmd_probe(args):
    """视频快速体检：只读容器元信息，不做语音识别（秒回）。"""
    src = Path(args.file)
    meta = speech.probe(src)
    dur = int(meta["duration"])
    data = {
        "docKind": "VIDEO",
        "detected": f"视频 · {meta['width']}×{meta['height']} · {dur // 60:02d}:{dur % 60:02d}"
                    + ("（含音轨）" if meta["hasAudio"] else "（无音轨）"),
        "reason": f"容器 {meta['format']}｜时长 {dur} 秒｜大小 {round(meta['size'] / 1024 / 1024, 1)} MB",
        "pageCount": 0,
        "duration": meta["duration"],
        "width": meta["width"],
        "height": meta["height"],
        "hasAudio": meta["hasAudio"],
        "size": meta["size"],
        "pages": [],
    }
    print("__RESULT__" + json.dumps(data, ensure_ascii=False))


def cmd_build_video(job, out_dir, url_prefix, src, title, topic):
    """视频 → 文字稿 / 提炼讲义 PPT。"""
    workdir = ensure_dir(out_dir / "work")

    emit("ASR", 4, "正在读取视频并抽取音轨…")
    res = speech.transcribe(
        src, workdir,
        max_seconds=job.get("maxSeconds"),
        on_progress=lambda p, t: emit("ASR", p, t),
    )
    emit("ASR", 44, f"识别完成：{res['chars']} 字 / {len(res['segments'])} 句")

    emit("OUTLINE", 48, "正在切分段落并提炼要点…")
    paras = outline.split_paragraphs(res["segments"])
    total_chars = res["chars"]
    od = outline.make_outline(title, paras, total_chars,
                              target_pages=int(job.get("targetPages") or 7))
    emit("OUTLINE", 58, f"整理出 {len(paras)} 个段落 · {len(od['pages'])} 页大纲")

    # 文字稿三件套
    (out_dir / "transcript.txt").write_text(
        "\n\n".join(f"[{outline.fmt_time(p['start'])}] {p['text']}" for p in paras),
        encoding="utf-8")
    (out_dir / "transcript.srt").write_text(outline.to_srt(paras), encoding="utf-8")
    (out_dir / "outline.json").write_text(
        json.dumps(od, ensure_ascii=False, indent=1), encoding="utf-8")
    transcript_url = f"{url_prefix}/transcript.txt"

    # 提炼 PPT
    ppt_url = ""
    if job.get("wantPpt", True):
        emit("PPT", 66, "正在生成提炼讲义 PPT…")
        deck = out_dir / "deck.pptx"
        dur = int(res["meta"]["duration"])
        cover = workdir / "cover.jpg"
        try:
            video_mod.poster(src, cover, at=dur / 2)
            (out_dir / "cover.jpg").write_bytes(cover.read_bytes())
        except Exception:
            pass
        render.build_deck(
            [{"title": p["title"], "bullets": p["bullets"]} for p in od["pages"]],
            [p.get("voice", "") for p in od["pages"]],
            title, deck,
            subtitle=f"由视频自动提炼 · 原片 {dur // 60:02d}:{dur % 60:02d} · {len(paras)} 段/{total_chars} 字",
            footer_prefix="原文 · ",
        )
        ppt_url = f"{url_prefix}/deck.pptx"
        emit("PPT", 82, "讲义 PPT 已生成")

    emit("DONE", 96, "正在整理结果…")
    segs = []
    for p in paras:
        segs.append({
            "no": p["no"],
            "title": outline.fmt_time(p["start"]),
            "script": p["text"],
            "durationMs": int((p["end"] - p["start"]) * 1000),
            "audioUrl": "",
            "imageUrl": "",
        })

    result = {
        "docKind": "VIDEO",
        "detected": f"视频讲解 · {res['meta']['width']}×{res['meta']['height']} · "
                    f"{int(res['meta']['duration']) // 60:02d}:{int(res['meta']['duration']) % 60:02d}",
        "reason": f"识别语言 {res['language']}（置信度 {res['languageProb']}）｜"
                  f"{len(res['segments'])} 句 / {len(paras)} 段 / {total_chars} 字",
        "pageCount": len(paras),
        "durationSec": int(res["meta"]["duration"]),
        "videoUrl": "",
        "audioUrl": "",
        "pptUrl": ppt_url,
        "coverUrl": f"{url_prefix}/cover.jpg" if (out_dir / "cover.jpg").exists() else "",
        "transcriptUrl": transcript_url,
        "summary": od["summary"],
        "keywords": od["keywords"],
        "points": od["points"],
        "segments": segs,
    }
    cleanup_dir(workdir)
    emit("DONE", 100, "提炼完成")
    print("__RESULT__" + json.dumps(result, ensure_ascii=False))


def cmd_build(args):
    job = json.loads(Path(args.job).read_text(encoding="utf-8"))
    out_dir = ensure_dir(job["outDir"])
    url_prefix = job.get("urlPrefix", "").rstrip("/")
    src = Path(job["srcFile"])
    src_type = (job.get("srcType") or src.suffix.lstrip(".")).lower()
    src_type = {"ppt": "ppt", "pptx": "ppt", "doc": "doc", "docx": "doc", "pdf": "pdf",
                "mp4": "video", "mov": "video", "avi": "video", "mkv": "video",
                "webm": "video", "m4v": "video", "flv": "video"}.get(src_type, src_type)
    title = job.get("title") or src.stem
    topic = job.get("topic") or title

    # 视频：走「语音识别 → 文字稿 → 提炼 PPT」专用链路
    if src_type == "video":
        return cmd_build_video(job, out_dir, url_prefix, src, title, topic)

    render_mode = job.get("renderMode", "ORIGINAL")
    script_source = job.get("scriptSource", "GENERATED")

    # 1) 解析
    emit("PARSING", 4, "正在识别文档结构…")
    parsed = job.get("parsed") or document.parse(src, src_type)
    pages = parsed["pages"]
    if not pages:
        raise RuntimeError("文档未解析出任何内容")
    emit("PARSING", 10, f"识别完成：{parsed['detected']}", docKind=parsed["docKind"])

    # 2) 演说词
    emit("SCRIPT", 14, "正在为每一页撰写演说词…")
    scripts = script_mod.build_scripts(pages, topic, source=script_source)
    scripts = script_mod.polish_with_llm(scripts, pages, topic)
    emit("SCRIPT", 24, f"已生成 {len(scripts)} 条演说词")

    # 3) 配音
    audio_dir = ensure_dir(out_dir / "audio")
    voice = job.get("voice", "zh-CN-YunxiNeural")
    rate = job.get("rate", "+0%")
    emit("TTS", 26, f"正在合成语音（{len(scripts)} 段）…")

    def tts_progress(done, total):
        emit("TTS", 26 + int(30 * done / max(1, total)), f"语音合成 {done}/{total}")

    metas = tts.synthesize(scripts, audio_dir, voice, rate, on_progress=tts_progress)
    total_ms = sum(m["durationMs"] for m in metas)
    emit("TTS", 56, f"语音合成完成，总时长 {total_ms // 1000} 秒")

    # 4) 画面
    emit("RENDER", 58, "正在渲染画面…")
    images = render.render_pages(src, src_type, out_dir, mode=render_mode,
                                 pages=pages, scripts=scripts, deck_title=title)
    emit("RENDER", 72, f"已渲染 {len(images)} 页画面")

    # 5) 视频
    video_url = audio_url = ppt_url = cover_url = ""
    video_path = out_dir / "video.mp4"
    if job.get("wantVideo", True):
        emit("VIDEO", 74, "正在合成播放视频…")

        def v_progress(done, total):
            emit("VIDEO", 74 + int(18 * done / max(1, total)), f"视频合成 {done}/{total}")

        n = min(len(images), len(metas))
        video_mod.build_video(images[:n], [audio_dir / m["file"] for m in metas[:n]],
                              [m["durationMs"] for m in metas[:n]], video_path, out_dir / "work",
                              on_progress=v_progress)
        video_url = f"{url_prefix}/video.mp4"
        try:
            video_mod.poster(video_path, out_dir / "cover.jpg")
            cover_url = f"{url_prefix}/cover.jpg"
        except Exception:
            pass
        emit("VIDEO", 93, "视频已生成")

    # 6) 整段音频
    if job.get("wantAudio", True):
        emit("AUDIO", 94, "正在合成整段音频…")
        parts = [audio_dir / m["file"] for m in metas]
        concat_audio(parts, out_dir / "audio.mp3")
        audio_url = f"{url_prefix}/audio.mp3"

    # 7) 讲义 PPT
    if job.get("wantPpt") or render_mode == "SLIDES":
        deck_src = out_dir / "deck.pptx"
        if not deck_src.exists():
            render.build_deck(pages, scripts, title, deck_src)
        ppt_url = f"{url_prefix}/deck.pptx"

    # 8) 封面兜底
    if not cover_url and images:
        try:
            shutil.copy(images[0], out_dir / "cover.png")
            cover_url = f"{url_prefix}/cover.png"
        except Exception:
            pass

    # 9) 保留逐页画面（供前端分页预览），清理其余中间产物
    cleanup_dir(out_dir / "work")
    cleanup_dir(out_dir / "pdf")
    for junk in (out_dir / "task.json",):
        junk.unlink(missing_ok=True)

    segs = []
    for i, (pg, sc, meta) in enumerate(zip(pages, scripts, metas), start=1):
        img = out_dir / "png" / f"page-{i:02d}.jpg"
        segs.append({
            "no": i,
            "title": pg.get("title", ""),
            "script": sc,
            "durationMs": meta["durationMs"],
            "audioUrl": f"{url_prefix}/audio/{meta['file']}",
            "imageUrl": f"{url_prefix}/png/page-{i:02d}.jpg" if img.exists() else "",
        })

    result = {
        "docKind": parsed["docKind"],
        "detected": parsed["detected"],
        "reason": parsed["reason"],
        "pageCount": len(pages),
        "durationSec": total_ms // 1000,
        "videoUrl": video_url,
        "audioUrl": audio_url,
        "pptUrl": ppt_url,
        "coverUrl": cover_url,
        "segments": segs,
    }
    emit("DONE", 100, "创作完成")
    print("__RESULT__" + json.dumps(result, ensure_ascii=False))


def main(argv=None):
    ap = argparse.ArgumentParser(prog="creator")
    sub = ap.add_subparsers(dest="cmd", required=True)

    p1 = sub.add_parser("parse")
    p1.add_argument("--file", required=True)
    p1.add_argument("--type", default="")
    p1.add_argument("--out", default="")
    p1.set_defaults(func=cmd_parse)

    p3 = sub.add_parser("probe")
    p3.add_argument("--file", required=True)
    p3.set_defaults(func=cmd_probe)

    p2 = sub.add_parser("build")
    p2.add_argument("--job", required=True)
    p2.set_defaults(func=cmd_build)

    args = ap.parse_args(argv)
    try:
        args.func(args)
        return 0
    except Exception as e:
        emit("ERROR", 0, str(e)[:300])
        traceback.print_exc(file=sys.stderr)
        return 1


if __name__ == "__main__":
    sys.exit(main())
