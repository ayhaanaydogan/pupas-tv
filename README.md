# pupas-tv

Customised build of the [OwnTV](https://github.com/ahXN00/OwnTV) Android TV app, with the source it is built from.

| Folder | What | Based on |
|---|---|---|
| `TV` | The app | `ahXN00/OwnTV` commit `931780b` (2026-10-04, v5.1.0) |
| `TV-Core` | Core library the app compiles against | `OwnTV_Core` commit `e214f28d` (core-1.0.64) |

This is a modified version: the source was changed by Pupas Teknoloji between 2026-10 and 2026-11-30.
It is the source of release `v5.1.0-tv2`; only a host name in one comment and one test was replaced with an example.

## Download

Signed APK and the LAN media server scripts (`mac-tv-media.zip`): [Releases](https://github.com/ayhaanaydogan/pupas-tv/releases).
It cannot be installed over the official OwnTV, because the signature differs.

## Build

Needs JDK 21 and the Android SDK. From `TV`:

    ./gradlew -Powntv.corePath="$PWD/../TV-Core" :app:assembleStandardRelease

`TV/build-tv.sh` is the original build script; its paths and signing key belong to the maintainer's Mac.

## License

GPL-3.0, same as OwnTV. See `LICENSE`.
