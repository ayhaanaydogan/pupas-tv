# mac-tv-media

Serves `~/Movies/TV` from this Mac to the living-room TV over HTTP, replacing the old FTP server.

## Why HTTP instead of FTP

VLC over FTP opens a new data connection for every seek (`REST` + `RETR` + `ABOR`). Opening one
MP4 cost ~500 of those (about a minute). HTTP byte ranges reuse one keep-alive connection: the same
2.4 GB file reaches "Buffering 100%" 44 ms after the request, and seeks are single range requests.

## Install

Needs Homebrew and `brew install caddy ffmpeg android-platform-tools`. Put the videos in `~/Movies/TV`, then:

```bash
./install.sh TV_IP
```

It prints the playlist address to add in the TV app.

## Pieces

- `Caddyfile`: Caddy on port 8097, read-only, `file_server` with byte ranges. Only the TV
  and this Mac may connect; system folders and dotfiles return 404.
- `make_playlist.py`: writes `tv.m3u` (every video tagged `tvg-type="movie"`, or `"series"` when
  the name has `S01E05`), group `Mac`. Reports MP4s whose moov atom is at the end (slow to start);
  fix those with `ffmpeg -i IN -c copy -movflags +faststart OUT`.
- `install.sh`: copies both to `~/Library/Application Support/mac-tv-media` (background
  agents cannot read `~/Documents`) and loads two LaunchAgents:
  - `local.mac-tv-caddy`: the server, always on.
  - `local.mac-tv-playlist`: rebuilds the playlist when the folder changes and every 10 min.

Re-run `install.sh` after editing either file.

## Covers

A video's cover (the TV app's poster) is, in order: an image with the same name beside it
(`Film.jpg|png|webp` next to `Film.mp4`), the folder's `poster|cover|folder` image, else a still
taken a fifth of the way into the video (made once with ffmpeg, kept in the runtime `covers/`).
To replace a still, drop a real poster next to the video.

## Videos that hang on "loading" on the TV

Some downloads store the media as thousands of small `mdat` boxes (or put the index, `moov`, at the
end). The TV app's player gives up after 10 s while walking them over Wi-Fi. `make_playlist.py`
flags such files in `logs/playlist-report.txt` and shows a macOS notification. Fix losslessly:

```bash
./fix_video.sh ~/Movies/TV/FILE.mp4
```

The original goes to the Trash as "FILE (orijinal).mp4".

## Adding a subtitle

Downloaded .srt files are often Windows-1254 (broken ç/ş/ğ) and timed for another release. Convert,
retime against the film's speech, then embed as a Turkish track (lossless):

```bash
cd ~/Movies/TV
iconv -f CP1254 -t UTF-8 "DOWNLOADED.srt" > in.srt
python3 PATH_TO/mac-tv-media/sync_subtitle.py "FILM.mp4" in.srt synced.srt
ffmpeg -i "FILM.mp4" -i synced.srt -map 0:v -map 0:a -map 1 -c copy -c:s mov_text \
  -metadata:s:s:0 language=tur -disposition:s:0 default -movflags +faststart "FILM.sub.mp4"
```

`sync_subtitle.py` prints the shift and frame-rate scale it found; check both halves agree if in doubt.

## Auto refresh on the TV

When the playlist changes, `make_playlist.py` sends the TV app an adb admin command
(`resyncSourceUrlContains`), so the Local section updates within seconds. The Mac needs adb access
to the TV (`TV_IP:5555`); if the TV is off, the app refreshes on its next start.

## URLs

- Playlist: `http://MAC_IP:8097/tv.m3u`
- Folder listing: `http://MAC_IP:8097/`

## Notes

- Give the Mac and the TV DHCP reservations in the router. If either
  address changes, run `install.sh` again with the new ones.
- The Mac must be awake for the TV to play. Logs: runtime folder `logs/`.
