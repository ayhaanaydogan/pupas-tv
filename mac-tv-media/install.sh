#!/bin/zsh
# Install the runtime copy and (re)load the LaunchAgents.
# Usage: ./install.sh TV_IP [MAC_IP]   (MAC_IP defaults to this Mac's current address)
# Background agents cannot read ~/Documents (macOS privacy protection), so the sources stay here in
# git and the running copy lives in ~/Library/Application Support/mac-tv-media.
set -euo pipefail
SRC=${0:A:h}
RUN="$HOME/Library/Application Support/mac-tv-media"
LA="$HOME/Library/LaunchAgents"
UID_=$(id -u)
TV_IP=${1:?usage: ./install.sh TV_IP [MAC_IP]}
MAC_IP=${2:-$(ipconfig getifaddr en0 || ipconfig getifaddr en1)}
for ip in "$TV_IP" "$MAC_IP"; do
  [[ "$ip" =~ '^[0-9]{1,3}(\.[0-9]{1,3}){3}$' ]] || { echo "Not an IPv4 address: $ip"; exit 1; }
done

mkdir -p "$RUN/logs"
cp "$SRC/Caddyfile" "$SRC/make_playlist.py" "$RUN/"

write_plist() {  # label, program-args xml, extra xml
  cat > "$LA/$1.plist" <<EOF
<?xml version="1.0" encoding="UTF-8"?>
<!DOCTYPE plist PUBLIC "-//Apple//DTD PLIST 1.0//EN" "http://www.apple.com/DTDs/PropertyList-1.0.dtd">
<plist version="1.0"><dict>
  <key>Label</key><string>$1</string>
  <key>ProgramArguments</key><array>$2</array>
  $3
  <key>StandardOutPath</key><string>$RUN/logs/$1.log</string>
  <key>StandardErrorPath</key><string>$RUN/logs/$1.log</string>
</dict></plist>
EOF
}

write_plist local.mac-tv-caddy \
  "<string>/opt/homebrew/bin/caddy</string><string>run</string><string>--config</string><string>$RUN/Caddyfile</string><string>--adapter</string><string>caddyfile</string>" \
  "<key>EnvironmentVariables</key><dict>
    <key>MEDIA_ROOT</key><string>$HOME/Movies/TV</string>
    <key>MEDIA_TOOLS</key><string>$RUN</string>
    <key>TV_IP</key><string>$TV_IP</string>
    <key>MAC_IP</key><string>$MAC_IP</string>
    <key>XDG_DATA_HOME</key><string>$RUN</string>
  </dict>
  <key>RunAtLoad</key><true/>
  <key>KeepAlive</key><true/>"

write_plist local.mac-tv-playlist \
  "<string>/usr/bin/python3</string><string>-I</string><string>$RUN/make_playlist.py</string>" \
  "<key>EnvironmentVariables</key><dict>
    <key>MEDIA_BASE_URL</key><string>http://$MAC_IP:8097</string>
    <key>TV_ADB_SERIAL</key><string>$TV_IP:5555</string>
  </dict>
  <key>WatchPaths</key><array><string>$HOME/Movies/TV</string></array>
  <key>StartInterval</key><integer>600</integer>
  <key>RunAtLoad</key><true/>"

for label in local.mac-tv-caddy local.mac-tv-playlist; do
  launchctl bootout "gui/$UID_/$label" 2>/dev/null || true
  # bootout returns before the job is gone; bootstrapping too early fails with error 5.
  for i in {1..20}; do launchctl print "gui/$UID_/$label" >/dev/null 2>&1 || break; sleep 0.5; done
  plutil -lint -s "$LA/$label.plist"
  for i in {1..5}; do launchctl bootstrap "gui/$UID_" "$LA/$label.plist" 2>/dev/null && break; sleep 2; done
  launchctl print "gui/$UID_/$label" >/dev/null 2>&1 || { echo "FAILED to load $label"; exit 1; }
done
echo "Installed to $RUN"
echo "Playlist for the TV: http://$MAC_IP:8097/tv.m3u"
