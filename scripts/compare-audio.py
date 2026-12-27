#!/usr/bin/env python3
"""Compares two WAV files by their loudness envelopes (A/B check for sound playback and the offline mix).

    scripts/compare-audio.py <reference.wav> <test.wav> [--max-lag-seconds N]

The reference is usually what the game played while recording (OpenAL's wave backend, see devtest.sh);
the test is the offline mix or the capture of a real-time replay. The files start at different moments
(the capture includes the title screen), so the test is aligned at the lag that maximizes the envelope
cross-correlation. Prints the lag, the envelope correlation at that lag, and the local timing error of
2-second windows (live game ticks jitter in wall time, so some spread is expected). Needs numpy.
"""
import sys

import numpy as np

WIN = 0.005  # envelope window, seconds


def load(path):
    # A small RIFF reader: OpenAL Soft writes WAVE_FORMAT_EXTENSIBLE float files, which the wave module
    # rejects, and leaves the sizes unset if the game is killed; the data then runs to the end of the file.
    data = open(path, "rb").read()
    if data[:4] != b"RIFF" or data[8:12] != b"WAVE":
        raise SystemExit(f"{path}: not a WAV file")
    pos, fmt, raw = 12, None, None
    while pos + 8 <= len(data):
        cid, size = data[pos:pos + 4], int.from_bytes(data[pos + 4:pos + 8], "little")
        body = data[pos + 8:pos + 8 + size] if cid != b"data" or size else data[pos + 8:]
        if cid == b"fmt ":
            fmt = body
        elif cid == b"data":
            raw = body
            break
        pos += 8 + size + (size & 1)
    tag, ch, rate = int.from_bytes(fmt[0:2], "little"), int.from_bytes(fmt[2:4], "little"), int.from_bytes(fmt[4:8], "little")
    bits = int.from_bytes(fmt[14:16], "little")
    if tag == 0xFFFE:
        tag = int.from_bytes(fmt[24:26], "little")
    raw = raw[: len(raw) // (ch * bits // 8) * (ch * bits // 8)]
    if tag == 3 and bits == 32:
        x = np.frombuffer(raw, dtype="<f4").astype(np.float32)
    elif tag == 1 and bits == 16:
        x = np.frombuffer(raw, dtype="<i2").astype(np.float32) / 32768.0
    elif tag == 1 and bits == 8:
        x = (np.frombuffer(raw, dtype=np.uint8).astype(np.float32) - 128) / 128.0
    else:
        raise SystemExit(f"{path}: unsupported format tag {tag}, {bits} bits")
    return rate, x.reshape(-1, ch).mean(axis=1)


def envelope(rate, x):
    n = int(rate * WIN)
    m = len(x) // n
    return np.sqrt((x[: m * n].reshape(m, n) ** 2).mean(axis=1))


def main():
    args = sys.argv[1:]
    max_lag = 120.0
    if "--max-lag-seconds" in args:
        i = args.index("--max-lag-seconds")
        max_lag = float(args[i + 1])
        del args[i:i + 2]
    ra, a = load(args[0])
    rb, b = load(args[1])
    ea, eb = envelope(ra, a), envelope(rb, b)
    la, lb = np.log(ea + 1e-4), np.log(eb + 1e-4)
    la -= la.mean()
    lb -= lb.mean()
    # lag L: test sample t corresponds to reference sample t + L
    n = len(la) + len(lb)
    size = 1 << (n - 1).bit_length()
    xc = np.fft.irfft(np.fft.rfft(la, size) * np.conj(np.fft.rfft(lb, size)), size)
    lags = np.concatenate([np.arange(0, len(la)), np.arange(-len(lb) + 1, 0)])
    vals = np.concatenate([xc[: len(la)], xc[size - len(lb) + 1:]])
    ok = np.abs(lags) <= max_lag / WIN
    lag = int(lags[ok][np.argmax(vals[ok])])
    lo, hi = max(0, -lag), min(len(eb), len(ea) - lag)
    ta, tb = ea[lo + lag: hi + lag], eb[lo:hi]
    corr = float(np.corrcoef(np.log(ta + 1e-4), np.log(tb + 1e-4))[0, 1])
    # timing: best local lag of each 2 s window (with sound in it) around the global alignment
    win, search = int(2 / WIN), int(0.25 / WIN)
    lta, ltb = np.log(ta + 1e-4), np.log(tb + 1e-4)
    local = []
    for s in range(search, len(ltb) - win - search, win):
        seg = ltb[s:s + win]
        if seg.std() < 0.3:
            continue
        cs = [np.corrcoef(seg, ref)[0, 1] if ref.std() > 1e-3 else -1.0
              for ref in (lta[s + d:s + d + win] for d in range(-search, search + 1))]
        local.append((int(np.argmax(cs)) - search, max(cs)))
    print(f"lag {lag * WIN:.3f} s, overlap {len(tb) * WIN:.1f} s")
    print(f"log-envelope correlation {corr:.3f}")
    if local:
        d = np.array([l for l, _ in local]) * WIN * 1000
        c = np.array([c for _, c in local])
        print(f"2 s windows: {len(local)}, local lag median {np.median(d):+.0f} ms, spread {d.min():+.0f}..{d.max():+.0f} ms, "
              f"window correlation min {c.min():.2f} median {np.median(c):.2f}")
    print(f"rms: reference {float(np.sqrt((ta ** 2).mean())):.4f}, test {float(np.sqrt((tb ** 2).mean())):.4f}")


if __name__ == "__main__":
    main()
