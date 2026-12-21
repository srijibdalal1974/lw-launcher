# LW Launcher v6.0

<p align="center">
  <img src="docs/assets/logo.png" width="128" height="128" alt="LW Launcher Logo" />
</p>

<p align="center">
  <b>Pure-Java Android 11–17 Pixel &amp; Liquid Glass launcher (1.96 MB APK) with real-time AGSL Liquid Glass iOS optics, Pixel Blur / Pixel Clean / AMOLED modes, a built-in GitHub auto-updater, live Widget Picker &amp; Stacks, Private Space with App Lock, smart 10-minute media pin expiry, and 60–180 Hz motion.</b>
</p>

<p align="center">
  <a href="https://github.com/srijibdalal1974/lw-launcher/releases/tag/v6.0"><img src="https://img.shields.io/badge/Version-6.0-blue.svg" alt="Version 6.0" /></a>
  <a href="https://github.com/srijibdalal1974/lw-launcher/releases/tag/v6.0"><img src="https://img.shields.io/badge/Platform-Android_11--17-brightgreen.svg" alt="Android 11-17" /></a>
  <a href="https://github.com/srijibdalal1974/lw-launcher/tree/main/app/src/com/custom/pixellauncher"><img src="https://img.shields.io/badge/Language-Pure_Java-orange.svg" alt="Pure Java" /></a>
  <a href="https://github.com/srijibdalal1974/lw-launcher/releases/download/v6.0/LW_Launcher_v6.0.apk"><img src="https://img.shields.io/badge/APK_Size-1.96_MB-blue.svg" alt="APK Size 1.96 MB" /></a>
  <a href="LICENSE"><img src="https://img.shields.io/badge/License-Apache_2.0-lightgrey.svg" alt="Apache 2.0" /></a>
</p>

<p align="center">
  <a href="https://srijibdalal1974.github.io/lw-launcher/">
    <img src="https://img.shields.io/badge/Interactive_Website_%26_Tour-srijibdalal1974.github.io/lw--launcher-2563EB?style=for-the-badge&logo=android&logoColor=white" alt="Interactive Website & Screenshots" />
  </a>
  &nbsp;
  <a href="https://github.com/srijibdalal1974/lw-launcher/releases/download/v6.0/LW_Launcher_v6.0.apk">
    <img src="https://img.shields.io/badge/Download_v6.0_APK-1.96_MB-16A34A?style=for-the-badge&logo=android&logoColor=white" alt="Download v6.0 APK" />
  </a>
</p>

---

## Real Device Screenshots (Pixel 11 Pro XL &bull; Android 17)

| Home Workspace | Liquid Glass Popup Menu | Widget Picker | App Drawer |
| :---: | :---: | :---: | :---: |
| <img src="docs/assets/screenshots/v60_home.png" width="200" alt="Home Screen" /> | <img src="docs/assets/screenshots/v60_popup.png" width="200" alt="Long-Press Popup Menu" /> | <img src="docs/assets/screenshots/v60_widgets.png" width="200" alt="Widget Picker" /> | <img src="docs/assets/screenshots/v60_drawer.png" width="200" alt="App Drawer" /> |

| Private Space Footer | Wallpaper &amp; Customize | Home Settings | Surface Themes &amp; Profiles |
| :---: | :---: | :---: | :---: |
| <img src="docs/assets/screenshots/v60_private_space.png" width="200" alt="Private Space" /> | <img src="docs/assets/screenshots/v60_customize.png" width="200" alt="Customization Panel" /> | <img src="docs/assets/screenshots/v60_settings.png" width="200" alt="Home Settings" /> | <img src="docs/assets/screenshots/v60_settings_other.png" width="200" alt="Material Surface Themes" /> |

| Customization Sections | Smart Widget Resize |
| :---: | :---: |
| <img src="docs/assets/screenshots/v60_settings_more.png" width="220" alt="Home Settings Customization" /> | <img src="docs/assets/screenshots/v60_resize.png" width="220" alt="Widget Resize Handles" /> |

---

## What's Inside LW Launcher v6.0

- **Four Material Surface Themes (`LiquidGlassEngine`, `LauncherTheme`):**
  - **Liquid Glass iOS:** Real-time GPU **AGSL `RuntimeShader`** on API 33+ (with `RenderEffect` on API 31–32 and translucent gradient + specular rim fallback on Android 11 / API 30) featuring dome refraction, edge curl, chromatic R/G/B dispersion, vibrancy boost, balanced per-role frost blur, and touch/tilt-reactive specular rims. Fixed Android 17 (API 37) SkSL `unpremul` collision.
  - **Pixel Blur**, **Pixel Clean**, and **AMOLED**, plus a live **Glass &amp; blur density** slider.
