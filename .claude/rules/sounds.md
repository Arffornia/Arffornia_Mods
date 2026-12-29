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
- Mono, never `"stream": true` (a streamed loop has a gap), category `BLOCKS`, a subtitle in both languages; a layer laid over
  another sound shares its subtitle, which the game then shows once. `SoundFilesTest` checks all of it, and that no file or entry is left over.
- Nothing loops when nothing works. A loop is a `FadingSound`, which asks each tick how loud it should be and ends at zero;
  a machine at rest is heard once every 20 to 45 seconds, not in a loop (`MachineCycle`). Whatever lasts sinks to a background.
- The client plays everything but the quay's clunk, from the state it already has: `RocketCues` reads the flight's own
  `RocketMotion.Timing` and pose, `MachineSounds` reads `MultiblockMachineBlockEntity.working()`. No packet is added for them; a launch out of the view distance is
  heard through `FarLaunches`, which has its own news of the flight.
- `RocketHearing` decides when a flight's sound reaches the player: at once within 40 blocks, then 90 blocks a second, and with
  the picture in the guided view. Each cue plays once per flight. `FarSound` makes OpenAL take the highs away with the distance.
- `NearestFew` keeps the three nearest machines at work, together as loud as one. Raise `MachineSounds.MOST_AT_WORK` with care.
- `MachineSounds` holds how long after the start each working loop begins, so that its knocks fall with the model's
  `working` clip. A change of clip length changes them, and the file in Arffornia_Assets.
- `nix develop -c make scene-sound` plays a launch from 20 and from 150 blocks, the start of the guided view, the two machines
  and twenty of them, records what the game really plays without a sound in the speakers, and lists each sound with its time.
