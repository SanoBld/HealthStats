# Changelog

<!--
  HOW TO USE THIS FILE

  Before publishing a version (pushing a tag, or running "Release HealthStats"),
  add a section at the TOP of this file. The heading must match the tag exactly:
    - stable release -> ## v2.1.0
    - beta release   -> ## v2.1.0-beta

  The release workflow takes the text under that heading and puts it in the
  GitHub release notes, which the app shows in Settings > Updates.
-->

## v2.0.0

### Highlights
- New design, the same as LastStats: colour styles, font, page bars, settings, six bottom bar styles, side rail in landscape.
- Every Health Connect data type: a Browse page by category, a page per measure, pinned measures, activity rings, trends.
- Route map on OpenStreetMap, share pictures for stories and posts, day summary, GPX export.
- Updates from inside the app, with the version history.

### Improvements
- Home screen widget, background refresh, step goal notification, launcher shortcuts.

### Fixes
- A failed read no longer erases saved days.
- Newly allowed data gets its full history, and late watch data is picked up.
- Two activities of one app are no longer merged.

## v1.7.1
- App icon missing from the app drawer: the launcher entry is now a dedicated activity-alias (`.LauncherEntry`) and the icons are PNG (adaptive layers + legacy icons for every density) instead of vectors.

## v1.7.0
- Charts rebuilt: smooth curves (spikes removed), touch shows a value bubble, grid and value axis; the value never squeezes the title (it sits under it); every draw is protected against bad data.
- New detail page for steps, sleep (stages, bedtime/wake time), resting heart rate, HRV, weight, oxygen and VO2 max: open it with the arrow on a Home card. Custom date range everywhere (period buttons + date range picker).
- Option "Charts use the app colors": sleep stages, zones and curves take the app accent and only the shades differ.
- Workout detail: the map is pinned at the top (one map for the whole screen, it follows the chart cursor) instead of living inside the scrolling list.
- Settings redone as grouped connected lists with icons, subtitles, chart options and default period.

## v1.6.1
- Fix: crash a few seconds after opening a workout with a map (missing ACCESS_NETWORK_STATE permission used by the map tile loader; safer map code).
- Settings > About shows the last crash (copy / delete) to help find bugs.
- License: GPL-3.0.

## v1.6.0
- Settings: new Colors section (wallpaper colors or your own accent: 15 swatches, hex field, 8 palette styles, 3 contrast levels), built with material-kolor.
- Tap the loader (big or in the top bar) to open the Synchronization page: steps, counts, mode (full / new data only), journal and a Stop button.

## v1.5.3
- Toolchain for Material3 1.5.0 / Compose 1.12: AGP 9.5.1 (Kotlin built in), Gradle 9.8.2, Kotlin 2.4.21, compileSdk 37.1. targetSdk stays 35.

## v1.5.2
- Fix build: Material3 1.5.0 (first stable release with the public Expressive APIs) and Compose 1.12.1 pinned explicitly (no BOM).
- Own bold text styles instead of the Emphasized ones; shape conversion called from composition; top bar without scroll behavior.

## v1.5.1
- Fix build: Material3 pinned to 1.4.0 (the Compose BOM brought 1.3.x, without the Expressive APIs).
- Metrolist-inspired style: colors glide between themes (expressive motion), pure black (AMOLED) option, haptic feedback on switches, tabs, cards and buttons, switch with check/cross thumb, emphasized typography, 16-32 dp shapes, connected list items (20/4 dp, 3 dp gap).

## v1.5.0
- Official Material 3 Expressive APIs (Compose Material3 1.4.0, Kotlin 2.2.20): wavy circular loader around the morphing-shapes loader, connected toggle buttons, wavy linear progress, MaterialShapes for sport icons, expressive motion scheme.
- Classic Material You navigation bar again (replaces the floating bar); tabs slide in the direction of the tab.
- Incremental sync: full import once (and every 14 days), then only what is new since the last sync, merged into the saved data. "Full resync" button in Settings.
- Launcher icon rebuilt (filled vector, color background) and set on the activity.

## v1.4.0
- Material 3 Expressive look: floating pill navigation bar (the selected tab opens with its name), connected button groups (selected segment becomes a pill), big pill buttons, wavy progress, tonal colored cards on Home (steps, week, sleep, heart).

## v1.3.0
- One loading logo per page (spinning cookie with a progress ring and the percentage). Big in the page when it has nothing to show, small in the top bar otherwise.
- Sync reports its real progress (workouts, daily totals, sleep/heart/body, workout stats).
- Home redone with charts: steps (7 days), week, sleep (stages + 7 nights), heart (resting trend, today min/avg/max, HRV), body (weight, VO2 max, SpO2).
- New compact top bar on every page (was too tall); all pages share the same layout.
- Health Connect now also reads sleep stages, resting heart rate history, weight history, HRV, oxygen saturation, VO2 max and daily heart rate.
- Settings: access check that lists every data type, allowed or not, and how much was found.

## v1.2.0
- Workout detail: explained charts (tap the "i"): heart rate linked to the map, zones, distribution, effort score, intensity, heart drift, speed, elevation profile and climb, power, km splits.
- New sport page (from Activities or Charts): trend per metric, totals, heart rate spread, records, recent sessions.
- Charts: heart rate trend, short explanation under each chart.
- Tablets and unfolded phones: side navigation rail, content centered (max 720 dp), 4 tiles per row.
- Charts only react to horizontal drags, so the page scrolls normally; keyboard no longer hides fields.
- New permissions: speed and power (tap "Allow access" in Settings once).

## v1.1.0
- Material 3 Expressive look: cookie-shaped sport icons, bigger rounded shapes, connected list groups, collapsing large top bars.
- New transitions (scale + fade for tabs, shared-axis style for details), bouncy press effect, staggered entrance.
- Activities: sport summary cards (count + total time) that filter the list.
- Charts: breakdown by sport and records.
- Workout detail: kilometer splits, spinning sport icon.
- Home: week totals and day streak.

## v1.0.0
- New native Kotlin app (Jetpack Compose, Material 3).
- Health Connect: workouts, GPS routes, heart rate, steps, sleep, weight.
- Duplicates from several apps are merged into one activity.
- Intervals.icu as a backup source for GPS routes.
- English and French.
