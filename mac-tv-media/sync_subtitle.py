#!/usr/bin/env python3
"""Find the time shift (and frame-rate scale) that lines an .srt up with a video's speech.

Speech activity is taken from the video's audio (voice band, 100 ms windows); the subtitle's
on-screen intervals are compared against it for every shift in +-120 s and a few frame-rate
scales (23.976 <-> 24 <-> 25). Prints the best match and can write a retimed .srt.

usage: sync_subtitle.py VIDEO SRT [OUT_SRT]
"""
import audioop
import re
import subprocess
import sys

STEP = 0.1  # seconds per bin


def speech_mask(video):
    cmd = ["ffmpeg", "-v", "error", "-i", video, "-vn", "-ac", "1", "-ar", "8000",
           "-af", "highpass=f=300,lowpass=f=3400", "-f", "s16le", "-"]
    p = subprocess.Popen(cmd, stdout=subprocess.PIPE)
    chunk = int(8000 * STEP) * 2
    levels = []
    while True:
        b = p.stdout.read(chunk)
        if len(b) < chunk:
            break
        levels.append(audioop.rms(b, 2))
    p.wait()
    srt = sorted(levels)
    thr = srt[int(len(srt) * 0.60)]  # loudest 40% of the film's voice band counts as speech
    return [1 if v > thr else 0 for v in levels]


def parse_srt(path):
    text = open(path, encoding="utf-8", errors="replace").read()
    ts = re.findall(r"(\d+):(\d+):(\d+)[,.](\d+)\s*-->\s*(\d+):(\d+):(\d+)[,.](\d+)", text)
    out = []
    for h1, m1, s1, f1, h2, m2, s2, f2 in ts:
        a = int(h1) * 3600 + int(m1) * 60 + int(s1) + int(f1) / 1000
        b = int(h2) * 3600 + int(m2) * 60 + int(s2) + int(f2) / 1000
        out.append((a, b))
    return out


def score(speech, cues, shift, scale):
    n = len(speech)
    hit = total = 0
    for a, b in cues:
        i = int((a * scale + shift) / STEP)
        j = int((b * scale + shift) / STEP)
        for k in range(max(i, 0), min(j, n)):
            hit += speech[k]
            total += 1
    return hit / total if total else 0


def fmt(t):
    t = max(t, 0)
    h = int(t // 3600); m = int(t % 3600 // 60); s = t % 60
    return f"{h:02d}:{m:02d}:{int(s):02d},{int(round((s - int(s)) * 1000)) % 1000:03d}"


def main():
    video, srt = sys.argv[1], sys.argv[2]
    speech = speech_mask(video)
    cues = parse_srt(srt)
    base = score(speech, cues, 0.0, 1.0)
    best = (base, 0.0, 1.0)
    scales = [1.0, 24 / 23.976, 23.976 / 24, 25 / 24, 24 / 25, 25 / 23.976, 23.976 / 25]
    for scale in scales:  # coarse 1 s grid, then refine around the winner
        for shift in [x * 1.0 for x in range(-120, 121)]:
            sc = score(speech, cues, shift, scale)
            if sc > best[0]:
                best = (sc, shift, scale)
    _, s0, k0 = best
    for shift in [s0 + x * STEP for x in range(-15, 16)]:
        sc = score(speech, cues, shift, k0)
        if sc > best[0]:
            best = (sc, shift, k0)
    sc, shift, scale = best
    print(f"as-is match {base:.3f}; best {sc:.3f} at shift {shift:+.1f}s scale {scale:.5f}")
    if len(sys.argv) > 3:
        text = open(srt, encoding="utf-8").read()
        def re_time(m):
            a = int(m[1]) * 3600 + int(m[2]) * 60 + int(m[3]) + int(m[4]) / 1000
            return fmt(a * scale + shift)
        text = re.sub(r"(\d+):(\d+):(\d+)[,.](\d+)", re_time, text)
        open(sys.argv[3], "w", encoding="utf-8").write(text)
        print("wrote", sys.argv[3])


if __name__ == "__main__":
    main()
