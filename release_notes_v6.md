> [!CAUTION]
> **BETA / PRE-RELEASE — STABILITY IS NOT GUARANTEED**
>
> This is an unfinished **beta** build (`versionName 6.0-beta`, `versionCode 600`). There is still significant work remaining, and **stability cannot be guaranteed**. Expect bugs, glitches, rough edges, and ongoing visual or behavioral changes.
>
> **FOR THE STABLE RELEASE, GO TO [LW LAUNCHER v5.1](https://github.com/srijibdalal1974/lw-launcher/releases/tag/v5.1).**

---

## LW Launcher v6 (Beta Pre-release)

### What's Changed in This Beta
- **Updated Surface Modes:** Added `Liquid Glass iOS` (`SURFACE_LIQUID_GLASS_IOS`) and reworked `Pixel Blur` (`SURFACE_LIQUID_GLASS`) alongside `Pixel Clean` and `AMOLED Minimal`, with blur fallback adjustments on Android 11–17.
- **Full-Screen Home Settings & New Controls:** Added `HomeSettingsActivity` and new preference keys in `LawnchairPrefsHelper` (drawer icon scale, icon corner roundness, section headers, themed drawer icons, wallpaper zoom, top shadow, glass blur strength, At a Glance options, feed provider mode, app lock options, and private space auto-lock/hide options).
- **Private Space & Biometric Permissions:** Declared `ACCESS_HIDDEN_PROFILES`, `USE_BIOMETRIC`, and `USE_FINGERPRINT` in `AndroidManifest.xml`.
- **Folder Close Blur Fix:** Rendered popup/folder backdrop blur inside the animated card with screen-aligned pivot compensation (`LiquidGlassEngine`, `FloatingGlassPopup`), skipped redundant full-window SurfaceFlinger blur on self-rendered glass popups, and tightened `UiMotion.animateFolderPopOut` so neighboring Home icons stay crisp immediately when closing starts.
- **Google Discover Swipe Jitter Fix:** Switched `SmoothHomePager` and `FeedDragFrame` tracking to raw screen coordinates, deferred live RSS rebuilds until Discover settles open (`PixelFeedController`), and quantized active-drag blur updates (`MainActivity`) to stop jitter when holding 1/4 or more into Discover.
- **UI & Widget Updates:** Ongoing refinements across `GlassWidgetPickerHelper`, `WidgetStackHelper`, `AppDrawerController`, `DrawerFastScrollbarView`, `ProfileHelper`, and `IconPackHelper`.

### Release Assets
- **LW_Launcher_v6.apk** (`2,003,973 bytes` / `1,957.0 KB`) — Signed APK (Android 11–17)
  - SHA256: `04c4f7c9abd84cce818d5c96084fd6e6404bdaa8c1d581fb6d36af781d825554`
- **LW_Launcher_v6.aab** (`1,469,204 bytes` / `1,434.8 KB`) — Signed `.aab` bundle
  - SHA256: `94b108f51337d492c7e95129ba18aea3f3a7a202db8e62a543bd98ec88220b3b`

*(Generic `LW_Launcher.apk` and `LW_Launcher.aab` copies of the same `v6` beta build are also attached.)*
