# LW Launcher v6.0

Stable release graduating from the `v6` beta (`6.0-beta` -> `6.0`, `versionCode 601`). Supports **Android 11–17** (`minSdk 30`, `targetSdk 36`).

---

## Complete Feature Guide

### 1. Material Surface Themes & Liquid Glass iOS
Four surface modes selectable in **Home settings → Other → Material Surface Theme**:
- **Pixel Clean:** Crisp, lightweight Pixel-style translucent surfaces.
- **Pixel Blur:** Frosted backdrop blur modeled after Pixel Launcher.
- **Liquid Glass iOS:** Real-time GPU **AGSL `RuntimeShader`** optical glass lens on API 33+ (with `RenderEffect` fallback on API 31–32 and translucent gradient + specular rim fallback on Android 11 / API 30):
  - Convex dome refraction, edge curl, and chromatic R/G/B dispersion
  - Vibrancy boost so wallpaper colors and scrolling icons glow through the glass
  - Balanced, crystal-clear frost blur tuned separately per role (`Home pill`, `Scroll pill`, `Popup card`, `Drawer sheet`, `Settings row`)
  - Specular rim lighting reacting to touch and device tilt
  - Fixed Android 17 (API 37) SkSL `unpremul` function collision so real GPU AGSL runs properly on Android 17
  - Frame-paced App Drawer search pill backdrop (`OnPreDrawListener` + overlapping-region culling + dirty-region gating + luminance throttling)
- **AMOLED:** Deep pure-black dark surfaces.
- **Glass & blur density slider** in **Home settings → Other** to adjust frost intensity live.

### 2. Built-In GitHub Auto-Updater
- Automatically checks `srijibdalal1974/lw-launcher` GitHub Releases on launch/resume (toggleable via **Home settings → About → Auto-check for updates**).
- Manual **Check for updates** row in **Home settings → About** alongside dynamic version info.
- Displays release title, **What's New** notes, highlighted caution banner for pre-releases, **Download**, and **Cancel** options.
- Restricts API/download URLs and redirects to HTTPS GitHub hosts, validates release SHA-256 digests when provided, downloads the latest `.apk`, and hands off to Android's package installer (`REQUEST_INSTALL_PACKAGES`) for direct in-place updates.
- Users coming from `v5.1` or `v6` (`6.0-beta`) will automatically recognize `v6.0` as the newer stable release.

### 3. Home Screen & Dock
- **Uniform Home & Dock Icon Sizing:** Matching default icon scale across Home and Dock plus a live **Home icon size** slider (`70%–130%`).
- **Desktop Grids:** Default `4×5` (Pixel standard) plus additional dense and compact grid presets.
- **Icon Customization:**
  - Shapes: `Circle`, `Squircle`, `Rounded`, `Teardrop`, and `Custom`
  - **Icon corner roundness** slider
  - Third-party **Icon pack** support
  - **App label font size** and **Two-line app labels** toggle
  - Icon drop shadows and system font adaptation
- **Home Paging & Transitions:** `Pixel`, `Depth`, `Card`, and `Accordion` page transitions, optional infinite scroll, wallpaper scroll/zoom, dot pagination, top shadow toggle, and status bar icon contrast controls.
- **Dock:** Configurable `4` or `5` icon slots, optional dock background, optional labels, drag-and-drop reorder/swap, and dock options popup.
- **Clear home screen** utility inside **Home settings → Home screen**.

### 4. At a Glance & Smart Media Pin
- Displays date (optional live time) and **Live Weather** (`LiveWeatherController`).
- Priority context chips via `AtAGlanceEngine`:
  - **Flashlight active** (tap to toggle off)
  - **Ongoing Timer / Stopwatch** (via Notification Listener)
  - **Upcoming Calendar events** (next 3 hours / in progress)
  - **Next Alarm** (next 12 hours)
  - **Charging / Low battery** indicator
  - **Do Not Disturb** indicator
  - Active **Focus / Workspace Profile** badge
- **Live Media Player Pin (`PixelNotificationListener`):**
  - Shows album art, track title, artist, and Previous / Play-Pause / Next controls directly inside At a Glance.
  - **10-minute inactive/paused auto-expiry:** Clears automatically **10 minutes** after playback pauses/stops (using `PlaybackState.getLastPositionUpdateTime()` with an elapsed-realtime fallback), dynamically expires on return/wake via `getActiveMedia()`, and clears immediately on `STATE_NONE`, `STATE_STOPPED`, `STATE_ERROR`, `onSessionDestroyed`, or notification removal.
  - Multi-session priority prefers actively playing sessions over non-expired paused sessions and ignores stale stopped/expired sessions.
  - Displays `"Paused"` instead of `"Playing now"` when artist metadata is blank and playback is paused.

### 5. Widgets, Stacks & Smart Reflow
- **Pixel-style Widget Picker:** Full-screen glassy sheet with **Featured** and **Browse** tabs, live search, drag-to-place or tap-to-add, and smoother background rendering/blur.
- **Widget Stacks:** Drag widgets onto each other to create vertical swipeable stacks with depth cues and dot indicators.
- **Resizing & Appearance:** Interactive edge resize handles with haptics, rounded widget corners toggle, optional overlap allowance, and unconstrained resize option.
- **Fixed Page Reflow on Large Widgets:** Adding, moving, or resizing a large widget now packs displaced apps neatly into remaining non-widget slots on the same page and subsequent existing pages—allocating a single new page only when previous pages are full—instead of scattering one app per new page.
- Cancelling a widget resize (`ACTION_CANCEL`) cleanly restores original bounds without committing or displacing apps.

