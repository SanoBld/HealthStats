# HealthStats

Native Android app (Kotlin, Jetpack Compose, Material 3) that reads Health Connect:
all workouts, GPS maps, heart rate, steps, sleep and body metrics.

- minSdk 26, targetSdk 35, compileSdk 36
- Build: every push to `main` and every pull request runs **Build APK**; the APKs are in "Artifacts"
- Local build: `gradle assembleDebug` (Gradle 9.8.2, JDK 17, AGP 9.5.1, Kotlin 2.4.21) or open in Android Studio
- Release: write the `## v2.0.0` section of `CHANGELOG.md`, then run **Release HealthStats** in the Actions tab (or push the tag `v2.0.0`). The app offers the update by itself.
- Signature: `app/debug.keystore` is committed on purpose, so each build installs over the last one

## Structure
- `data/health` : Health Connect (manager, repository, duplicate merger)
- `data/local` : settings (DataStore) and cache (JSON file)
- `data/remote` : Intervals.icu client
- `ui` : theme, components, screens, navigation

## License
HealthStats is released under the **GNU GPL v3.0** (see `LICENSE`).
Some UI ideas and code come from [Metrolist](https://github.com/MetrolistGroup/Metrolist) (GPL-3.0), which is why this project uses the same license.
