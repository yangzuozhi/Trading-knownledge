"""视频装配：每页静帧 + 配音 → 单段视频 → 拼接成片。"""
from __future__ import annotations

from pathlib import Path

from .util import FFMPEG, run

TAIL = 0.45   # 每段尾部留白（秒）
FADE = 0.35


def _segment(img: Path, audio: Path, dur: float, out: Path) -> Path:
    total = max(1.2, dur + TAIL)
    fade_out_at = max(0.2, total - FADE)
    vf = (
        "scale=1920:1080:force_original_aspect_ratio=decrease,"
        "pad=1920:1080:(ow-iw)/2:(oh-ih)/2:color=0x0a1120,setsar=1,"
        f"fade=t=in:st=0:d={FADE},fade=t=out:st={fade_out_at:.2f}:d={FADE}"
    )
    cmd = [
        FFMPEG, "-y", "-loop", "1", "-framerate", "25", "-i", str(img),
        "-i", str(audio),
        "-vf", vf,
        "-af", f"adelay=150|150,apad=pad_dur={TAIL}",
        "-c:v", "libopenh264", "-b:v", "2500k", "-pix_fmt", "yuv420p",
        "-c:a", "aac", "-b:a", "160k", "-ar", "44100", "-ac", "2",
        "-t", f"{total:.2f}", "-shortest",
        "-movflags", "+faststart",
        str(out),
    ]
    r = run(cmd, timeout=600)
    if r.returncode != 0 or not out.exists():
        raise RuntimeError(f"视频段合成失败: {r.stderr[-500:]}")
    return out


def build_video(images: list[Path], audios: list[Path], durations: list[int], out: Path,
                workdir: Path, on_progress=None) -> Path:
    workdir.mkdir(parents=True, exist_ok=True)
    segdir = workdir / "segs"
    segdir.mkdir(exist_ok=True)

    segs: list[Path] = []
    n = min(len(images), len(audios))
    for i in range(n):
        dur = max(1.0, durations[i] / 1000.0)
        seg = _segment(images[i], audios[i], dur, segdir / f"s{i + 1:02d}.mp4")
        segs.append(seg)
        if on_progress:
            on_progress(i + 1, n)

    lst = workdir / "concat.txt"
    lst.write_text("".join(f"file '{p.resolve()}'\n" for p in segs), encoding="utf-8")
    r = run([FFMPEG, "-y", "-f", "concat", "-safe", "0", "-i", str(lst),
             "-c", "copy", "-movflags", "+faststart", str(out)], timeout=900)
    if r.returncode != 0 or not out.exists():
        # 回退：重编码拼接
        r2 = run([FFMPEG, "-y", "-f", "concat", "-safe", "0", "-i", str(lst),
                  "-c:v", "libopenh264", "-b:v", "2500k",
                  "-c:a", "aac", "-b:a", "160k", "-movflags", "+faststart", str(out)], timeout=1800)
        if r2.returncode != 0:
            raise RuntimeError(f"视频拼接失败: {r.stderr[-400:]} / {r2.stderr[-400:]}")
    return out


def poster(video: Path, out: Path, at: float = 0.5) -> Path:
    """抽一帧作为封面。at 为秒数，超出片长时自动回退到中间位置。"""
    r = run([FFMPEG, "-y", "-ss", f"{max(0.0, at):.2f}", "-i", str(video),
             "-frames:v", "1", "-q:v", "3", str(out)], timeout=120)
    if r.returncode != 0 or not out.exists():
        r = run([FFMPEG, "-y", "-i", str(video), "-ss", "0.5", "-frames:v", "1",
                 "-q:v", "3", str(out)], timeout=120)
    return out if out.exists() else video

