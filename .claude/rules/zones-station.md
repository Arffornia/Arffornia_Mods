---
paths:
  - "src/main/java/fr/thegostsniperfr/arffornia/scene/**"
  - "src/main/java/fr/thegostsniperfr/arffornia/client/scene/**"
  - "src/main/java/fr/thegostsniperfr/arffornia/zone/**"
  - "src/main/java/fr/thegostsniperfr/arffornia/station/**"
  - "src/main/java/fr/thegostsniperfr/arffornia/client/station/**"
  - "tools/build/**"
  - "tools/scene/**"
  - "tools/items/**"
  - "src/main/resources/data/arffornia/arffornia_zone/**"
  - "src/main/resources/data/arffornia/structure/zone/**"
  - "Makefile"
---

# Dev scenes, zones, station hub and tether

- Dev scene screenshots (on NixOS run everything through `nix develop -c`, the flake devShell carries JDK 21, xvfb-run and the X11/Mesa/OpenAL libraries GLFW needs): `nix develop -c make scene SCENE=smelter|alloy_furnace|alloy_craft|heliostat|settling_tank|tunnel_kiln|elevator|hand_blocks|hand_machines|all SCENE_OUT=<dir> SCENE_LANG=en_us|fr_fr` starts the dev client
  (this mod + its dev deps, WebGUI and Mekanism in `run/scene/mods`, not the full pack) under xvfb with
  `-Darffornia.scene`, creates a flat world, builds the scene the way a player would (`scene/SceneBuilder`: triggers,
  then the structure's own `missing()`, then the Wrench), shoots fixed angles (`client/scene/SceneRun`) and halts.
  The alloy recipes come from `tools/scene/recipe-pack`, a copy of the website datapack format loaded through the
  real `recipe-pack.zip` path. Look at every PNG before claiming a visual change works.
- Zones built by code (`tools/build`, rules in `tools/build/BUILD_RULES.md`): a zone file `tools/build/zones/<zone>.py`
  draws the build with the DSL (`dsl.py`: palette roles, `wall` with depth, `pillar`, `arch`, `roof_gable`, `roof_barrel`,
  paths, lamps, trees, text labels, slots, cameras). `make zone ZONE=<zone>` generates (auto-lighting until no monster can
  spawn), writes 48-block structure tiles to `data/arffornia/structure/zone/<zone>/` and the manifest
  `data/arffornia/arffornia_zone/<zone>.json` (spawn, slots, branches, cameras), the whole zone and one `.nbt` per module
  to `build/zones/<zone>/`, then runs `check.py` (light, hazards near spawn, walk distances, guide, landmark sightlines;
  exit 1 on P0). `python3 tools/build/plan.py <zone>` draws a top view without the game. The zone marks its footprint
  with `ground_at` (manifest `terrain`: ground top per column and a `blend` ring width); placement is terrain-aware
  (`zone/ZoneGround`, plan in the pure `GroundPlan`): it reads the terrain around the zone, clears the footprint (trees
  whose trunk stood there go whole), places the tiles, fills under the footprint down to the ground and grades the ring
  from the build's edge to the terrain (natural top blocks, rock where a step is 3+ blocks). `make zone-preview ZONE=<zone>`
  (`make spawn-preview` for the spawn) creates a vanilla world with real terrain (seed 20261208), picks a dry temperate
  site with about 12 blocks of relief, places the zone through `/arffornia zone place` and shoots the manifest cameras
  (lifted above the ground outside the footprint) into `build/<zone>-preview/` with `audit.txt` (the game's own
  dark-spawn count over the footprint). On a server (op 3):
  `/arffornia zone place arffornia:station <x y z> setspawn` (anchor = centre at walking level, so y = the local ground
  top + 1; sets the world spawn and spawn radius 0), `/arffornia zone slots arffornia:station <x y z>` lists where the gate, guide, arrival and crates go. In the
  station the four crate seats have a panel each (how the key is earned, how to use it, the key) in this order: streak, stage,
  vote on `crate`, legendary on `crate_featured`; whoever sets the crates must keep it.
- Station hub (`station/`, `zone/PlacedZones`): `/arffornia zone place <zone> <pos> setspawn` records the placement
  (SavedData: dimension, anchor, spawn, yaw, `ZoneManifest.protectedBox` = footprint widened by the blend ring, from
  `blend` blocks under the origin to the zone's top); `/arffornia zone forget <zone>` (op 3) removes it. Inside a
  recorded zone `StationGuards` refuse hostile spawns (`SpawnPlacementCheck`; spawn eggs and commands pass), cancel
  player damage but `/kill` and the void, and refuse breaking, placing, item use on blocks, explosions and mob
  griefing unless `arffornia.station.build` (op 2); the first refusal is told once in the action bar. `/station`
  (`arffornia.station.teleport`, everyone; not `/spawn`, which FTB Essentials owns in the pack) and the Station
  Compass's right-click run `StationTeleport`: config `station.warmupSeconds` 3 standing still (moving or damage
  cancels), `cooldownSeconds` 60, refused in the tutorial dimension, the manifest spawn and yaw of `station.zone`, the
  world spawn when none is recorded. First join gives `station.starterKit` (16 cooked beef) and the compass once
  (`arffornia:station` attachment) and turns the player to the station's spawn yaw, since vanilla joins facing south. The compass is a vanilla untracked lodestone target refreshed while carried; its
  32 frames and models come from `python3 tools/items/station_compass.py <minecraft client jar>`; the four crate keys from
  `crate_keys.py`, same argument. The first walk out
  of the station fires `station_left`, the field guide tip naming the compass and `/station` (HUB-08). GameTests:
  `StationGameTests`; screenshots: `nix develop -c make station-screens` (EN and FR into `build/station`).
- Living tether (`station/TetherLaunches`, `client/station/`): every `COMPLETED` milestone in the real world (hook in
  `ProgressionEventSender.milestoneCompleted`; sandbox ids never) queues a capsule launch (`LaunchQueue`: one every 80
  ticks, 8 waiting, extras dropped and logged at debug). Each launch is one `ClientboundCapsuleLaunchPacket` per player
  of the station's dimension within 256 blocks of the tether segment, label `<team> · <milestone>` in the recipient's
  language (FTB party name, else the player). The line comes from the manifest's `tether` (axis and track x/z, base and
  summit y, all relative to the anchor; `z.tether(...)` in `station.py`, the track is the slot up the south face) and
  `PlacedZones`; the manifest also carries the tether's block radius per height (`sections`) for the light wave. The
  client animates it alone (`CapsuleMotion`: 3 s constant-acceleration launch then cruise, 12 s rise, a 6-block light
  band travelling up the tether's faces with a 3 s trail, 1.5 s summit burst, label 4 s, fade 176-256 blocks;
  `TetherCapsules`: a 4-block hull riding 1.5 blocks outside the south track, additive light through `BeamBrush` and
  `AcceleratorRenderTypes.GLOW`, a no-depth `CapsuleRenderTypes.BLOOM` past 12 blocks so the halfway deck cannot hide
  it, the summit ring opening to 20 blocks over the crown with a beam pulse; light layers are drawn without fog, since
  the terrain fog cylinder counts height and swallows the summit from the spawn; sparks scaled by the particle
  setting, 3 capsules drawn at most).
  `/arffornia station launch [text]` (op 2) queues a test launch. Tests: `CapsuleMotionTest`, `LaunchQueueTest`,
  `TetherGameTests`. Look at it with `nix develop -c make capsule-preview` (frames from the `capsule_*` cameras, day and
  night, GIFs into `docs/station/capsule/`, render distance 12 and default fog).
