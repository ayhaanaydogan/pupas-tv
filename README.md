# TV

Customised build of the [OwnTV](https://github.com/ahXN00/OwnTV) Android TV app, with the source it is built from.

| Folder | What | Based on |
|---|---|---|
| `TV` | The app | `ahXN00/OwnTV` commit `931780b` (2026-10-04, v5.1.0) |
| `TV-Core` | Core library the app compiles against | `OwnTV_Core` commit `e214f28d` (core-1.0.64) |
| `mac-tv-media` | Serves a Mac folder to the TV over HTTP | |

This is a modified version: the source was changed between 2026-10 and 2026-12-27.
It is the source of release `v5.1.0-tv7`.

## Download

Signed APK and the LAN media server scripts (`mac-tv-media.zip`): [Releases](../../releases/latest).
It cannot be installed over the official OwnTV, because the signature differs.

## Build

Needs JDK 21 and the Android SDK. From `TV`:

    ./gradlew -Powntv.corePath="$PWD/../TV-Core" :app:assembleStandardRelease

The releases contain no TMDB key. To build one in, set `OWNTV_TMDB_KEY` to your own TMDB v3 key (32 hex characters); anyone who has the APK can extract it, so do not share that APK.

`TV/build-tv.sh` is the original build script; its paths and signing key belong to the maintainer's machine.

## License

GPL-3.0, same as OwnTV. See `LICENSE`.
