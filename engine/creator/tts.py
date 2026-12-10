"""语音合成：edge-tts 多音色并发，输出 mp3 与时长。"""
from __future__ import annotations

import asyncio
from pathlib import Path

from .util import media_duration_ms

VOICES = [
    {"id": "zh-CN-YunxiNeural", "name": "云希 · 青年男声", "gender": "男", "tag": "亲和讲解", "desc": "语速适中，适合课程讲授与产品介绍"},
    {"id": "zh-CN-XiaoxiaoNeural", "name": "晓晓 · 温柔女声", "gender": "女", "tag": "温润", "desc": "自然柔和，适合知识科普与通识内容"},
    {"id": "zh-CN-YunjianNeural", "name": "云健 · 浑厚男声", "gender": "男", "tag": "解说", "desc": "低沉有力，适合纪录片式旁白与宣传片"},
    {"id": "zh-CN-XiaoyiNeural", "name": "晓伊 · 活泼女声", "gender": "女", "tag": "轻快", "desc": "明快亲切，适合运营类、活动类内容"},
    {"id": "zh-CN-YunyangNeural", "name": "云扬 · 新闻男声", "gender": "男", "tag": "播报", "desc": "字正腔圆，适合政策解读与新闻播报"},
    {"id": "zh-CN-XiaochenNeural", "name": "晓辰 · 知性女声", "gender": "女", "tag": "知性", "desc": "从容沉稳，适合商业分析与访谈"},
]

SEM = asyncio.Semaphore(4)


async def _one(text: str, voice: str, rate: str, out: Path, retries: int = 2):
    import edge_tts

    for attempt in range(retries + 1):
        try:
            comm = edge_tts.Communicate(text, voice, rate=rate, volume="+0%")
            await comm.save(str(out))
            if out.exists() and out.stat().st_size > 1024:
                return
            raise RuntimeError("输出文件过小")
        except Exception:
            if attempt >= retries:
                raise
            await asyncio.sleep(1.2 * (attempt + 1))


async def _swarm(jobs: list[tuple[str, Path]], voice: str, rate: str):
    async def guarded(text, path):
        async with SEM:
            await _one(text, voice, rate, path)

    await asyncio.gather(*[guarded(t, p) for t, p in jobs])


def synthesize(texts: list[str], outdir: Path, voice: str, rate: str = "+0%",
               on_progress=None) -> list[dict]:
    """批量合成，返回 [{file, durationMs}]。"""
    outdir.mkdir(parents=True, exist_ok=True)
    jobs: list[tuple[str, Path]] = []
    for i, t in enumerate(texts, start=1):
        jobs.append((t, outdir / f"seg-{i:02d}.mp3"))

    if on_progress:
        on_progress(0, len(jobs))

    # 分批并发，便于回传进度
    batch = 4
    results = [None] * len(jobs)
    loop = asyncio.new_event_loop()
    try:
        for start in range(0, len(jobs), batch):
            chunk = jobs[start:start + batch]
            loop.run_until_complete(_swarm(chunk, voice, rate))
            for offset, (_, path) in enumerate(chunk):
                idx = start + offset
                results[idx] = {"file": path.name, "durationMs": media_duration_ms(path)}
            if on_progress:
                on_progress(min(len(jobs), start + batch), len(jobs))
    finally:
        loop.close()
    return results
