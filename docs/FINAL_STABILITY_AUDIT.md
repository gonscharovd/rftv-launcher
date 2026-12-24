# 0.9.46 stability and rendering audit

Base: 0.9.45 (tree 65ff26cf219fdc6318c0242533ce32aec5331fac). This is a bounded stability candidate, not a package-reclassification release.

## Concrete findings addressed

1. **Decoded bitmap memory, not compressed bytes.** Fixed sampling allowed a large JPEG header to request unbounded bitmap allocations even with RGB565 and a HTTP byte cap. The shared decode policy reads bounds before allocating, rejects nonsensical/extreme source metadata, and preserves the previous minimum sampling for regular bundled images. Full and screensaver targets are limited to 2,073,600 output pixels and edge 1920 (roughly 4 MiB RGB565 or 8 MiB ARGB8888 per decoded bitmap); picker is limited to 129,600 pixels and edge 480. A 1920×1080 bundled photo is still decoded 960×540 for Home and 480×270 for picker as before. 4K/8K sources may retain up to 1920×1080. Cache files use a single file descriptor for both passes. Narrow OOM recovery permits existing retry/fallback behavior.
2. **Redundant settings sidebar repaint.** Focus-loss and focus-gain callbacks used to recreate row background, icon background and tint for every navigation item; for a focus transition only old/new visual state changes. The per-surface paint cache compares focus, selection, theme and scale. It does not change DPAD direction, automatic section selection, focus restoration, or detail layout.
3. **Memory pressure.** Existing 4 MiB icon LRU now releases cached references on system low/critical/background trim callbacks without recycling bitmaps still attached to the live screen. Clock/date do not assign identical text on repeated 30-second ticks.

## Other reviewed paths

- MainActivity and screensaver lifecycle invalidate generation tokens; wallpaper/blur queued tasks use LatestTaskSlot and explicit ownership cleanup. Icon requests are de-duplicated and rejected after destroy or package replacement. Wallpaper writer is serial, so no newly found simultaneous cache-writer race.
- DPAD directional path moves focus/scroll only. Yellow mutation still needs actual dialog confirmation, current identity/roles/permissions and journaled rollback; no changes to package/ADB operation policies in this candidate.
- Package display reuses one complete PackageManager permission inventory and a fresh mutation preview. Nearby evidence is advisory; exact GREEN auto requires exact validated profile and strict checks. No new package-count heuristic.
- OTA hashes, package identity/signature, version and ABI validation all execute on a worker; staged package session is reverified immediately before writing. No changes to update security.
- App catalog PackageManager requests and weather repository refresh/cache invalidation run off UI. Existing bundled wallpapers, profile catalogues, resources and legacy ADB dependency retained; no confident unused runtime asset/dependency removal found.

## Verification and limitations

Local pure regression suite exercises wallpaper pixel sizing, picker/full source handling, navigation repaint memoization, task cancellation and pending bitmap ownership. An Android instrumentation test uses a real JPEG through both file and asset decode paths and malformed input. Full production source Kotlin verification uses available SDK/AIDL/R; Gradle build and Android instrumentation need CI because pinned AGP/SDK and unchanged legacy Kadb dependencies are not cached on this computer.

Physical mixed-use frame counters are diagnostic only, not an isolated benchmark. Compare identical controlled 045/046 workloads on the same TV: cold home/settings opening; 20 repeated sidebar DPAD moves; wallpaper picker scroll; back/home; record gfxinfo delta, PSS, visible focus and thumbnails. No universal performance percentage promised without controlled comparable measurement.
## Physical evidence: screensaver and contrast

0.9.45 controlled physical observation: approximately 1,400 additional frames in 28 s, 1,399 janky, followed by roughly 1,100/1,086 before dismissal. Code traced this to the 60-second clock translation animation started even on first rendering; 0.9.46 immediately snaps initial offset and retains 15-minute four-position burn-in mitigation using a maximum 350 ms transition on phase change. Both activity and DreamService cancel/reset on stop; unchanged minute text is not assigned. Confirm new idle frame delta on the same TV; do not call the mixed counters a verified general FPS improvement.

Physical screenshots 045-ux/09–10 show weak dark glyph contrast on the light dock over forest shadows; 11–12 show the light control center losing readable separation over dark photo. Runtime Dock surface now uses an opacity floor (light 200, dark original 170) independent of wallpaper; light control-center shell uses the existing readability floor 200. Shared palette tokens retain their original values; actual surface tests cover the composited black-photo contrast. No layout/size changes.