---
paths:
  - "earlywindow/**"
  - "src/main/java/fr/thegostsniperfr/arffornia/client/screen/title/**"
---

# Early loading window (spec 007)

- `earlywindow/` is a Gradle subproject with its own jar `arffornia-earlywindow.jar`: an FML `ImmediateWindowProvider` (`earlyWindowProvider = "arffornia"` in `config/fml.toml`) loaded on the SERVICE layer before Minecraft; no Minecraft classes. The factory line is drawn live every frame (`EarlyFactory`, `FactoryScene`) from layers baked by Arffornia_Assets `node early/scene.mjs` (`out/scene/early/` -> `arffornia_earlywindow/factory/`): a still, sprites, mattes and per-element motion that loops on its own period, so it has no seam. The other PNG layers come from `node early/window-line.mjs` (`out/early/`). The provider paints every 16 ms (FML: 50 ms) and sizes its framebuffer to the window, up to 4x.
- Motion (what a player sees, at 4K): `xvfb-run -a -s "-screen 0 3840x2160x24" ./gradlew :earlywindow:motionTest -Pmotion=3840x2160` and `./gradlew runClientMotion` (`run/screens/config/fml.toml` window 3840x2160; GUI scale `-Darffornia.screens.motionGui`) write paint/frame timings and 7 s of frames at 30 fps to `earlywindow/build/motion/` and `build/motion/`.
- The early window extends FML 4.0.x `DisplayWindow` and replaces private fields by reflection (no theming API on 1.21.1).
  `ArfforniaEarlyWindowTest` fails when those fields move; after any NeoForge bump run
  `xvfb-run -a ./gradlew :earlywindow:visualTest` and look at `earlywindow/build/screens/`.
