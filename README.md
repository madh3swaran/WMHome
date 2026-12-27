<div align="center">

# WM Home

**Unified Windows Phone 8.1 Metro & Windows 10 Mobile / 10X Launcher for Android**

[![Platform](https://img.shields.io/badge/Android-7.0%20--%2017.0-0078D7?style=flat-square&logo=android&logoColor=white)](https://developer.android.com)
[![Engine](https://img.shields.io/badge/Engine-C%2B%2B17%20Native-1BA1E2?style=flat-square&logo=cplusplus&logoColor=white)](#architecture)
[![ABI](https://img.shields.io/badge/ABI-arm64--v8a%20%7C%2016KB-00ABA9?style=flat-square)](#android-717-compatibility)
[![License](https://img.shields.io/badge/License-MIT-107C10?style=flat-square)](LICENSE)

*Switch live between **Windows Phone 8.1 Metro** and **Windows 10 Mobile / 10X** in one fast, lightweight launcher.*

</div>

---

## Screenshots

### 1. Windows 10 Mobile Start Screen & Cortana Dock
Start screen with live tiles, quick system toggles, and bottom Cortana + Action Center + All Apps dock.

<p align="center">
  <img src="screenshots/01_start_w10m_dock.jpg" alt="Start Screen with Cortana Dock" width="280" />
</p>

### 2. Live Tiles & Quick System Toggles
Real-time Clock & Date flip, Battery percentage, Wi-Fi, Bluetooth, Flashlight, and Settings tiles.

<p align="center">
  <img src="screenshots/02_start_live_tiles.jpg" alt="Live Tiles and Quick Toggles" width="280" />
</p>

### 3. All Apps List & A–Z Jump List
Alphabetical app drawer with inline instant C++ fuzzy search and tap-to-open A–Z Jump List headers.

<p align="center">
  <img src="screenshots/03_all_apps_list.jpg" alt="All Apps List" width="280" />
</p>

### 4. Launcher Experience Switcher (W8.1 / W10) & Accent Colors
Modern card-based Settings to switch between Windows Phone 8.1 and Windows 10 Mobile, pick accent colors, and choose icon packs.

<p align="center">
  <img src="screenshots/04_settings_mode_icons.jpg" alt="Settings Launcher Mode and Accent Colors" width="280" />
</p>

### 5. Wallpaper, Tile Overlap, Opacity & `1x` Transition Speed
Choose Solid, System, Gallery, or Gradient wallpapers with parallax, tile overlap/opacity, dimming, and `1x` fluid animations.

<p align="center">
  <img src="screenshots/05_settings_wallpaper_anim.jpg" alt="Settings Wallpaper and Animation Speed" width="280" />
</p>

### 6. System Updates, GitHub Auto-Check & Developer Info
One-tap GitHub update checker, runtime permission setup, default launcher shortcut, and developer links.

<p align="center">
  <img src="screenshots/06_settings_system_dev.jpg" alt="Settings System and Developer Info" width="280" />
</p>

### 7. Translucent Tiles Over Custom / System Wallpaper
Full-bleed wallpaper behind crisp, full-opacity app icons and translucent Metro/Fluent tiles.

<p align="center">
  <img src="screenshots/07_start_wallpaper_parallax.jpg" alt="Start Screen Wallpaper Overlap" width="280" />
</p>

---

## Dual-Mode Comparison

| Feature | Windows Phone 8.1 | Windows 10 Mobile / 10X |
| :--- | :--- | :--- |
| **Grid** | 4-column Metro (6-col optional) | 6-column Fluent + **4×4 Large** tiles |
| **Navigation** | Circular `→` Metro arrow | Bottom **Cortana** + **Action Center** + `All apps →` |
| **Live Media** | Photos, Videos & Files live tile flips | Photos, Videos & Files live tile flips |
| **Action Center** | Quick toggle tiles | Swipe-down 8-toggle Action Center |

---

## Architecture

- **Native C++17 Engine (`libwm_engine.so`):** Spring-damper physics (`pageX`, `scrollY`, `3D tilt`, `actionCenter`), 2D bitmask tile grid solver, and fuzzy app search with pure-Java fallback.
- **Zero-Allocation Render Loop:** Pre-scaled wallpaper cache, cached `LinearGradient` shaders, and `Choreographer` 60/120Hz frame pacing.
- **Android 7–17 Ready:** `minSdkVersion 24`, `-static-libstdc++`, 16KB page-size `.so` alignment, and `RECEIVER_EXPORTED` on API 33+.

---

## Build from Source (Termux)

```bash
pkg install clang openjdk-17 aapt2 d8 apksigner
git clone https://github.com/madh3swaran/WMHome.git
cd WMHome
chmod +x build.sh
./build.sh
```

---

## Developer & License

- **Developer:** `madh3swaran`
- **Telegram:** [@madh3swaran](https://t.me/madh3swaran)
- **GitHub:** [github.com/madh3swaran](https://github.com/madh3swaran)
- **License:** [MIT License](LICENSE)
