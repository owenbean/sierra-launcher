# Sierra Launcher

A context-aware Android launcher (`minSdk = 32`, `targetSdk = 35`) inspired by the classic **Microsoft Zune HD** typography-first UI, built with **Kotlin**, **Jetpack Compose**, **Room**, **DataStore**, **Coil 3**, and **AndroidX Media3**.

## Highlights

- **Zune HD Typography-First Interface**: Thin oversized clock (`tap` opens Alarms/Clock), date & battery line, daily Open-Meteo weather indicator (`current`, `high`, `low`, and minimalist geometric condition icon), bold lowercase horizontal pivot headers, and vertical text-only app menus.
- **Default-Hidden Active Profile Indicator**: Clean, uncluttered Home header by default (toggleable ON in **Settings → Display & Weather**). Long-press the Home header anytime to open the **Quick Profile Switcher**.
- **Reusable Multi-Profile Left-to-Right Menus**: Define custom **Shortcut List** menus (e.g., `home`, `media`, `work`), **Widget Pages** (seeded with `calendar` prioritizing Google Calendar widgets, plus support for any Android widget), and **All Apps** (instant search + Zune `[a]`–`[z]` tiles + right-edge scrub rail). Order menus freely left-to-right per profile, mark any menu as the `★` Primary Home Landing menu, and share menus across multiple profiles.
- **Circular Zune Wrap-Around Pivots**: Swiping left from the first menu wraps directly to the rightmost menu (`all apps`) by default (toggleable in Settings).
- **Per-Profile & Per-Menu Still and Animated Wallpapers**: 3-tier inheritance cascade (`Profile × Menu` override → `Menu` default → `Profile` base / Zune Obsidian, with Sleep's `forcePureOledBlack` overriding to `#000000`) supporting still images (`JPG/PNG/WebP`), animated `GIF/WebP`, muted looping `MP4/WebM` videos, and Android System Wallpaper passthrough with real-time swipe crossfades, Zune parallax, Dimming Scrim (`0–85%`), and native `RenderEffect` Blur (`0–24dp`).
- **Extensible Profile & Trigger Engine**: Seeded with `Sleep > Work > Default`; supports custom profiles combining Wi-Fi SSID (JIT `ACCESS_FINE_LOCATION`), Time & Day-of-Week schedules (with overnight wrap-around), Bluetooth devices (JIT `BLUETOOTH_CONNECT`), and Charging state triggers (`ANY` / `ALL`), plus manual overrides that auto-release on the next trigger transition.

## Building & Testing

```bash
./gradlew testDebugUnitTest assembleDebug lintDebug
```

Debug APK output: `app/build/outputs/apk/debug/app-debug.apk`
