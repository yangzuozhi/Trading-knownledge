"""语音识别（ASR）：把视频/音频里的讲解转成带时间戳的中文文字稿。

依赖 faster-whisper（CPU int8）+ edge-tts 同源的 ffmpeg 音频抽取。
模型默认 small（中文准确率与速度平衡最好），可用 CAMPUS_ASR_MODEL 覆盖。
国内网络通过 HF 镜像 https://hf-mirror.com 拉取权重。
"""
from __future__ import annotations

import json
import os
import re
import subprocess
import tempfile
from pathlib import Path

MODEL_NAME = os.environ.get("CAMPUS_ASR_MODEL", "small")
HF_ENDPOINT = os.environ.get("CAMPUS_HF_ENDPOINT", "https://hf-mirror.com")

# 常见同音/近音误识别（创业与教学场景高频词）
FIX_WORDS = [
    ("画部", "画布"), ("化部", "画布"), ("话部", "画布"),
    ("戏分", "细分"), ("细份", "细分"),
    ("净品", "竞品"), ("竟品", "竞品"), ("竞平", "竞品"),
    ("自还是", "自嗨式"), ("自嗨是", "自嗨式"), ("自嗨什", "自嗨式"),
    ("处达", "触达"), ("触答", "触达"),
    ("对其同", "对齐同"), ("对其", "对齐"),
    ("进品", "竞品"),
    ("商业模", "商业模式"),
    ("复够", "复购"), ("复钩", "复购"),
    ("留村", "留存"), ("留寸", "留存"),
    ("转划", "转化"), ("转画", "转化"),
    ("闭还", "闭环"), ("闭换", "闭环"),
    ("最小可形", "最小可行"),
    ("付废", "付费"), ("付飞", "付费"),
    ("融姿", "融资"), ("融资轮刺", "融资轮次"),
    ("路眼", "路演"), ("路盐", "路演"),
    ("团堆", "团队"), ("团对", "团队"),
    ("价值主长", "价值主张"), ("价值主涨", "价值主张"),
    ("渠道通录", "渠道通路"), ("渠道通露", "渠道通路"),
    ("必须自鉴", "必须自建"), ("自建能", "自建"),
    ("定价毛点", "定价锚点"), ("毛点", "锚点"),
    ("曝光道", "曝光到"),
    ("商业式式", "商业模式"), ("模式式", "模式"),
    ("三件是", "三件事"), ("三条是", "三条"), ("三件事是", "三件事"),
    ("次第", "其次"), ("客护", "客户"), ("课户", "客户"),
    ("场景话", "场景化"), ("产品话", "产品化"),
    ("专心智智", "专心致志"), ("专心置智", "专心致志"),
    ("本性都", "本性"), ("与生居来", "与生俱来"), ("与生具来", "与生俱来"),
]

_model = None


def _load_model():
    global _model
    if _model is None:
        from faster_whisper import WhisperModel
        os.environ.setdefault("HF_ENDPOINT", HF_ENDPOINT)
        _model = WhisperModel(MODEL_NAME, device="cpu", compute_type="int8")
    return _model


def extract_audio(src: Path, dst: Path, max_seconds: float | None = None) -> Path:
    """抽 16k 单声道 wav，whisper 的最佳输入格式。"""
    cmd = ["ffmpeg", "-y", "-v", "error", "-i", str(src)]
    if max_seconds:
        cmd += ["-t", str(max_seconds)]
    cmd += ["-vn", "-ar", "16000", "-ac", "1", "-c:a", "pcm_s16le", str(dst)]
    subprocess.run(cmd, check=True)
    return dst


def probe(src: Path) -> dict:
    """读取时长、分辨率、是否有音轨、码率等基础信息。"""
    out = subprocess.run(
        ["ffprobe", "-v", "error", "-print_format", "json",
         "-show_format", "-show_streams", str(src)],
        capture_output=True, text=True, check=True,
    ).stdout
    data = json.loads(out)
    fmt = data.get("format", {})
    dur = float(fmt.get("duration") or 0)
    w = h = 0
    has_audio = False
    for st in data.get("streams", []):
        if st.get("codec_type") == "video":
            w, h = int(st.get("width") or 0), int(st.get("height") or 0)
        if st.get("codec_type") == "audio":
            has_audio = True
    return {
        "duration": dur,
        "width": w,
        "height": h,
        "hasAudio": has_audio,
        "size": int(fmt.get("size") or 0),
        "format": fmt.get("format_name", ""),
    }


def _to_simplified(text: str) -> str:
    try:
        from opencc import OpenCC
        return OpenCC("t2s").convert(text)
    except Exception:
        return text


def _dedupe(text: str) -> str:
    """消除 ASR 常见的相邻重复字/重复词（如 商业模式式、画布画布、式式式）。"""
    t = text
    # 三连重复字 → 单字
    t = re.sub(r"(.)\1{2,}", r"\1", t)
    # 长度 2-4 的相邻重复子串（仅汉字）→ 一次，要求重复至少两遍
    for _ in range(3):
        new = re.sub(r"([\u4e00-\u9fa5]{2,4})\1", r"\1", t)
        if new == t:
            break
        t = new
    return t


def fix_text(text: str) -> str:
    """繁转简 + 术语纠错 + 空格规整。"""
    t = _to_simplified(text)
    for bad, good in FIX_WORDS:
        t = t.replace(bad, good)
    t = _dedupe(t)
    t = re.sub(r"\s+", "", t)
    t = t.replace(",", "，").replace("?", "？").replace("!", "！")
    t = re.sub(r"，{2,}", "，", t)
    return t.strip()


def transcribe(src: Path, workdir: Path, max_seconds: float | None = None,
               on_progress=None) -> dict:
    """返回 {info, segments:[{start,end,text}], text, language}"""
    workdir = Path(workdir)
    workdir.mkdir(parents=True, exist_ok=True)
    meta = probe(src)
    if not meta["hasAudio"]:
        raise RuntimeError("该视频没有音轨，无法提取文字")

    wav = extract_audio(src, workdir / "asr.wav", max_seconds)
    if on_progress:
        on_progress(8, "已抽取音轨，开始语音识别…")

    model = _load_model()
    seg_iter, info = model.transcribe(
        str(wav), language="zh", vad_filter=True, beam_size=5,
        initial_prompt="以下是普通话讲解，内容涉及创业、商业模式、教学课程。",
        condition_on_previous_text=False,
    )

    total = max(meta["duration"], 1.0)
    if max_seconds:
        total = min(total, max_seconds)
    segs = []
    for s in seg_iter:
        txt = fix_text(s.text)
        if len(txt) < 2:
            continue
        segs.append({"start": round(s.start, 2), "end": round(s.end, 2), "text": txt})
        if on_progress:
            pct = 8 + int(34 * min(1.0, s.end / total))
            on_progress(min(pct, 42), f"识别中… 已转写 {int(s.end)}/{int(total)} 秒")

    if not segs:
        raise RuntimeError("未能识别出有效语音内容，请确认视频为中文讲解且音量正常")

    text = "".join(x["text"] for x in segs)
    return {
        "meta": meta,
        "segments": segs,
        "text": text,
        "language": info.language,
        "languageProb": round(info.language_probability, 3) if info.language_probability else 0,
        "chars": len(text),
    }
