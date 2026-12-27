#!/usr/bin/env python3
"""Build tv.m3u from ~/Movies/TV for the TV app and VLC.

Every video becomes an M3U entry tagged tvg-type="movie" (or "series" when the name carries an
SxxEyy marker), so the TV app files it as VOD with resume. URLs point at the Caddy server.

The folder is read through the local Caddy server (JSON directory listings and byte ranges), not
from disk: macOS privacy protection stops a background python from reading ~/Movies, while Caddy
already serves it. MP4/MOV files whose moov atom sits after the media data start slowly over the
network; they are listed in the report (never modified here).
"""
import json
import os
import re
import struct
import sys
import urllib.parse
import urllib.request
from datetime import datetime
from pathlib import Path

TOOLS = Path(__file__).resolve().parent
OUT = TOOLS / "tv.m3u"
REPORT = TOOLS / "logs" / "playlist-report.txt"
TV_PENDING = TOOLS / "logs" / "tv-resync-pending"  # last resync did not reach the TV: retry next run
LIST_URL = os.environ.get("MEDIA_LIST_URL", "http://127.0.0.1:8097")   # how this script reads
BASE_URL = os.environ.get("MEDIA_BASE_URL", "http://127.0.0.1:8097")  # what the TV is given (install.sh sets it)
GROUP = "Local"
VIDEO_EXT = {".mp4", ".m4v", ".mov", ".mkv", ".avi", ".ts", ".m2ts", ".webm"}
IMAGE_EXT = {".jpg", ".jpeg", ".png", ".webp"}
# A folder-wide cover, used for every video in that folder that has no image of its own.
FOLDER_COVERS = ("poster", "cover", "folder")
SKIP_DIRS = {"Media.localized", "TV Library.tvlibrary"}
EPISODE = re.compile(r"\bS(\d{1,2})\s*E(\d{1,3})\b", re.I)


def get(url: str, rng: "str | None" = None) -> bytes:
    headers = {"Accept": "application/json"}
    if rng:
        headers["Range"] = f"bytes={rng}"
    # Caddy may still be starting (both agents load together); retry briefly before giving up.
    import time
    for attempt in range(6):
        try:
            with urllib.request.urlopen(urllib.request.Request(url, headers=headers), timeout=30) as resp:
                return resp.read()
        except urllib.error.URLError:
            if attempt == 5:
                raise
            time.sleep(2)


def videos(rel: str = "", images: "dict | None" = None):
    """Yield (relative path, size) for every video, walking the Caddy listing recursively. Images seen
    on the way are recorded in `images` as {(folder, lower-case stem): relative path}."""
    listing = json.loads(get(f"{LIST_URL}/{urllib.parse.quote(rel)}"))
    for entry in sorted(listing, key=lambda e: e["name"].lower()):
        name = entry["name"].rstrip("/")
        if name.startswith(".") or name in SKIP_DIRS:
            continue
        path = f"{rel}{name}"
        suffix = Path(name).suffix.lower()
        if entry["is_dir"]:
            yield from videos(path + "/", images)
        elif suffix in VIDEO_EXT:
            yield path, entry["size"]
        elif suffix in IMAGE_EXT and images is not None:
            images[(rel, Path(name).stem.lower())] = path


def cover_of(rel: str, images: dict) -> "str | None":
    """The cover for a video: an image with the same name ("Film.jpg" beside "Film.mp4"), else the
    folder's poster/cover/folder image. Images are listed during the walk, so call this after it."""
    folder = str(Path(rel).parent) + "/" if Path(rel).parent.name else ""
    for stem in (Path(rel).stem.lower(), *FOLDER_COVERS):
        if (folder, stem) in images:
            return images[(folder, stem)]
    return None


