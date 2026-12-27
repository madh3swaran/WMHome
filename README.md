<div align="center">

# WM Home

**Unified Windows Phone 8.1 Metro & Windows 10 Mobile / 10X Launcher for Android**

[![Platform](https://img.shields.io/badge/Android-7.0%20--%2017.0%20(API%2024--36)-0078D7?style=for-the-badge&logo=android&logoColor=white)](https://developer.android.com)
[![Engine](https://img.shields.io/badge/Native%20Engine-C%2B%2B17%20%2B%20NDK-1BA1E2?style=for-the-badge&logo=cplusplus&logoColor=white)](#architecture)
[![ABI](https://img.shields.io/badge/ABI-arm64--v8a%20%2B%2016KB%20Page%20Aligned-00ABA9?style=for-the-badge)](#android-717-compatibility)
[![License](https://img.shields.io/badge/License-MIT-107C10?style=for-the-badge)](LICENSE)

*One launcher. Two iconic eras. Switch live between **Windows Phone 8.1 Metro** and **Windows 10 Mobile / 10X Fluent** in Settings.*

</div>

---

## Overview

**WM Home** (`com.wm.launcher`) is an ultra-lightweight (~192 KB), zero-bloat Android Home Launcher engineered with a **C++17 native physics & layout engine** (`libwm_engine.so`) and a hardware-accelerated `Choreographer` rendering pipeline. It delivers authentic 60/120Hz Windows Mobile touchband physics, 3D perspective tile tilt, live-flipping tiles, adaptive icon packs, and a modern Windows Settings UI.

---

## Dual-Mode Experience (Live Switchable)

| Feature | Windows Phone 8.1 Mode | Windows 10 Mobile / 10X Mode |
| :--- | :--- | :--- |
| **Start Grid** | Classic 4-column Metro grid (6-col optional) | 6-column Fluent grid with **4×4 Large** tiles |
| **Tile Surface** | Solid OLED Metro tiles (optional transparency) | Translucent Acrylic tiles with 1dp border |
| **Iconography** | Flat monochrome **WP 8.1** white vector glyphs | **Windows 10X** Fluent Duotone rounded glyphs |
| **Navigation** | Bottom-right circular `→` Metro arrow | Bottom **Cortana** search + **Action Center** + `All apps →` |
| **Quick Actions** | Dedicated Wi-Fi, Bluetooth, Flashlight, Battery tiles | Swipe-down **Action Center** (8 live toggles) |
| **App List** | Solid accent letter headers + A–Z Jump List | Outlined accent letter headers + A–Z Jump List |

---

## Key Features

- **Butter-Smooth C++17 Physics (`1x` Default):** Semi-implicit Euler spring-damper solver with sub-stepping for 60Hz/90Hz/120Hz displays, rubber-band vertical overscroll, and 3D `Camera` perspective tile tilt on touch.
- **Live Tiles:** Real-time Clock & Date, Battery % & charging state, Wi-Fi status, Bluetooth shortcut, hardware **Flashlight** toggle (`CameraManager.setTorchMode`), and staggered 3D tile flips.
- **Full Tile Edit Mode:** Long-press any Start tile to **Unpin (`✕`)**, **Resize (`1×1` → `2×2` → `4×2` → `4×4`)**, or **Drag-and-drop reorder** with instant C++ bitmask grid re-packing.
- **Adapted Icons & Icon Packs:** Extracts `AdaptiveIconDrawable` foreground layers on Android 8–17 so monochrome and Fluent icons never render as solid squares. Includes **Auto**, **Windows 8.1 Metro**, **Windows 10X Fluent**, **Original Android**, and **External Icon Pack** discovery.
- **Modern Windows Settings UI:** Card-based dark/light UI with vector badge icons, button touch-scale animations, `0.5x / 1x / 1.5x / 2x` transition speed, Gallery/System/Gradient **Wallpapers** with parallax & dimming, and **First-Time Quick Guide + Compact Changelog** popup.
- **GitHub Auto-Update Checker:** Automatically checks GitHub Releases (`madh3swaran/wm-launchers`) every 24h or manually from Settings.

---

## Architecture

```
┌─────────────────────────────────────────────────────────────┐
│                    Android Java UI Layer                    │
│  MainActivity · SettingsActivity · ChangelogHelper          │
│  WMCanvasView (Choreographer 60/120Hz) · LauncherRepository │
└──────────────────────────────┬──────────────────────────────┘
                               │ JNI (Zero-GC float[] buffers)
┌──────────────────────────────▼──────────────────────────────┐
│               C++17 Native Engine (libwm_engine.so)         │
│  • Spring1D Solver (Page, Scroll, 3D Tilt, Action Center)   │
│  • Bitmask 2D Tile Grid Packer (1x1, 2x2, 4x2, 4x4)         │
│  • Case-insensitive Fuzzy App Search Scorer                 │
│  • Pure-Java Fallback (non-arm64 ABIs)                      │
└─────────────────────────────────────────────────────────────┘
```

---

## Android 7–17 Compatibility

- `minSdkVersion 24` (Android 7.0) to `targetSdkVersion 34` (tested up to Android 17 SDK).
- **Static C++ Runtime (`-static-libstdc++`):** Zero external `libc++_shared.so` dependency (`NEEDED`: `libm.so`, `libdl.so`, `libc.so` only).
- **16KB Page-Size Ready:** Compiled with `-Wl,-z,max-page-size=16384` and 16,384-byte `.so` ZIP alignment for Android 15–17 devices.
- **Android 14+ Receiver Compliance:** Uses `Context.RECEIVER_EXPORTED` on API 33+.
- **Recent Apps Switching:** `android:excludeFromRecents="false"` with `singleTask` preserves scroll/page state seamlessly.

---

## Build from Source (Termux / On-Device)

```bash
pkg install clang openjdk-17 aapt2 d8 apksigner
git clone https://github.com/madh3swaran/WMHome.git
cd WMHome
chmod +x build.sh
./build.sh
```

Output APK: `dist/WMHome-Build1.apk`

---

## Developer & License

- **Developer:** `madh3swaran`
- **Telegram Bridge ID:** [@madh3swaran](https://t.me/madh3swaran)
- **GitHub:** [github.com/madh3swaran](https://github.com/madh3swaran)
- **Inspired By:** Microsoft Windows Phone 8.1 Metro UI & Windows 10 Mobile / 10X
- **License:** [MIT License](LICENSE)
