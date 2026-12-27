#!/bin/zsh
# fix_video.sh "FILE" [...] — repackage a video so the TV opens it quickly. Lossless (-c copy): the
# picture and sound are not re-encoded; only the MP4 boxes are rewritten into one mdat with the
# index (moov) first. The original goes to the Trash, so it can be put back.
set -euo pipefail
for src in "$@"; do
  dir=${src:A:h}; base=${src:t}; tmp="$dir/.${base:r}.fixing.mp4"
  ffmpeg -v error -i "$src" -map 0 -c copy -movflags +faststart -y "$tmp"
  a=$(ffprobe -v error -show_entries format=duration -of csv=p=0 "$src")
  b=$(ffprobe -v error -show_entries format=duration -of csv=p=0 "$tmp")
  if [ "$a" != "$b" ]; then rm -f "$tmp"; echo "ABORT $base: duration changed ($a -> $b)"; exit 1; fi
  mv "$src" "$HOME/.Trash/${base:r} (orijinal).${base:e}"
  mv "$tmp" "$dir/${base:r}.mp4"
  echo "fixed: $base"
done
