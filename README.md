# Maverick

Makes short films with a phone on a DJI Osmo Mobile 3. Pick a preset, film one shot after the other, and the gimbal does the
camera moves. The app cuts the shots to the beat and adds music. For Android, in Material You, written in Kotlin with Jetpack
Compose and Material 3 Expressive. No DJI app, account, ads or tracking.

<p align="center">
  <img src="docs/films.jpg" width="24%" alt="The presets, each playing its own camera moves">
  <img src="docs/preset.jpg" width="24%" alt="A preset with its shots">
  <img src="docs/gimbal.jpg" width="24%" alt="The gimbal page">
</p>
<p align="center"><img src="docs/shoot.jpg" width="72%" alt="The camera, with what to film next"></p>

Android 8.0 or later. Get the APK from the [releases](https://github.com/L0GIC0L/Maverick/releases).

> **Not yet tried on a gimbal by this project.** See [what is known and what is not](#what-is-known-and-what-is-not).

## A film

1. **Preset.** Twelve of them, with 4 to 8 shots and 15 to 25 seconds long. Each card plays the moves of its preset. You can also change a copy of one, or put your own together.
2. **Shoot.** The app says what to film and what to frame. After the countdown the gimbal goes to where the shot has to begin, records, turns, and returns to what you framed. Keep the take or do it again.
3. **Make the film.** Shots are cut, colored and joined, with a title if you gave one. It goes to Movies/Maverick, or you share it.

A clip that is already on the phone can stand in for any shot, and colors, music and title can still be changed after filming. What
comes next is in the [roadmap](ROADMAP.md).

Without a gimbal, arrows show which way to turn the phone by hand.

## How the transitions work

A shot leaves while the gimbal whips at 100° per second, and the next one comes in at the same speed in the same direction. The
cut falls into the middle of that blur. The turn starts 0.6 s before each cut, and `Motion.kt` works out how far back the gimbal
has to go for it. The gimbal follows commands a little late, so the app measures by how much with the phone's gyroscope and sends
them that much earlier.

The music is computed on the phone (`Tune.kt`), so it belongs to nobody else and ends with the last picture.

## What is known and what is not

DJI has no SDK for this gimbal. The commands were worked out by others from its Bluetooth traffic.

| | |
| --- | --- |
| Seen on a real Osmo Mobile 3 by the author of [rea-osmo-mobile-3](https://github.com/akshatnerella/rea-osmo-mobile-3) | Connecting, turning by speed and by angle, portrait and landscape, position, battery, standby |
| Checked here by tests | The packets, the timing of every shot of every preset against a simulated gimbal |
| Open until somebody tries it | Whether a real gimbal keeps up with 100° per second, how late it follows, whether its follow mode pulls against a turn, and whether every firmware answers |

**Check the gimbal** on the Gimbal page answers most of that in ten seconds. It turns the gimbal a little, measures what the phone
felt, and corrects direction and delay.

- DJI made it for phones of 200 ± 30 g. With 331 g on it, that author saw the motors give up.
- Only one app can hold the gimbal. Close DJI Mimo first.
- A new gimbal has to be activated once in DJI Mimo.

## Build

JDK 21 and the Android SDK.

```sh
./gradlew testDebugUnitTest
./gradlew assembleRelease -PdebugSigned
```

## Releasing

Raise `versionName` and `versionCode` in `app/build.gradle.kts`, say what is new in `fastlane/metadata/android/en-US/changelogs/<versionCode>.txt`,
and merge to main. GitHub Actions then tests, builds, signs and publishes the version. It needs the signing key as the secret `RELEASE_KEY`.

## License

GPL 3. The files in `com/akshatnerella/osmo` are from rea-osmo-mobile-3 at `d39abfc`, under the MIT license that lies beside them;
that project learned from [om-research](https://github.com/alkersan/om-research). Not affiliated with DJI.
