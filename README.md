# Clip Alarm

An Android alarm clock that wakes you with a YouTube video, starting quietly
and rising gradually. With YouTube Premium the video plays without ads.

- Design: [docs/DESIGN.md](docs/DESIGN.md)
- Changes and published APKs: [CHANGELOG.md](CHANGELOG.md)
- Version: [version.properties](version.properties), the only place it is set

## Build

Framework APIs only, no libraries. On this machine (WSL):

```sh
. /home/nuc/android-build/env.sh
./gradlew --no-daemon --console=plain :app:testDebugUnitTest :app:lintDebug :app:assembleDebug
```

To publish an APK: raise `versionCode` and `versionName` in
`version.properties`, move the *Unreleased* notes in `CHANGELOG.md` under the
new release, then run `./gradlew --no-daemon publishRelease`. It files
`releases/clip-alarm-NNN-vX.Y.apk`, refuses an index already used, and prints
the SHA-256 for the changelog. APKs are not committed.
