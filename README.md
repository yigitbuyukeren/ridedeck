![RideDeck · A winding road at dusk](https://raw.githubusercontent.com/yigitbuyukeren/yigitbuyukeren/f491e9c452f4cb57c9d64816d7b3a103a3c1ad79/assets/ridedeck.webp)

<p align="center">
  <strong>English</strong> · <a href="README.tr.md" lang="tr">Türkçe</a> &nbsp; / &nbsp;
  <a href="https://github.com/yigitbuyukeren/ridedeck/releases/latest"><strong>Get the APK</strong></a> ·
  <a href="docs/ARCHITECTURE.md">Architecture</a> · <a href="CONTRIBUTING.md">Contribute</a>
</p>

**RideDeck is a driving dashboard for Android.** See your next turn, GPS speed and music controls on one landscape screen. Mount your phone or tablet, pick a destination and follow voice directions in English or Turkish.

RideDeck also runs on compatible standalone Android head units. It uses a single car routing profile and has no CarPlay or Android Auto integration. No account, ads or analytics.

## Start your first trip

1. **Install the app.** Open [GitHub Releases](https://github.com/yigitbuyukeren/ridedeck/releases/latest) on an Android 8.0+ ARM device and download the signed APK. The [0.8.0 release notes](https://github.com/yigitbuyukeren/ridedeck/releases/tag/v0.8.0) include its SHA-256 checksum and upgrade instructions.
2. **Set up while parked.** Mount the device securely in landscape. Allow precise location for GPS speed and navigation. Open **Ready to drive?** to check GPS, network, map, audio and permissions.
3. **Choose a destination.** Search for a place or tap a saved favourite. You can avoid tolls or motorways. RideDeck remembers those choices.

## How much time would a fuel stop add?

While stopped with a route active, select a station along the way and tap **Calculate detour**. Compare the estimated extra minutes and distance before changing your route. Add the station as a stop, then tap **Continue** when you arrive to resume the trip.

| On the road | What the dashboard does |
| --- | --- |
| A turn is coming up | Shows the next manoeuvre and ETA on the mini map. Spoken directions take priority over message readouts. |
| You miss a turn | Requests a new route online. If the request fails, the previous route stays visible. |
| Conditions change | Switches between day and night themes. Locks settings, typed search and the dial pad while moving. |
| You park | **Trip history** separates moving time from total time. The recorded track leaves gaps where GPS was lost. |

## Permissions and privacy

Start with location. Grant notification access if you want media controls or message readouts. Contacts and calling features need their own permissions, and some require RideDeck to be the default phone app.

Trip history and saved places stay on the device. Map tiles, search terms, route points and location-based queries go to third-party services, which can see your IP address. On request, RideDeck checks the citywide Istanbul traffic index with İBB. This sends no coordinates. İBB can see your IP address. RideDeck uses MapLibre, OpenStreetMap data, OpenFreeMap, Nominatim and Valhalla. See [data sources and licences](NOTICE).

**Offline limits.** You can view a recorded GPS track even if the map fails to load. Routing and rerouting require internet access. Previously downloaded areas are kept, but new map downloads are paused.

> [!WARNING]
> **SOS is experimental and off by default.** After a possible crash and a cancellable countdown, RideDeck can try to text up to three chosen contacts, including your location if available. It needs SMS permission and a working SIM. Detection and delivery are unverified in real driving. Never rely on SOS in place of emergency services.

## In development

The redesigned dashboard and these features are in the source tree ahead of the next release. The [0.8.0 APK](https://github.com/yigitbuyukeren/ridedeck/releases/tag/v0.8.0) predates them.

- During guidance, the map expands to show the next turn and arrival details. To change destinations, stop, long-press the map and confirm your choice.
- The dashboard distinguishes GPS tracking from trip recording. Trip history explains why a short drive was discarded.
- Save or forget one location manually in **Settings → General → Parking spot**. Choosing **Route to car** sends that location to the routing service.

## Build from source

Use JDK 17 and Android SDK Platform 37.2 as specified in the [app build file](app/build.gradle.kts). Configure the SDK in Android Studio or set `ANDROID_HOME`. The repository includes the Gradle wrapper. No map API key is needed.

```sh
git clone https://github.com/yigitbuyukeren/ridedeck.git
cd ridedeck
./gradlew testDebugUnitTest lintDebug assembleDebug
```

On Windows, use `.\gradlew.bat`. The debug APK is at `app/build/outputs/apk/debug/app-debug.apk`. Debug builds also support x86_64 emulators. Release APKs support ARM64 and ARMv7.

## Project guide

- [Feature reference](docs/FEATURES-REFERENCE.md) · [Development status](docs/STATUS.md) · [Release readiness](docs/RELEASE_READINESS.md)
- [Get help](SUPPORT.md) · [Translate RideDeck](docs/TRANSLATING.md) · [Report a security issue privately](SECURITY.md)

[Apache License 2.0](LICENSE) · Map data © [OpenStreetMap contributors](https://www.openstreetmap.org/copyright)
