# zero2

An Android TV launcher written in Kotlin + Compose. A single horizontal row of apps, focus always centered, and a background colour band derived from what you have installed.

[中文](README.md) | **English**

![Android 6.0+](https://img.shields.io/badge/Android-6.0%2B-3DDC84?logo=android&logoColor=white)
![Kotlin 2.1](https://img.shields.io/badge/Kotlin-2.1-7F52FF?logo=kotlin&logoColor=white)
![Compose BOM 2024.12](https://img.shields.io/badge/Compose-BOM%202024.12-4285F4)
![minSdk 23](https://img.shields.io/badge/minSdk-23-lightgrey)

Built to replace the stock launcher on a TV box. Install it, set it as the default Home, then move with the D-pad and press Enter to launch. Latest build: [Releases](https://github.com/tt22yui/zero2/releases).

---

## Features

- **Single row layout**: apps in one horizontal row. The focused tile scales to 1.14× over an 8% white rounded plate; the rest dim to 0.74. Focus stays pinned at the centre of the screen while the row scrolls underneath; when the apps do not fill the screen, the whole row is centred and does not scroll.
- **Background as a pure function**: the colour band depends only on the *set* of icon accent colours of installed apps. Usage, ordering and focus never affect it — reorder the list and the background stays pixel-identical.
- **Real app list**: resolved through `PackageManager`, icons decoded to bitmaps, accent colours sampled on an IO thread. Nothing is hardcoded.
- **Frecency ordering**: frequently used apps move forward with a 14-day half-life, ties broken by pinyin then package name. Reordering happens only when you return to the launcher — the row never shifts while you are opening an app. Counts and last-used times live in `SharedPreferences` (`frecency` key in `zero2_prefs`), so the order does not fall back to pinyin after the process is killed, the device reboots, or the app is reinstalled.
- **On-disk app-list cache**: scan results are written to `filesDir/app_cache/` (index + raw icon pixels), so a cold start paints the populated desktop on its very first frame instead of flashing the loading state. Every return to the launcher still rescans in the background and reuses icons and accents for unchanged packages; `BOOT_COMPLETED` also pre-warms the cache once at boot.
- **Adaptive icon**: three layers (background / foreground / monochrome), a fallback for API 23–25, and a 320×180 TV banner.
- **Screen-relative sizing**: every dimension is derived from `screenWidthDp / 1920`, so a different dpi box does not change how much of the screen the row occupies.
- **Remote and mouse both work**: D-pad to move, Enter to open, hover to focus.
- **Battery only where there is one**: a battery icon and percentage sit in the top-right corner, with a small lightning bolt inside while charging, turning red at ≤15%; shown only when the device really has a battery — a TV box shows nothing and reserves no space.
- **An empty desktop still has a face**: with no launchable apps, the centre shows a "seed" — a 176 dashed box holding four white blocks plus a name placeholder bar, with copy underneath. The empty list is completely still; only the initial "Reading apps" scan animates.
- **Almost no dependencies**: Compose, core-ktx and coroutines. No leanback — focus handling is written by hand.

## Getting started

### Requirements

| Item | Version |
| --- | --- |
| JDK | 17 |
| Android SDK | `platforms/android-36`, build-tools 35 or 36 |
| Gradle | not needed, wrapper 8.11.1 ships with the repo |

Keep the SDK path out of the repo — use an environment variable or `local.properties` (both are gitignored):

```bash
export JAVA_HOME=<JDK 17 dir>
export ANDROID_HOME=<Android SDK dir>
# or: echo "sdk.dir=<Android SDK dir>" > local.properties
```

### Build

```bash
./gradlew :app:assembleDebug --console=plain
# output: app/build/outputs/apk/debug/app-debug.apk
```

The first build downloads the Compose dependencies and will feel slow. `compileSdk = 36` triggers an "untested compileSdk" warning, silenced in `gradle.properties` via `android.suppressUnsupportedCompileSdk=36`.

### Test

```bash
./gradlew :app:testDebugUnitTest
```

Ten unit tests pin down the invariants most likely to break silently:

- `BackdropArtTest` — the stop sequence, the signature and the rendered pixels are a function of the colour multiset only, independent of input order; adding or removing one app must change the signature.
- `TokensTest` — `Tokens.forScreenWidthDp` produces token-for-token the same values as the old hardcoded `1.5` at 1080p @ 240dpi.
- `BatteryTest` — the "device really has a battery" check: a real phone (reporting a plausible battery voltage) passes, a plugged-in box faking `present=true` with a non-zero board temperature is rejected, and a kernel `/sys/class/power_supply` with no battery type hides the indicator; it also covers the charging flag (charging, full, or any power source).
- `EmptyStateTest` — the loading wave and ellipsis phases: peak / fall keyframes land where they should and every phase stays inside its range.
- `AppCacheCodecTest` — the app-cache index codec: field-for-field round trips (including escaped characters), with bad lines and wrong headers (including the old v1 header) skipped.
- `IconSizingTest` — icon decode tiers: picks the smallest sufficient size from 192 / 256 / 384 / 512 based on physical screen width, covering the 1.14× focus scale.
- `VersionLineTest` — the footer copy: the bottom-right version line carries no debug suffix; the bottom-left DEBUG line reads `DEBUG 模式 IP：x.x.x.x`, falls back to `未连接` when offline, and styles its two halves separately.
- `LocalIpTest` — how the DEBUG-line IP is picked: Wi-Fi / Ethernet beat cellular and tunnels, site-local addresses get an extra tier, loopback and link-local are skipped.
- `FrecencyCodecTest` — the frecency record codec: field-for-field round trips, with wrong version headers and bad lines (non-finite scores, negative timestamps, zero launches) skipped.
- `FrecencyTest` — frecency scoring and restore: a first launch scores 1, a second launch one half-life later decays first then adds 1; rebuilding from the callback snapshot keeps launches and ranks; used apps sort before unused ones and ties break by pinyin; dirty initial records are ignored.

### Install

The box needs adb debugging enabled:

```bash
adb install -r app/build/outputs/apk/debug/app-debug.apk

# set as the default home (pick one depending on OS version)
adb shell cmd package set-home-activity com.tiantian.zero2/.MainActivity   # Android 10+
adb shell pm set-home-activity com.tiantian.zero2/.MainActivity            # older
```

You can also open the app on the TV and choose "Always" when prompted.

> Debug and release builds are signed with different keys and **cannot overwrite each other**. Run `adb uninstall com.tiantian.zero2` before switching; both the hidden set and the frecency counts live in app data and go with it too.

## Controls

| Key | Action |
| --- | --- |
| `←` / `→` | Move focus; the row scrolls so the focused tile stays centered; when the apps do not fill the screen the row stays centred and does not scroll |
| `Enter` / `OK` / `DPAD_CENTER` | Short-press to launch the focused app; long-press to open the action menu |
| `MENU` | Open the action menu for the focused app |
| Mouse hover / click | Focus / launch the app |
| Mouse right-click / long-press | Open the action menu |
| Touch swipe left / right | The track follows the finger and snaps to the neighbouring app on release; up to 3 tiles per swipe, less than half a tile does not count |
| Touch tap | Launch the app; with the action menu open, tap a pill to act or tap anywhere else to dismiss |
| Touch long-press on an app | Slight press-in feedback, then opens the action menu |

The action menu is a per-app context menu reachable from the `MENU` key, a long-press of `OK` on the remote, a right-click, or a mouse / touch long-press. It offers hide, uninstall, and a trailing "Show hidden" entry that lists hidden apps for restoring. The order of the tiles is never chosen by hand — it is simply the usage ranking. **It is a band across the top of the screen**, not a dropdown hanging off the pointer: a TV has no mouse, the eye rests on the upper part of the picture, and the remote only has a d-pad — so the actions sit in a row and are picked with left / right, while `↑` / `↓` / `MENU` / back close it; a touch tap outside or on another tile dismisses it too. The band has **no backdrop** — the wallpaper shows through unchanged, and legibility comes from the pills' own faint black fill plus a text shadow on the title. The app row drops its highlight while it is open, so exactly one control is focused at a time. The hidden set is stored in `SharedPreferences` (`zero2_prefs`) and survives a restart; hiding changes the visible set, so a background repaint is expected. Uninstall goes through `ACTION_DELETE` and lets the system show its confirmation — the launcher never silently removes another package.

A battery icon and percentage appear in the top-right corner when the device really has a battery (red at ≤15%); while charging (status charging / full, or any power source plugged in) a small lightning bolt is drawn in the centre of the battery body and the fill drops to 38% opacity so the white bolt stays visible at 100%; a box without one shows nothing and reserves no space. The check does not trust `present` alone: it requires a plausible battery voltage and checks the kernel `/sys/class/power_supply` for a battery type (falling back to the broadcast when the directory is unreadable). Temperature is not evidence — a plugged-in box also reports a non-zero board temperature, so `present=true` with zero voltage is rejected. It is read-only, never takes focus, and hides while the action bar is open.

System settings has no dedicated entry: it is an ordinary tile in the app row (AOSP `com.android.settings` has a launcher activity, so it simply appears in the list). The row is the only focus region — there is no top-right gear and `↑` / `↓` no longer switch focus. The bottom-right corner carries a version line, `零桌面·zero2 by tiantian vX.Y.Z` (identical for release and debug); debug builds add a bottom-left `DEBUG 模式 IP：x.x.x.x` line (Wi-Fi / Ethernet IPv4, refreshed every 3 seconds, reading `未连接` when no address is available); the top-left brand mark and the bottom-left clock/date are gone.

When there is not a single launchable app, the empty state takes over: while the initial scan runs, four white blocks rise and fall in a wave, the name bar pulses and the ellipsis blinks; once the scan finishes empty it settles into a static "seed" (dashed box + four white blocks + name placeholder bar) with copy underneath. **The empty list has no looping animation at all** — a still screen that keeps moving reads as still loading.

The app list is cached on disk (`filesDir/app_cache/`: an `index.txt` index plus `icons/<pkg>.bin` raw ARGB pixels). A cold start synchronously reads the snapshot before `setContent`, so the very first frame is already the populated desktop; the full scan on `onResume` then corrects it, reusing icon and accent whenever `lastUpdateTime` has not changed and the cached icon is sharp enough, rewriting the cache atomically only when something really changed; the index header is now `v2`, so old 192px caches invalidate and rescan automatically. A `BOOT_COMPLETED` receiver pre-warms the cache in the background after boot (`BootReceiver`, `goAsync`), so even after the process was reclaimed the first launch reads a fresh snapshot. Icons are stored as raw pixels rather than PNG: the cold start decodes them synchronously on the main thread, and a dozen PNG decodes cost nearly a second on old hardware, while raw pixels are just one `createBitmap` copy. Icons are decoded at 192 / 256 / 384 / 512 square according to physical screen width (192 at 1080p, 384 at 4K), rendered uniformly through `Drawable.draw` so adaptive icons composite their own layers and low-density bitmaps respect their density; older, smaller cached icons are rewritten on rescan.

The edge fades only appear on the side you can still scroll toward — at the far left, the left scrim disappears instead of leaving a dead black bar.

## Design

Dimensions are defined against a 1920×1080 canvas and converted at runtime with `dpPerDesignPx = screenWidthDp / 1920`. The numbers below are **design pixels**; actual dp = design px × that factor. At 1080p @ 240dpi the factor is 0.667, at 320dpi it is 0.5 — tiles shrink, the proportion of the screen they occupy does not.

| Item | Value |
| --- | --- |
| Cell | 256 × 284 (160 icon centered, name in two lines below) |
| Icon | 160, corner radius 31 |
| Track padding | 120 on each side |
| Focus | scale 1.14 + 8% white rounded plate behind the cell; no rings or glow, label stays regular with the same shadow |
| Unfocused | dimmed to 0.74 |
| Label | 32, max two lines, width 224, ellipsized |
| Edge fade | width 150, `#080A0E` 85% → transparent |
| Action bar | Top band 152 tall with **no backdrop** (the wallpaper shows through); action pills 56 tall, 34 padding each side, 20 between, glass-blue `rgba(14,22,34,.62)` at rest with a 42% white outline, `rgba(18,36,58,.86)` with a cyan outline and glow when focused; title 27 in 72% white with a 70% black text shadow |
| Version line | Bottom right, 20 at 40% white, reading `零桌面·zero2 by tiantian vX.Y.Z` (versionName read at runtime, identical for release and debug), 112 from the right, 62 from the bottom |
| DEBUG line | Debug builds only (`FLAG_DEBUGGABLE`), bottom left, 20: `DEBUG 模式` in cyan `#7FEAFF` and ` IP：x.x.x.x` at 70% white; 112 from the left, 62 from the bottom, mirroring the version line; the IP refreshes every 3 seconds and falls back to `未连接`; the `INTERNET` permission lives in the debug source set only |
| Battery | Top right: 58×30 icon, 3 stroke, 30pt text (tabular figures); `#FF6B6B` at ≤15%, otherwise 74% white; while charging a bolt 0.76 of the icon height sits inside and the fill alpha is ×0.38; takes no space without a battery; 56 from the top, 64 from the right |
| Empty state | Seed box 176, radius 34 (17% white dashed outline, radial fill 5%→1.5% white); four 30×30 white blocks, radius 8, gap 11 (28% white at rest); name bar 140×16, 24 below the box; copy main 40/500 (90% white), sub 26 (46% white) |
| Canvas | `#0D1016` |

### Why the background is a function of the visible app set

The backdrop *is* the character of the device. A home screen whose colour drifts with usage feels unsettling — warm in the morning, teal at night, and the user does not think "how clever", they think "did I swap devices". Ordering may change as a feature; colour must not change as a mood.

Only five events may repaint the background: install, uninstall, hide, unhide, or an app changing its icon accent colour. When the set is unchanged the background is not merely *visually* identical — it is the **same bitmap object**, and not even the fade is replayed.

How it works (`app/src/main/java/com/tiantian/zero2/ui/Backdrop.kt`):

1. Sample one accent colour per icon: 32×32 downsample, drop transparent, near-grey, near-black and near-white pixels, average the rest; fall back to the whole-image average, then to `#2E2E38`.
2. Lower lightness and cap saturation, keep hue untouched: `L = 0.21`, `S ≤ 0.55`. Scaling HSV's V turns warm colours brown, so HSL's L is scaled instead.
3. Lay the stops out **sorted by hue** — that is the whole trick behind order independence: any permutation of the list yields the same colour set, hence the same sorted sequence.
4. **Signature = the hex string of the hue-sorted colours.** An identical signature reuses the previous bitmap; a different one repaints with a 550ms cross-fade.

Pixels are computed at 400×225 (smoothstep transitions, per-segment lift, vertical falloff, additive glow, 10% of `#11141C`), then box-blurred twice and scaled up by 1.12.

**Limit**: hue sorting does not remove every jump. A box full of purple apps gets a purple background — that is its character, not a bug. Sorting only merges "several clashing complementary colours" into "one family with variation".

### Icon

The icon is the launcher in miniature: dark field, one colour band, a row of plain white rounded tiles, and a focus ring. The tiles are always pure white, never tinted with each app's brand colour — a snapshot records shapes and positions, not palettes.

| Layer | File | Contents |
| --- | --- | --- |
| background | `drawable/ic_launcher_background.xml` | Dark field + band (y 40..72, 55% opacity, full width) |
| foreground | `drawable/ic_launcher_foreground.xml` | Four 13.5×13.5 tiles + ring around the second |
| monochrome | `drawable/ic_launcher_monochrome.xml` | Tiles and ring only (API 33+ themed icons) |

Two things to get right:

- **No vector gradient for the band.** `VectorDrawable`'s `<gradient>` needs API 24+, and `minSdk` here is 23 — inflation fails on a 6.0 box and the icon goes blank. Use `layer-list` + `<shape><gradient>` (`GradientDrawable` since API 1).
- **Define the geometry once.** The API 23–25 fallback icon reuses the foreground layer via `<item android:drawable="@drawable/ic_launcher_foreground"/>` instead of redrawing coordinates.

All tiles sit inside the 66dp safe zone, so no OEM mask can clip them. The cost: four tiles in 66dp leave 13.5dp each, which at 24px necessarily blurs into a dashed line — a physical limit of having four tiles, not a drawing mistake. On TV the icon renders at 48dp and up, where it is fine.

The banner `drawable/tv_banner.xml` is 320×180 and recomposed to 5 tiles with the ring on the centre one: four tiles would occupy only the middle 41% of a 320-wide banner and leave a third empty on each side. Vector drawables cannot render text, so the app name is left to the launcher.

## Release and signing

The debug build uses the SDK-generated keystore, which **differs on every machine** — a package built elsewhere will not install over yours without uninstalling first. Signing your own build is required for distribution.

Two pieces, neither tracked:

| Item | Location | Note |
| --- | --- | --- |
| `*.jks` keystore | outside the repo | Private key. **Lose it and this package name can never be upgraded again** |
| `keystore.properties` | repo root (gitignored) | `storeFile` / `storePassword` / `keyAlias` / `keyPassword` |

```bash
keytool -genkeypair -v -keystore zero2-release.jks -storetype PKCS12 \
  -alias zero2 -keyalg RSA -keysize 2048 -validity 36500 \
  -dname "CN=zero2, OU=AndroidTV, O=zero2, C=CN"

./gradlew :app:assembleRelease
apksigner verify --print-certs app/build/outputs/apk/release/app-release.apk
```

`validity 36500` is 100 years — app stores require a validity far in the future, so do not shorten it.

**A missing `keystore.properties` does not fail `assembleRelease`**; it just produces an unsigned APK, so a fresh clone and CI both keep working.

Pushing a `vX.Y.Z` tag runs GitHub Actions: unit tests → build → `apksigner` verification → rename to `zero2-<versionName>.apk` → upload to the Release. A manual run only produces an artifact and publishes nothing. The rename lives in the workflow rather than Gradle because AGP 8.9's `VariantOutput` exposes no `outputFileName`; a local `assembleRelease` still emits `app-release.apk`, which is expected.

## Project layout

```
zero2/
├── AGENTS.md                    # entry point for AI coding agents: red lines, commit style, lessons
├── ai/skills/release.md         # release (version bump) procedure
├── app/
│   ├── build.gradle.kts         # com.tiantian.zero2 / minSdk 23 / targetSdk 34 / compileSdk 36
│   └── src/
│       ├── main/
│       │   ├── AndroidManifest.xml
│       │   ├── res/             # three icon layers + fallback + banner + strings/themes/colors
│       │   └── java/com/tiantian/zero2/
│       │       ├── MainActivity.kt        # shell: version / DEBUG line, keys, launching, reorder timing
│       │       ├── data/InstalledApps.kt  # PackageManager query + icon decode + colour sampling (reuses cached icons)
│       │       ├── data/AppPrefs.kt       # hidden set (SharedPreferences)
│       │       ├── data/FrecencyStore.kt  # frecency counts on disk (SharedPreferences)
│       │       ├── data/AppCache.kt       # on-disk app-list cache (index + raw pixel icons)
│       │       ├── data/BootReceiver.kt   # boot-time cache pre-warm (BOOT_COMPLETED)
│       │       ├── data/Battery.kt        # battery reading + "real battery" check
│       │       ├── data/LocalIp.kt        # local LAN IPv4 enumeration and selection (DEBUG line)
│       │       └── ui/
│       │           ├── Theme.kt           # design tokens and screen-width scaling
│       │           ├── Backdrop.kt        # stops / hue sort / signature / drawing + fade
│       │           ├── HomeRow.kt         # single row + focus + scroll + edge fades
│       │           ├── EmptyState.kt      # empty seed + loading wave
│       │           ├── BatteryIndicator.kt# top-right battery icon + percentage
│       │           └── Frecency.kt        # ordering (14-day half-life)
│       ├── debug/AndroidManifest.xml # debug only: INTERNET permission for the DEBUG-line NIC read
│       └── test/                # BackdropArtTest / TokensTest / BatteryTest / EmptyStateTest / AppCacheCodecTest / IconSizingTest / VersionLineTest / LocalIpTest / FrecencyCodecTest / FrecencyTest
├── .github/workflows/release.yml
├── settings.gradle.kts          # single module
├── build.gradle.kts             # AGP 8.9.1 / Kotlin 2.1.10
└── gradle/ gradlew gradlew.bat
```

The design prototypes live in `prototype/` (single-file HTML, open them directly in a browser) and are **not tracked** — a clone contains code only, which is why every value worth keeping is written down in this README or in the code.

## Known limitations

- **No open animation**: Enter calls `startActivity` directly; there is no shared-element flight from the tile to the screen center.
- **The action menu is plain text pills**: no icons and no drag-to-reorder; hidden apps are restored one at a time from "Show hidden".
- **Focus is a single focus node with a self-computed index**, not one `focusable()` per tile. That keeps the D-pad feel predictable, at the cost of Compose's default focus search and per-item accessibility semantics.
- **Background bitmap is generated on the main thread**: 400×225 per-pixel work plus two blur passes, roughly 7 ms; the repaint triggered by an install may drop a frame on weak hardware.
- **The row recomposes every frame while scrolling**: the edge fades read `scroll.value` during composition, so a 360 ms scroll re-runs every `AppCell`. The prime suspect for janky scrolling on weak boxes; not yet confirmed on a device.
- Only the first launcher activity per package is used; names are limited to two lines; layout assumes 16:9.

## Roadmap

| # | Item | Note |
| --- | --- | --- |
| 1 | Open animation | Measure the tile, fly the icon to screen center, then `startActivity` |
| 2 | Persist frecency | **Done**: `FrecencyStore` writes `pkg → score\|lastUsedMs\|launches` to the `frecency` key in `zero2_prefs` after each launch and loads it back on cold start |
| 3 | Action bar | **Done**: opened by `MENU` / long-press `OK` / right-click / mouse long-press; hide / uninstall / restore, hidden set persisted via `AppPrefs` |
| 4 | Persist background stops | Skip re-sampling on cold start — boot into yesterday's colours |
| 5 | V2 / V3 layouts | A single row scrolls far past ~30 apps; measure real device counts first |
| 6 | Launch on boot | **Done**: `BOOT_COMPLETED` pre-warms the app cache (`BootReceiver` → `AppCache`); cold start reads the snapshot on its first frame |
| 7 | In-app updates | Self-hosted channel; define the manifest format and signature check first |
| 8 | Move background generation off the main thread | `produceState` + `Dispatchers.Default`, mind the fade timing and first frame |
| 9 | No recomposition while scrolling | Read the animation value in the draw phase; memoize `AppCell` lambdas; give `AppEntry` a stable `equals` |

## License

No license file is provided yet.
