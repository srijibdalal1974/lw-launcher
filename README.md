# LW Launcher v5.1

<p align="center">
  <img src="docs/assets/logo.png" width="128" height="128" alt="LW Launcher Logo" />
</p>

<p align="center">
  <b>Pure-Java Android 11–17 Pixel &amp; Liquid Glass launcher (1.69 MB APK) featuring three live surface modes (Pixel Clean, Liquid Glass, AMOLED Minimal), an expandable Widget Picker with resizeMode-aware Widget Stacks, Focus Home Profiles, Smart App Drawer, and 60–180 Hz motion.</b>
</p>

<p align="center">
  <img src="https://img.shields.io/badge/Version-5.1-blue.svg" />
  <img src="https://img.shields.io/badge/Platform-Android_11--17-brightgreen.svg" />
  <img src="https://img.shields.io/badge/Language-Pure_Java-orange.svg" />
  <img src="https://img.shields.io/badge/APK_Size-1.69_MB-blue.svg" />
  <img src="https://img.shields.io/badge/License-Apache_2.0-lightgrey.svg" />
</p>

<p align="center">
  <a href="https://srijibdalal1974.github.io/lw-launcher/">
    <img src="https://img.shields.io/badge/Website_%26_Screenshots-srijibdalal1974.github.io/lw--launcher-2563EB?style=for-the-badge&logo=android&logoColor=white" alt="Website & Screenshots" />
  </a>
</p>

---

## Real Device Screenshots (Moto G34 5G &bull; Android 17)

| Home Workspace | Smart Widget Resize | Liquid Glass Widget Picker |
| :---: | :---: | :---: |
| <img src="docs/assets/screenshots/home.png" width="220" alt="Home Screen" /> | <img src="docs/assets/screenshots/resize.png" width="220" alt="Widget Resize" /> | <img src="docs/assets/screenshots/widgets.png" width="220" alt="Widget Picker" /> |

| App Drawer &amp; Search | Customization &amp; Wallpapers | Home Settings | Morphing Folder |
| :---: | :---: | :---: | :---: |
| <img src="docs/assets/screenshots/drawer.png" width="180" alt="App Drawer" /> | <img src="docs/assets/screenshots/customize.png" width="180" alt="Customization" /> | <img src="docs/assets/screenshots/settings.png" width="180" alt="Home Settings" /> | <img src="docs/assets/screenshots/folder.png" width="180" alt="Folder" /> |

---

## Highlights in v5.1

- **Three Live Visual Surface Modes (`LauncherTheme`):** Switch effortlessly between **Pixel Clean**, translucent frosted **Liquid Glass**, and pitch-black **AMOLED Minimal**, paired with synchronized Material You app icons across Home, Drag, and Folders.
- **Expandable Liquid Glass Widget Picker & Widget Stacks (`GlassWidgetPickerHelper`, `WidgetStackHelper`):** Search filter, Personal/Work tabs, Pixel Essentials (`Search Bar`, `At a Glance`), live API 31+ `previewLayout` / `loadPreviewImage` previews, `W × H` span badges, vertical swipeable Widget Stacks, and `resizeMode`-enforced resizing (`RESIZE_NONE`, `RESIZE_HORIZONTAL`, `RESIZE_VERTICAL`, `RESIZE_BOTH`) without 6-dot overlay clutter.
- **Bundled Scenic Wallpapers + Device Wallpaper Sync (`DeviceWallpaperHelper`):** Apply bundled wallpapers or system wallpapers directly from the Customization sheet with automatic light/dark wallpaper contrast adaptation.
- **Workspace Push-Aside, Drag Cancel & Folder Close Morphs:** Dragging icons pushes existing items/rows aside smoothly without blocking folder creation; includes an explicit top **Cancel** zone alongside Remove/Uninstall, auto-named smart folders, and fluid open/close morph animations.
- **Full Lawnchair-Parity Settings (`LawnchairPrefsHelper`, `LawnchairSettingsBinder`):** Infinite page scroll, wallpaper parallax, dot vs pill pagination, status bar hide/contrast, 2×2 to 16×9 grids, label scale (`85%`–`115%`), two-line labels, icon drop shadows, dock show/glass/4-vs-5 count, drawer opacity/scroll memory/categories, Private Vault hiding, custom gestures, and Focus Home Profiles (`Standard`, `Work`, `Evening`, `Travel`).
- **Continuous 60–180 Hz Pacing & Universal Search (`DisplayRefreshHelper`, `UiMotion`, `UniversalSearchEngine`):** Quantized `RenderEffect` blur, 1:1 finger tracking in `AppDrawerController` and `SmoothHomePager`, contacts & web engine quick-actions, and standalone Open-Meteo At a Glance + Discover briefing (`PixelFeedController`).

---

## Signed v5.1 Release Outputs (`release/`)

- `LW_Launcher_v5.1.apk` — `1,769,756 bytes` (`1.69 MB`) | SHA256: `ab5ea3e554b12e7e33b65ea680c6aa027fd11ec2e06df8458f2f76e4aa8df78b`
- `LW_Launcher_v5.1.aab` — `1,360,528 bytes` (`1.30 MB`) | SHA256: `26eb098bc8397066b99c3d41996d1284caf86f3e69b7121a43c0b21c12cf1f2d`

## Building from Source (Zero-Gradle)

```cmd
python build_release.py
```

---

## License

Licensed under the **Apache License 2.0** — see [LICENSE](LICENSE).