def slow_start_reason(rel: str, size: int) -> "str | None":
    """Why an MP4/MOV opens slowly over the network, or None. Players stall (the TV app's 10 s open
    watchdog fires) when the moov atom sits after the media, or when the media is split into many
    top-level mdat boxes the demuxer must walk one network seek at a time. Both are fixed losslessly
    by fix_video.sh (ffmpeg -c copy -movflags +faststart)."""
    if Path(rel).suffix.lower() not in {".mp4", ".m4v", ".mov"}:
        return None
    url = f"{LIST_URL}/{urllib.parse.quote(rel)}"
    pos, mdats, seen_moov = 0, 0, False
    while pos + 8 <= size and mdats < MAX_MDAT_BOXES:
        head = get(url, f"{pos}-{pos + 15}")
        box, kind = struct.unpack(">I4s", head[:8])
        if box == 1:
            box = struct.unpack(">Q", head[8:16])[0]
        if kind == b"moov":
            seen_moov = True
        elif kind == b"mdat":
            if not seen_moov:
                return "moov at end"
            mdats += 1
        if box < 8:
            break
        pos += box
    return f"media split into {mdats}+ mdat boxes" if mdats >= MAX_MDAT_BOXES else None


MAX_MDAT_BOXES = 8


TV_ADB = os.environ.get("TV_ADB_SERIAL", "")  # install.sh sets it
ADB = "/opt/homebrew/bin/adb"
ADMIN_DIR = "/sdcard/Android/data/tv.own.owntv/files/admin"


def notify_tv() -> str:
    """Ask the TV app to resync the Local playlist (its admin receiver; adb shell only)."""
    import subprocess
    import tempfile
    def adb(*args):
        return subprocess.run([ADB, "-s", TV_ADB, *args], capture_output=True, text=True, timeout=30)
    try:
        subprocess.run([ADB, "connect", TV_ADB], capture_output=True, text=True, timeout=15)
        with tempfile.NamedTemporaryFile("w", suffix=".json", delete=False) as f:
            json.dump({"resyncSourceUrlContains": ":8097/tv.m3u"}, f)
        if adb("push", f.name, f"{ADMIN_DIR}/command.json").returncode != 0:
            return "push failed (TV off or adb not authorised)"
        os.unlink(f.name)
        r = adb("shell", "am", "broadcast", "-n", "tv.own.owntv/.admin.AdminReceiver", "-a", "tv.own.owntv.ADMIN")
        return "resync requested" if r.returncode == 0 else f"broadcast failed: {r.stderr.strip()[:80]}"
    except Exception as e:  # the playlist is still written; the TV refreshes on its next start
        return f"not reached: {e}"


def base_url_warning() -> "str | None":
    """The TV reaches this Mac only at BASE_URL's address; say so when the Mac no longer has it
    (a rotating private Wi-Fi address makes the router hand out a new IP)."""
    import subprocess
    host = urllib.parse.urlparse(BASE_URL).hostname
    out = subprocess.run(["/sbin/ifconfig"], capture_output=True, text=True).stdout
    mine = set(re.findall(r"\binet (\d+\.\d+\.\d+\.\d+)", out))
    if host in mine:
        return None
    lan = sorted(ip for ip in mine if ip.startswith("192.168."))
    return (f"Mac IP is {', '.join(lan) or 'unknown'}, but the TV is given {host}: the TV cannot reach it. "
            "Turn off Private Wi-Fi address for this network (System Settings > Wi-Fi > Details).")


def notify(title: str, message: str) -> None:
    import subprocess
    quote = lambda t: '"' + t.replace("\\", "\\\\").replace('"', '\\"') + '"'
    subprocess.run(["osascript", "-e", f"display notification {quote(message)} with title {quote(title)}"], check=False)


COVERS = TOOLS / "covers"  # served by Caddy at /covers/
FFMPEG = "/opt/homebrew/bin/ffmpeg"
FFPROBE = "/opt/homebrew/bin/ffprobe"


