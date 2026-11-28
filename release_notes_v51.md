## LW Launcher v5.1

### What's New & Improved
- **Liquid Glass, Pixel Clean & AMOLED Minimal Styles:** Three selectable visual surface engines synced cleanly across Home, App Drawer, Folders, Customization Sheet, and Widget Overlays.
- **Expandable Glass Widget Picker (`GlassWidgetPickerHelper`):** Live API 31+ `previewLayout` / `loadPreviewImage` previews, Search filter, Personal/Work tabs, Pixel Essentials (`Search Bar`, `At a Glance`), auto-scroll on expand, and tap-to-add or hold-to-drag placement.
- **Normal Widget Behavior & `resizeMode` Enforcement:**
  - Removed the 6-dot drag handle overlay (`ivDragHandle`).
  - Added Pixel/Lawnchair 4-edge resize frame + floating Liquid Glass action bar (`Done (W×H)`, `Settings`, `+ Stack`, `Next`, `Remove`).
  - Enforces widget `AppWidgetProviderInfo.resizeMode` (`RESIZE_NONE`, `RESIZE_HORIZONTAL`, `RESIZE_VERTICAL`, `RESIZE_BOTH`), fixed `dp`/`px` min/max resize limits, and blocked drawer/long-press conflicts while resizing.
- **Lawnchair-Parity Settings (`LawnchairPrefsHelper`, `LawnchairSettingsBinder`):** Infinite page scroll, wallpaper parallax, dot/pill pagination, status bar toggle & contrast theme, label scale, two-line labels, icon drop shadows, dock show/glass/4–5 icon count, drawer opacity/scroll memory/scrollbar/vault, 2×2 & 3×3 folder previews, auto-naming folders, and Home button gesture actions.
- **Bundled Wallpapers, Workspace Push-Aside & Polish:** Bundled scenic wallpapers + real device wallpaper preview, animated icon/row push-aside drag, top Drag **Cancel** drop zone, folder close morph animation, Material You consistency during drag and inside folders, quantized blur steps, and 1:1 drawer finger tracking.

### Verified Build Artifacts
- **LW_Launcher_v5.1.apk** (`1,769,756 bytes` / `1.69 MB`) — Universal signed APK (Android 11–17)
  - SHA256: `562efd268aff223db0e2c7d00777e98cf6671224f4b3d95e7f593744878b46db`
- **LW_Launcher_v5.1.aab** (`1,360,465 bytes` / `1.30 MB`) — Signed Google Play App Bundle
  - SHA256: `5a6efefec6a7705237425956746d2cbf6fe78795e67d0fc48bb8b763f5789a48`
