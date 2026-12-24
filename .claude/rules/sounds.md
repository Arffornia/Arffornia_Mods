---
paths:
  - "src/main/java/fr/thegostsniperfr/arffornia/sound/**"
  - "src/main/java/fr/thegostsniperfr/arffornia/client/sound/**"
  - "src/main/java/fr/thegostsniperfr/arffornia/client/rocket/Rocket{Cues,Sounds}.java"
  - "src/main/resources/assets/arffornia/sounds.json"
  - "src/main/resources/assets/arffornia/sounds/**"
---

# Sounds

- The files come from Arffornia_Assets `sounds/` (`tools/sounds`, synthesised, CC BY 4.0): change them there, then copy the
  `.ogg` and the entry of `sounds.json`. The great wheel and the bell vat have theirs ready there, for when they are in the game.
- Mono, never `"stream": true` (a streamed loop has a gap), category `BLOCKS`, a subtitle in both languages except a layer
  laid over another sound. `SoundFilesTest` checks all of it, and that no file or entry is left over.
- Nothing loops when nothing works. A loop is a `FadingSound`, which asks each tick how loud it should be and ends at zero;
  a machine at rest is heard once every 20 to 45 seconds, not in a loop (`MachineCycle`).
- The client plays everything but the quay's clunk, from the state it already has: `RocketCues` reads the flight's own
  `RocketMotion.Timing` and pose, `MachineSounds` reads `MultiblockMachineBlockEntity.working()`. No packet is added.
- `MachineSounds` holds how long after the start each working loop begins, so that its knocks fall with the model's
  `working` clip. A change of clip length changes them, and the file in Arffornia_Assets.
