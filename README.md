# Liquid Glass Launcher

A translucent, borderless **Liquid Glass Android Launcher** featuring zero-background floating glass icons, multi-layer depth wallpapers with a giant glass depth clock, living icon animations, and water-drop scroll transitions.

> Designed for universal Android compatibility (**Android 7.0 – 16**, `minSdk 24` / `targetSdk 35`), including **Google Pixel 10a** (120Hz + GPU AGSL water-drop shader) and **Realme C83**.

## Previews

| Home Screen (Depth Clock + Cutout) | 36 Borderless Liquid Glass Icons |
| :---: | :---: |
| ![Home Screen Preview](docs/preview_home.png) | ![Liquid Glass Icon Pack](docs/preview_icons.png) |

## Features

- **Borderless Translucent Glass Icons (All Apps):** 36 handcrafted overlapping acrylic glass icons + real-time universal `LiquidGlassIconEngine` that extracts `AdaptiveIconDrawable` foregrounds, flood-fill strips solid/white outer backgrounds, and applies distance-field bevel rims, 3D slab thickness, and glossy specular sheen to **every** system and installed app — with no background box.
- **No App Drawer:** Every installed app appears directly on paginated home screens and the floating transparent glass Dock. Swipe up/down or tap Search for instant filtering.
- **Depth Wallpaper & Depth Clock:** 5 built-in HD depth scenes (`Liquid Sphere`, `Aurora Peaks`, `Sunset Dunes`, `Emerald Drop`, `Prism Lotus`) with foreground cutout layers occluding the giant glass clock + tilt parallax. Supports custom gallery photos.
- **Live Icon Animations:** Staggered floating/breathing modes (`Off`, `Subtle`, `Liquid Alive`, `Wave Dance`), moving diagonal specular shimmer glint, and jelly spring touch bounce.
- **Water-Drop Scroll & Transitions:** 4 scroll effects (`Water Drop`, `Bubble`, `Hydro Wave`, `Lens`), expanding touch ripple rings + droplets, and **Android 13+ GPU AGSL refraction shaders** (with smooth Canvas fallback on older Android).
- **Liquid Glass Customization Studio:** Full settings panel for grid size, icon size, glass opacity/vibrancy/rim, animation speed, clock style/size/offset/24h, dock density, sort order, hidden apps, and one-tap default launcher setup.

## Download APK

**[⬇️ Download LiquidGlassLauncher.apk (v1.0.0 • 4.7 MB)](https://github.com/nischaymagre28-commits/LiquidGlassLauncher-Depth/raw/main/dist/LiquidGlassLauncher.apk)**

- Signed release APK (APK Signature Scheme v2 verified)
- Compatible with **Android 7.0 – 16** (`minSdk 24`, `targetSdk 35`) — **Google Pixel 10a**, **Realme C83**, and all Android mobiles
- Install → Open **Liquid Glass** → Tap **Settings** droplet (top-right) → **Set as Default Home Launcher**

## Building from Source

```bash
# Requires JDK 17/21, Gradle 8.8, and Android SDK Platform 35
gradle assembleRelease
```

To sign with your own release keystore:

```bash
export LG_KEYSTORE_PATH=/path/to/your.jks
export LG_STORE_PASSWORD=your_store_password
export LG_KEY_ALIAS=your_alias
export LG_KEY_PASSWORD=your_key_password
gradle assembleRelease
```

## License

MIT