def frame_cover(rel: str) -> "str | None":
    """A still from the video (a fifth of the way in) for a video with no cover image, made once and
    kept in covers/. Returns its URL path, or None when ffmpeg cannot read the file."""
    import hashlib
    import subprocess
    name = hashlib.sha1(rel.encode()).hexdigest()[:16] + ".jpg"
    out = COVERS / name
    if not out.exists():
        COVERS.mkdir(exist_ok=True)
        url = f"{LIST_URL}/{urllib.parse.quote(rel)}"
        try:
            probe = subprocess.run([FFPROBE, "-v", "error", "-show_entries", "format=duration", "-of", "csv=p=0", url],
                                   capture_output=True, text=True, timeout=60)
            at = float(probe.stdout.strip() or 0) * 0.2
            tmp = out.with_suffix(".tmp.jpg")
            subprocess.run([FFMPEG, "-v", "error", "-y", "-ss", f"{at:.0f}", "-i", url, "-frames:v", "1",
                            "-vf", "scale=-2:720", "-q:v", "3", str(tmp)], capture_output=True, timeout=120)
            if not tmp.exists() or tmp.stat().st_size == 0:
                return None
            tmp.replace(out)
        except Exception:
            return None
    return f"covers/{name}"


def title_of(rel: str) -> str:
    return re.sub(r"[._]+", " ", Path(rel).stem).strip()


def attr(value: str) -> str:
    return value.replace('"', "'")


def main():
    lines = ["#EXTM3U"]
    slow = []
    count = 0
    images: dict = {}
    found = list(videos(images=images))  # walk first: a cover may sort after its video
    for rel, size in found:
        title = title_of(rel)
        kind = "series" if EPISODE.search(title) else "movie"
        parent = Path(rel).parent.name
        group = GROUP if not parent else f"{GROUP} · {parent}"
        cover = cover_of(rel, images)
        cover_url = f"{BASE_URL}/{urllib.parse.quote(cover)}" if cover else None
        if not cover_url:
            still = frame_cover(rel)
            cover_url = f"{BASE_URL}/{still}" if still else None
        logo = f' tvg-logo="{cover_url}"' if cover_url else ""
        lines.append(f'#EXTINF:-1 tvg-type="{kind}" tvg-name="{attr(title)}"{logo} group-title="{attr(group)}",{title}')
        lines.append(f"{BASE_URL}/{urllib.parse.quote(rel)}")
        count += 1
        reason = slow_start_reason(rel, size)
        if reason:
            slow.append(f"{rel}  ({reason})")

    text = "\n".join(lines) + "\n"
    changed = not OUT.exists() or OUT.read_text(encoding="utf-8") != text
    tmp = OUT.with_suffix(".m3u.tmp")
    tmp.write_text(text, encoding="utf-8")
    tmp.replace(OUT)  # atomic: the server never serves a half-written playlist
    if changed or TV_PENDING.exists():
        tv_status = notify_tv()
        if tv_status == "resync requested":
            TV_PENDING.unlink(missing_ok=True)
        else:
            TV_PENDING.parent.mkdir(exist_ok=True)
            TV_PENDING.write_text(tv_status + "\n", encoding="utf-8")
    else:
        tv_status = "unchanged"
    ip_warning = base_url_warning()

    REPORT.parent.mkdir(exist_ok=True)
    report = [f"{datetime.now():%Y-%m-%d %H:%M:%S}  {count} videos -> {OUT.name}  (TV: {tv_status})"]
    if ip_warning:
        report.append(ip_warning)
    if slow:
        report.append("Slow to start on the TV; fix each with: ~/Documents/GitHub/Projeler/mac-tv-media/fix_video.sh \"FILE\"")
        report += [f"  {r}" for r in slow]
    previous = REPORT.read_text(encoding="utf-8") if REPORT.exists() else ""
    REPORT.write_text("\n".join(report) + "\n", encoding="utf-8")
    if ip_warning and ip_warning not in previous:
        notify("TV: Mac IP değişti", ip_warning)
    fresh = [r for r in slow if r not in previous]
    if fresh:
        notify("TV: video düzeltme gerekiyor", f"{len(fresh)} video TV'de takılabilir: {fresh[0][:60]}. Rapor: playlist-report.txt")
    print("\n".join(report))


if __name__ == "__main__":
    sys.exit(main())
