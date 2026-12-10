"""创作引擎通用工具：进度上报、命令行执行、文件处理。"""
from __future__ import annotations

import json
import os
import shutil
import subprocess
import sys
import time
from pathlib import Path

FFMPEG = "/usr/local/bin/ffmpeg"
FFPROBE = "/usr/local/bin/ffprobe"
SOFFICE = "/usr/bin/soffice"
PDFTOPPM = "/usr/bin/pdftoppm"

VIDEO_W, VIDEO_H = 1920, 1080


def emit(stage: str, progress: int, text: str, **extra):
    """向 stdout 输出一行 JSON 进度，供 Java 侧读取。"""
    payload = {"stage": stage, "progress": max(0, min(100, int(progress))), "text": text}
    payload.update(extra)
    sys.stdout.write(json.dumps(payload, ensure_ascii=False) + "\n")
    sys.stdout.flush()


def run(cmd: list[str], timeout: int = 900, cwd: str | None = None) -> subprocess.CompletedProcess:
    env = os.environ.copy()
    env.setdefault("HOME", "/root")
    env["LC_ALL"] = "C.UTF-8"
    return subprocess.run(
        cmd,
        capture_output=True,
        text=True,
        timeout=timeout,
        cwd=cwd,
        env=env,
    )


def ensure_dir(p: str | Path) -> Path:
    path = Path(p)
    path.mkdir(parents=True, exist_ok=True)
    return path


def safe_slug(text: str, fallback: str = "material") -> str:
    keep = []
    for ch in (text or ""):
        if ch.isalnum() or ch in "-_":
            keep.append(ch)
        elif ch in " \t·、，。,.（）()《》[]【】":
            continue
    slug = "".join(keep)[:40]
    return slug or fallback


def media_duration_ms(path: str | Path) -> int:
    """返回音视频时长（毫秒）。"""
    p = run([FFPROBE, "-v", "error", "-show_entries", "format=duration",
             "-of", "default=nw=1:nk=1", str(path)], timeout=60)
    try:
        return int(float(p.stdout.strip()) * 1000)
    except Exception:
        return 0


def concat_audio(parts: list[Path], out: Path) -> Path:
    """按顺序拼接音频（同编码 mp3 直接 copy）。"""
    lst = out.with_suffix(".txt")
    lst.write_text("".join(f"file '{p.resolve()}'\n" for p in parts), encoding="utf-8")
    r = run([FFMPEG, "-y", "-f", "concat", "-safe", "0", "-i", str(lst),
             "-c", "copy", str(out)], timeout=300)
    if r.returncode != 0 or not out.exists():
        raise RuntimeError(f"音频拼接失败: {r.stderr[-400:]}")
    lst.unlink(missing_ok=True)
    return out


def human_size(n: int) -> str:
    for unit in ("B", "KB", "MB", "GB"):
        if n < 1024:
            return f"{n:.0f}{unit}"
        n /= 1024
    return f"{n:.1f}TB"


def cleanup_dir(p: Path):
    if p.exists():
        shutil.rmtree(p, ignore_errors=True)


def now_ms() -> int:
    return int(time.time() * 1000)