- **Built-In GitHub Auto-Updater (`AppUpdater`, `AppUpdateLogic`):** Automatically checks GitHub Releases on launch/resume (toggleable in **Home settings → About**), shows What's New notes and caution banners for pre-releases, verifies HTTPS GitHub URLs and SHA-256 digests, downloads the `.apk`, and hands off to Android's package installer.
- **Home Screen, Dock &amp; Icon Controls:** Uniform Home &amp; Dock icon sizing with a **Home icon size** slider (`70%–130%`), `4×5` default + multiple grids, 5 icon shapes + corner roundness slider, third-party icon packs, two-line labels, font size &amp; system font adaptation, 4 page transitions (`Pixel`, `Depth`, `Card`, `Accordion`), 4/5 dock slots, wallpaper scroll/zoom, and infinite scrolling.
- **At a Glance &amp; Smart Media Pin (`AtAGlanceEngine`, `PixelNotificationListener`):** Live weather, flashlight toggle, active timer/stopwatch, upcoming calendar events, next alarm, charging/low-battery status, DND indicator, focus profile badge, and live MediaSession controls with **10-minute inactive/paused auto-expiry** and multi-session priority.
- **Widget Picker, Stacks &amp; Smart Page Reflow (`GlassWidgetPickerHelper`, `WidgetStackHelper`):** Full-screen **Featured** &amp; **Browse** picker with live search and previews, vertical swipeable Widget Stacks, `resizeMode`-aware edge handles (`ACTION_CANCEL` restores original bounds), and fixed reflow that packs displaced apps together onto current/next pages instead of scattering one app per page.
- **App Drawer, Folders &amp; Universal Search:** 3/4/5 drawer columns, **Drawer icon size** slider (`70%–130%`), frame-paced live-region Liquid Glass search bar, category filters, fast alphabetical scrollbar, Gemini/Voice/Lens actions, 2×2 or 3×3 folder previews, cover mode, and instant close-blur cleanup.
- **Instant Long-Press Popups &amp; Continuous App Launch:** Popups open while holding with haptic feedback and dismiss immediately on drag, with shortcuts, notification dots/previews, and clean `ic_tune` / `ic_edit` icons. Continuous launch morph uses strictly rounded emblem clipping and pure black/white backgrounds.
- **Private Space, Hidden Apps &amp; App Lock (`ProfileHelper`, `IconPackHelper`):** Bottom-of-drawer Private Space footer protected by biometric, screen lock, or Launcher PIN (`ACCESS_HIDDEN_PROFILES` supported), auto-lock &amp; hide-when-locked options, and per-app lock controls. Moving an app to Private Space removes it immediately from **Home screen, Dock, Folders, pinned shortcuts, and App Drawer** and filters it on reload.
- **Gestures, Workspace Profiles, Discover &amp; JSON Backup:** Custom swipe-down, double-tap, and Home button actions; `Standard`, `Work`, `Evening`, and `Travel` profiles; smooth raw-coordinate Google Discover swipe feed; and JSON layout Export/Restore.

See the complete changelog and feature guide in [release_notes_v6.0.md](release_notes_v6.0.md).

---

## Signed v6.0 Release Outputs (`release/`)

- `LW_Launcher_v6.0.apk` — `2,053,265 bytes` (`1.96 MB`) | Signed universal APK (Android 11–17)
  - SHA-256: `da0d1b3b84452f802f73815e0531b9986526feb39bc92e933705ba2f140f251d`
- `LW_Launcher_v6.0.aab` — `1,492,676 bytes` (`1.42 MB`) | Signed `.aab` bundle
  - SHA-256: `4faf947feb24f8b97061285e1832685e1129f51e99a055742278f39bbe65d36e`

Download from [Releases → v6.0](https://github.com/srijibdalal1974/lw-launcher/releases/tag/v6.0). Previous beta [`v6`](https://github.com/srijibdalal1974/lw-launcher/releases/tag/v6) and [`v5.1`](https://github.com/srijibdalal1974/lw-launcher/releases/tag/v5.1) remain available.

## Building from Source (Zero-Gradle)

```cmd
python build_release.py
```

---

## License

Licensed under the **Apache License 2.0** — see [LICENSE](LICENSE).
