# OneFlow Launcher

A lightweight, native Kotlin Android home screen launcher inspired by **One UI** squircle icons, spring physics, and bottom-reachable ergonomics. Tuned for smooth 60fps performance on **Tecno Camon 15 (CD7, Helio P22, Android 10)** and 120Hz fluidity on **Redmi Note 14 5G**.

## Features

- **One UI Squircle Icon Engine**: Mathematical superellipse (`n = 4.2`) adaptive icon masking with smart edge-color extraction plus built-in modern vector icons for core system apps.
- **Fluid App Open & Home-Return Animations**: Instant `<100ms` tactile press squish, `ActivityOptions.makeClipRevealAnimation` launch expansion from exact icon bounds, and a spring home-return transition on `onResume()`.
- **Dual App Drawer**: Switch between **One UI Horizontal Pages** and **Vertical Scroll Grid** in Settings, paired with a bottom-anchored one-handed search bar.
- **Pop-up Large Folders**: Pre-grouped smart folders (*Google*, *Social*, *Media*, *Tools*) with 2x2 squircle previews and spring-animated glass popups.
- **Double-Tap to Sleep**: Lock the screen by double-tapping empty home space using the bundled `OneFlowAccessibilityService` (Android 9+, no root required).
- **Swipe-Down for Notifications** & **Swipe-Up for App Drawer**.

## Building the APK via GitHub Actions (Recommended)

1. Create a new GitHub repository and push all files in this folder.
2. Open the **Actions** tab and run **Build OneFlow Launcher APK** (or push to `main`).
3. Download **OneFlowLauncher-debug-apk** from the workflow run artifacts.

## Installing via ADB

```bash
adb install -r app-debug.apk
```

After installing:
1. Press the Home button and select **OneFlow Launcher** (or open Launcher Settings -> **Set as Default Launcher**).
2. To enable **Double-Tap to Sleep**, open Launcher Settings -> **Double-Tap to Sleep** and turn on **OneFlow Screen Lock** in Android Accessibility settings.