### 6. App Drawer & Universal Search
- **App Drawer Controls:** `3`, `4`, or `5` columns, **Drawer icon size** slider (`70%–130%`, Pixel-matched default), icon shape & **Icon corner shape radius** slider, background opacity, optional section headers, **Show long app names**, optional themed drawer icons, fast alphabetical scrollbar, and remember-scroll-position option.
- **Universal Search:** Search bar with optional Gemini, Voice, and Google Lens buttons, web search suggestions, app suggestions, Play Store search shortcut, and blocked-apps management.

### 7. Folders
- **Folder Preview & Layout:** `2×2` or `3×3` icon preview grids, `3` or `4` opened folder columns, folder background opacity, optional labels, and auto-naming.
- **Folder Actions:** Rename, Cover Mode (tap launches 1st app), Dissolve Folder, Move to Page, and Remove Folder.
- **Shared-Element Animations:** Smooth open/close morphing with prompt neighboring-icon blur cleanup immediately when closing.

### 8. Pixel-Style Long-Press Popups & Continuous Launch Animations
- **Instant Hold Popup:** App menus open immediately while holding (like Pixel Launcher) with haptic vibration and dismiss immediately when starting a drag.
- **Shortcuts & Notifications:** Inline app shortcuts, notification dots, notification previews, quick actions (`Remove from Home`, `Install in Private`, `Lock app`, `Move to Page`, `Uninstall`), and clean `ic_tune` / `ic_edit` icons (replacing misplaced star/sparkle icons).
- **Continuous App Launch Transition:** Smooth launch morph with strictly rounded icon clipping, pure black background in dark mode / pure white in light mode, and seamless Android splash/window handoff.

### 9. Private Space, Hidden Apps & App Lock
- **Private Space Footer:** Located at the bottom of the app drawer (Pixel Launcher style).
- **Biometric / Screen Lock / Launcher PIN Protection:** Supports `USE_BIOMETRIC`, `USE_FINGERPRINT`, device credential verification, or custom Launcher PIN (`ACCESS_HIDDEN_PROFILES` supported for system Private Space integration).
- **Private Space Controls:** Auto-lock mode, hide when locked, manage apps in Private Space, and shortcut to system Private Space & Security settings.
- **App Lock:** Choose locked apps, configurable re-lock timing, and optional lock badge toggle.

### 10. Gestures, Profiles, Feed & Backup
- **Gestures:** Customizable **Swipe down on Home**, **Double tap Home**, and **Home button action**.
- **Workspace Profiles:** Switch between `Standard`, `Work`, `Evening`, and `Travel` profiles.
- **Google Discover Feed:** Left-of-Home swipe feed with raw-coordinate drag tracking and settled RSS refresh to eliminate swipe jitter, plus feed provider mode setting.
- **Backup & Restore:** Export and restore Home layout backups as **JSON** directly from **Home settings → Other**.
- **Utilities:** Default Home app shortcut, System App Info, Restart LW Launcher, and Android System Settings link.

---

## Fixes Since v6 Beta
- Fixed `Liquid Glass iOS` AGSL shader silently failing on Android 17 (API 37) due to built-in `unpremul` collision.
- Balanced and reduced excessive `Liquid Glass iOS` frost blur across all 5 glass roles for clearer icon/text legibility while preserving dome bending, dispersion, and rim lighting.
- Fixed laggy/delayed App Drawer search bar glass rendering using `OnPreDrawListener` + overlapping-region culling.
- Fixed stale music pin lingering indefinitely after playback paused or the app was closed (now expires after 10 minutes and never resurrects stopped sessions as playing).
- Fixed big widget placement/resizing scattering displaced apps onto one brand-new page per app (`pushAppsOutOfOverlayRect`) and triggering redundant layout rebuilds.
- Fixed widget resize `ACTION_CANCEL` committing unintended shrinks/displacements.
- Fixed apps moved to Private Space remaining visible on the Home screen, Dock, Folders, or pinned shortcuts (now removed immediately and filtered on load).
- Fixed Widget Picker background lag, delayed long-press popups (now open while holding with haptics), inconsistent Home/Dock icon sizes, launch card background/emblem clipping, and misplaced sparkle icons.

---

## Release Assets
- **LW_Launcher_v6.0.apk** (`2,053,265 bytes` / `2,005.1 KB`) — Signed universal APK (Android 11–17)
  - SHA-256: `da0d1b3b84452f802f73815e0531b9986526feb39bc92e933705ba2f140f251d`
- **LW_Launcher_v6.0.aab** (`1,492,676 bytes` / `1,457.7 KB`) — Signed `.aab` bundle
  - SHA-256: `4faf947feb24f8b97061285e1832685e1129f51e99a055742278f39bbe65d36e`

*(Generic `LW_Launcher.apk` and `LW_Launcher.aab` copies of the same `v6.0` build are also attached. Previous beta `v6` and stable `v5.1` releases remain available in Releases.)*
