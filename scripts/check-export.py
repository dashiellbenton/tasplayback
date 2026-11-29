#!/usr/bin/env python3
"""Checks an exported video (M5): stream layout, frame count, duration and A/V sync.

    scripts/check-export.py <video.mp4> [--fps N] [--expect-frames N]

With -Dtasplayback.exportSyncTest=true the exporter paints a white frame wherever a recorded sound starts
within that frame, so every white frame must have an audio onset in the frame interval before it
((t - 1/fps, t]). The script prints the offset of the nearest onset for each flash. Needs ffmpeg, ffprobe
and numpy.
"""
import json
import subprocess
import sys

import numpy as np


def probe(path):
    out = subprocess.run(["ffprobe", "-v", "error", "-show_streams", "-show_format", "-count_frames", "-of", "json", path],
                         check=True, capture_output=True, text=True).stdout
    return json.loads(out)


def video_brightness(path, w=64, h=36):
    raw = subprocess.run(["ffmpeg", "-v", "error", "-i", path, "-an", "-vf", f"scale={w}:{h}", "-f", "rawvideo",
                          "-pix_fmt", "gray", "-"], check=True, capture_output=True).stdout
    return np.frombuffer(raw, dtype=np.uint8).reshape(-1, h * w).astype(np.float32).mean(axis=1)


def audio(path, rate=48000):
    raw = subprocess.run(["ffmpeg", "-v", "error", "-i", path, "-vn", "-ac", "1", "-ar", str(rate), "-f", "f32le", "-"],
                         check=True, capture_output=True).stdout
    return np.frombuffer(raw, dtype="<f4")


def onsets(x, rate, win=0.001):
    n = int(rate * win)
    m = len(x) // n
    env = np.sqrt((x[: m * n].reshape(m, n) ** 2).mean(axis=1)) + 1e-6
    db = 20 * np.log10(env)
    base = np.array([db[max(0, i - 30):max(1, i - 2)].mean() for i in range(m)])
    hits = np.where((db - base > 12) & (db > -50))[0]
    keep = []
    for i in hits:
        if not keep or i - keep[-1] > 30:
            keep.append(i)
    return np.array(keep) * win


def main():
    args = sys.argv[1:]
    path = args[0]
    fps = float(args[args.index("--fps") + 1]) if "--fps" in args else None
    expect = int(args[args.index("--expect-frames") + 1]) if "--expect-frames" in args else None
    info = probe(path)
    v = next(s for s in info["streams"] if s["codec_type"] == "video")
    a = next((s for s in info["streams"] if s["codec_type"] == "audio"), None)
    rate = v["r_frame_rate"]
    num, den = (int(p) for p in rate.split("/"))
    fps = fps or num / den
    frames = int(v.get("nb_read_frames", v.get("nb_frames", 0)))
    print(f"video: {v['codec_name']} {v['width']}x{v['height']} {rate} fps, {frames} frames, {float(v['duration']):.3f} s")
    if a:
        print(f"audio: {a['codec_name']} {a['sample_rate']} Hz {a['channels']} ch, {float(a['duration']):.3f} s")
    else:
        print("audio: MISSING")
    ok = a is not None
    if expect is not None:
        print(f"frame count: {frames} (expected {expect})")
        ok &= frames == expect

    b = video_brightness(path)
    flash = [i for i in range(len(b)) if b[i] > 235 and (i == 0 or b[i - 1] <= 235)]
    if flash and a:
        on = onsets(audio(path), 48000)
        offs = []
        for i in flash:
            t = i / fps
            near = on[np.argmin(np.abs(on - t))] if len(on) else np.nan
            offs.append((near - t) * 1000)
        offs = np.array(offs)
        inside = np.sum((offs > -1000 / fps - 2) & (offs <= 2))
        print(f"sync test: {len(flash)} flash frames, {len(on)} audio onsets; onset - flash: median {np.median(offs):+.1f} ms, "
              f"range {offs.min():+.1f}..{offs.max():+.1f} ms; {inside} of {len(flash)} within the frame interval (±2 ms)")
        ok &= inside >= 0.9 * len(flash)
    elif not flash:
        print("sync test: no flash frames (export without -Dtasplayback.exportSyncTest=true)")
    print("OK" if ok else "FAILED")
    sys.exit(0 if ok else 1)


if __name__ == "__main__":
    main()
