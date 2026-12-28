---
paths:
  - "src/main/java/fr/thegostsniperfr/arffornia/machine/**"
  - "src/main/java/fr/thegostsniperfr/arffornia/multiblock/**"
  - "src/main/java/fr/thegostsniperfr/arffornia/block/**"
  - "src/main/java/fr/thegostsniperfr/arffornia/client/multiblock/**"
  - "src/main/java/fr/thegostsniperfr/arffornia/client/accelerator/**"
  - "src/main/java/fr/thegostsniperfr/arffornia/client/heliostat/**"
  - "src/main/java/fr/thegostsniperfr/arffornia/scene/PerfScenario.java"
  - "src/main/java/fr/thegostsniperfr/arffornia/gametest/PerfBenchmark.java"
  - "src/main/resources/assets/arffornia/geo/**"
  - "tools/perf/**"
  - "src/main/java/fr/thegostsniperfr/arffornia/rocket/**"
  - "src/main/java/fr/thegostsniperfr/arffornia/client/rocket/**"
---

# Performance budgets and pipeline (spec 032)

- `make perf`: headless benchmark (`gametest/PerfBenchmark`, run `perfServer`, template namespace `arffornia_perf` so
  `make gametest` never runs it). It builds `scene/PerfScenario` (50 Smelters, 4 Tunnel Kilns, 2 Settling Tanks, a
  Heliostat Field, a running 3x octagon accelerator ring, a finished Space Elevator) beside a player on an in-memory
  connection, and writes `build/perf/server.json`: MSPT (baseline vs loaded), per block entity type us/tick (NeoForge
  `TimeTracker`), clientbound bytes per packet kind, masters working. The GameTest server runs ticks back to back, so
  MSPT is work time, not wall time. Then `tools/perf/check.py` gates it against `tools/perf/budgets.json` (CI scales
  time budgets by `ci_time_factor`). Workflow `perf.yml`: every PR, main and nightly.
- `make perf-client` (local, needs the NVIDIA GLX): `make scene SCENE=perf` on a headless weston through
  `tools/perf/gpu-run.sh`, render distance 12, four `_fps` views; `build/perf/client.json`.
- `make perf-models`: cube and bone budgets for `geo/block/<id>` (world), `geo/block/lod/<id>` (distance LOD, at most
  30 % of the world model) and `geo/gui/<id>` (GUI cutaway, drawn only by screens: `geo/gui/` named in Java outside
  `client/screen/` fails, and a model with `gui` in its path outside `geo/gui/` fails).
- `make perf-textures`: memory of every picture of ours, faces of every model, computed from the files (nothing measured).
- The block atlas takes every picture under `textures/block/`. A GeckoLib machine skin and its glow mask are not drawn
  from it: list a new machine in `assets/minecraft/atlases/blocks.json`. The glow layer draws only the cubes with a lit
  pixel (`GlowingCubes`).
- A new ticking block entity type needs a budget entry, or the gate fails. A budget is raised only in a PR that says
  why. A known problem gets a waiver (a ratchet with its issue), never a raised budget.
- Rules: parts never tick; masters sleep when idle; no `getBlockEntity`/`getBlockState` on a position not proven
  loaded (`isLoaded`; a server read of an unloaded chunk loads it on the main thread); capabilities through
  `BlockCapabilityCache`; recipe lookups cached; sync only state changes, never the parts list; no allocation per
  tick or per frame in renderers; render box cached and sized to the structure; `shouldRender` from
  `MachineDetail.isInView` (a formed machine's parts are invisible: past it there is a hole).
- Distance tiers of a formed machine (`MachineDetail`): every frame to 32 blocks, a look kept for 2 ticks to 64, for 20
  ticks beyond, replayed from `MachineRecordings`. New renderers put what they draw in `drawFormed` or `contents`, not
  `render`. Faces turned away are left out, except from below the floor and under a shader pack (its shadows need them), so a machine skin has
  no transparent pixel and its model no flat cube (`GlowingCubesTest`).
- Rocket: the server stores only the lever's tick, clients compute the pose from the world clock. Two static buffers per
  level of site, one matrix per moving bone, smoke as one instanced draw. Time it with `make scene-gpu SCENE=rocket_fps`
  (`SCENE_WIDTH`/`SCENE_HEIGHT` for other sizes); players run `/arffornia bench rocket`.
