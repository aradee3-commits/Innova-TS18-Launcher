# Innova TS18 Launcher v0.6.0
Full-height left map, neon glass panels, left-side settings, three compact shortcuts on right (all apps and two favorites), clock, Toyota badge, music, and Android Auto app shortcut. Accent color is configurable from settings only. Image import and local persistence remain supported; bundled assets named default_wallpaper.jpg and default_toyota.png override procedural defaults when present.
Embedded map is OpenStreetMap via osmdroid 6.1.20, with attribution, foreground optional location, internet tile requests and cache. Balady+ opens as a separate installed app (both known package IDs supported); its internal map and route are not embedded. No Google Cloud billing or API key. See https://operations.osmfoundation.org/policies/tiles/. Tile service receives IP and viewed area. No speed or vehicle sensor values are simulated.
Build via Actions → Build Android APK → Artifacts. Debug APK signing may differ across builds. Test while parked with owner's approval and qualified installer, check factory functions and restore factory Home if necessary. No root or firmware modifications. This version has not been physically tested.

V0.5.1 resets Paint opacity before gradients, uses opaque dark glass fill, layered highlights, accent-colored ribbons and a circular play control. Visual fidelity remains unverified on the physical screen.

## PNG skin
V0.6.0 loads `app/src/main/assets/neon_overlay.png` (1280x720 RGBA). The live map is below the transparent window; clock, media, logo, and app controls are independent views above the skin. The green/cyan pixels are hue shifted to the selected accent while preserving luminance (HSV value), alpha, and low-saturation highlights. Other photos, map and icons are not tinted. If the PNG is absent, an older programmatic panel fallback is used. Upload the exact supplied PNG to enable the new skin. Physical rendering has not been verified.

## V0.6.1
Full-screen paginated app drawer (4 columns × 2 rows) with large app icons and labels; also used to select favorites. Phone projection shortcut automatically tries a saved app or detects a compatible installed TLink/ZLink or similar vendor app by its launcher label/package, preferring system apps. It does not activate a license, install projection services, or establish a connection itself; the vendor app handles these. Normal tap never opens an app list if detection fails. Manual override remains in settings. Configure/test only while parked.

## V0.6.2
App drawer pages change by horizontal swipes (left for next, right for previous), with noninteractive page indicators instead of arrow buttons. Touch interception cancels tile taps during a horizontal swipe. Google Maps becomes the external navigation app on first launch after upgrade; later manual choices are retained. The shortcut label is فتح خرائط. The live embedded map remains OpenStreetMap, not Google Maps. Test the interaction while parked.
