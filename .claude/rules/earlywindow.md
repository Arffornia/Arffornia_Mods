---
paths:
  - "earlywindow/**"
  - "src/main/java/fr/thegostsniperfr/arffornia/client/screen/title/**"
---

# Early loading window (spec 007)

- `earlywindow/` is a Gradle subproject with its own jar `arffornia-earlywindow.jar`: an FML `ImmediateWindowProvider` (`earlyWindowProvider = "arffornia"` in `config/fml.toml`) loaded on the SERVICE layer before Minecraft; no Minecraft classes. It is the title screen before its menu: `TitleScenery` (place, veil, brand, blocks) with `TitlePen`, `TitleLayout`, `SplashLayout` and `TitleArt` are Minecraft-free files of `client/screen/title/` that `earlywindow/build.gradle` copies into this jar under its own package (`titleSources`), with the menu's place pictures and fonts (`processResources`). Change the look there, once, for both; never add a Minecraft import to those files. `EarlyPen` draws them with FML's shader and FreeType glyphs (stb gives other letter widths: texts look double in the fade), `TitleCanvas` with Minecraft's.
- Hand-over: `EarlyOptions` reads the place (`config/arffornia-client.toml`), the language, the panorama speed and the splash option before Minecraft; the framebuffer has the window's own size (also after a resize or full screen); the system property `arffornia.earlywindow.start` gives the title screen the same clock, so sway, smoke and strips go on. `ArfTitleScreen` decodes its pictures and sets `arffornia.earlywindow.ready` (the plate says "Ready" and leaves) when it is set, a second before NeoForge's overlay starts to fade, and draws without the overlay's fading colour; `LoadingOverlayFadeMixin` keeps NeoForge's black bar off the window, else the fade dips to 75 % brightness. The framebuffer's alpha must stay 1 (`EarlyPen.blend`): the overlay blends with it. A missing picture leaves the night background, the brand and the progress plate. Work on the paint thread goes through `inTurn`: Minecraft takes the GL context in `setupMinecraftWindow`, and a late paint crashed the driver. Everything is freed in `close()`.
- Motion (what a player sees, at 4K): `xvfb-run -a -s "-screen 0 3840x2160x24" ./gradlew :earlywindow:motionTest -Pmotion=3840x2160` and `./gradlew runClientMotion` (`run/screens/config/fml.toml` window 3840x2160; GUI scale `-Darffornia.screens.motionGui`) write paint/frame timings and 7 s of frames at 30 fps to `earlywindow/build/motion/` and `build/motion/`.
- The early window extends FML 4.0.x `DisplayWindow` and replaces private fields by reflection (no theming API on 1.21.1).
  `ArfforniaEarlyWindowTest` fails when those fields move; after any NeoForge bump run
  `xvfb-run -a -s "-screen 0 1920x1080x24" ./gradlew :earlywindow:visualTest` (`-PearlySize=854x480 -PearlyPlace=MILL`) and look at `earlywindow/build/screens/`.
