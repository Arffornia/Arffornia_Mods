---
paths:
  - "src/main/java/fr/thegostsniperfr/arffornia/machine/**"
  - "src/main/java/fr/thegostsniperfr/arffornia/multiblock/**"
  - "src/main/java/fr/thegostsniperfr/arffornia/block/spaceelevator/**"
  - "src/main/java/fr/thegostsniperfr/arffornia/block/entity/SpaceElevatorBlockEntity.java"
  - "src/main/java/fr/thegostsniperfr/arffornia/client/accelerator/**"
  - "src/main/java/fr/thegostsniperfr/arffornia/client/heliostat/**"
  - "src/main/java/fr/thegostsniperfr/arffornia/client/multiblock/**"
  - "src/main/resources/assets/arffornia/geo/**"
  - "src/main/resources/assets/arffornia/animations/**"
  - "src/main/resources/data/arffornia/data_maps/**"
  - "src/main/resources/data/arffornia/structure/**"
---

# Machines, multiblocks, heliostat and particle accelerator (spec 022)

- Multiblock definitions declare either `structure` (a fixed NBT template) or a rule-based `shape` dispatched by `type`
  (`MultiblockShapes`: `arffornia:cuboid`, a box of frame blocks between min and max width x height x depth, hollow
  or solid, with port counts per `PortKind` and optional `windows` (glass) inside a face, see `CuboidShape`; `arffornia:linked_units`, 2..n copies of a fixed unit
  whose trigger touches link blocks running level from the hub, see `LinkedUnitsShape`, used by the Alloy Furnace).
  Rule failures reach the player through `MultiblockShape.problem`; the hologram shows the smallest valid box and the
  ports still needed, or what each linked unit lacks plus the units still needed for the minimum.
  `MultiblockPlan` is the one plan of a structure, computed from `shape.missing()` around a lone trigger: a new shape
  must give a plan that forms (`MultiblockPlanGameTests`) and implement `choice` and `sizes`. The hologram follows one
  trigger at a time (`HologramTarget`), lowest layer first, while the player holds the Wrench or a block of the plan,
  for 12 s after, or for 30 s after a right-click, which also places a block (below) or prints `Multiblocks.status` unless the hologram
  already says it on that controller (too low, complete). Over the machine stands one plate (`BuildSign`), drawn on the HUD at the projected
  point so its text stays sharp: full up to 6 blocks, shorter to 12, name and count to 24. It counts blocks by type from `BuildProgress.remaining()`
  (a substitute counts as the block the plan asks for; `PartChoice.candidates()` is the one list of what a player may gather for a place, without gas ports and substitutes that have a limit) and outlines the place the key hint is about (`BuildStep`): the one in sight, else `BuildProgress.suggestion()`. Look at every state with
  `make scene SCENE=guide_labels`. Every definition has a sheet (`client/guide/MachineSheetScreen`,
  model `multiblock/MachineSheet`, 3D in `client/multiblock/PlanView`, shared with the JEI page): a new machine needs no screen, only
  `gui.arffornia.guide.about.<id>` (`MachineSheetTextsTest`), and if the general words do not fit, `.connect.<id>.<port>` and `.port.<id>.<port>`; pictures
  `textures/gui/machine/<id>_<px>.png` are optional. Its recipes are JEI's own cards (`client/jei/RecipeCard`, `JeiLookup`), so a machine type also goes in the list of
  `ArfforniaJeiPlugin.registerCategories`. Look at it with
  `make gui-lint GRADLE_ARGS=-PguiLintOnly=machine_sheet` (and `=pin_`). The guide offers a machine only if it is of use in the pack (`MachineWork.useful`: a loaded recipe makes its controller and it has a recipe to run, or its block `worksWithoutRecipes`), if the player has or had its controller, or in creative; the Connect tab shows its first recipe (`MachineWork.first`). Its list can be pinned to the HUD (`client/guide/PinnedList`, blocks or
  `Materials`: the plan's and this mod's blocks taken apart, whole crafts) and follows the last controller of that machine looked at. Chests count
  only from `ChestMemory`: what the client saw in the chests the player opened, 32 blocks and 10 minutes at most. Never ask the server what a chest holds: it cannot tell whether the player could open it. Using a controller builds: `GuidedBuild` places one block of the lowest free layer per use, through the item's own placement (`ItemStack.useOn`), so claims and every other mod answer as for a hand; there is no packet, and it must stay so (`GuidedBuildGameTests`). Every part of a plan drops itself when broken by hand. The plan faces where its controller faces,
  never the player, whatever blocks stand around it (a cuboid whose connected blocks put the controller in one side face takes that front; a structure built another way and one block short keeps its own); a kiln's controller shows its crucible's plan but never forms it (`Multiblocks.planTrigger`). `Formation.units` is stored on the master (`units()`), and
  `MachineBlockEntity.craftTicks` lets a machine scale recipe time with it. GameTests: `CuboidMultiblockGameTests`,
  `AlloyFurnaceGameTests` (13x5x13 `platform_wide` template).
  A port has a front (`PortBlock.FACING`, towards the player who placed it, on a side no full block covers; the kinetic one goes by Create's axis) that is only its look: matching compares blocks, never states,
  and a port works from the same sides whatever its front. Every shown structure turns its ports outwards (`PortBlock.turnedOutwards`). The
  kinetic port keeps Create's `axis` and adds `reversed`, so a port saved before it had a front keeps its shaft (`PortFrontGameTests`).
  Fluid ports (`fluid_input`, `fluid_output`) reach `MultiblockMachineBlockEntity.fluidView`. A master refuses a
  definition past its code caps in `MultiblockMasterBlock.checkShape` (spec 022 caps rule). The Settling Tank
  (`machine/settling/`, `SettlingTankGameTests`, 12x11x12 `platform_tank`) sizes its tank from the interior volume.
- Spec 028 (`FirstMaterialsGameTests`): a template or a linked unit may list `substitutes` (`Substitute`: other blocks
  accepted where the pattern has `block`, optionally only on one `layer` and at most `max` times; synced to the
  hologram). Every Alloy Furnace kiln takes `arffornia:firebox` (`PortKind.FIREBOX`) at the energy port. The tier-0
  Smelter (Mods#216) is coal-fired and laid out like its model (`SMELTER_LAYERS`): a firebox at the foot of the front
  (or a kinetic input port), the item output port low in the middle of the tap side, the item input port in the middle
  of the top layer sunk in the crown (a hopper on top feeds ore), no energy port; the kilns keep the earlier layout (`KILN_LAYERS`). A Smelter saved without
  `layout` 2 predates it: it idles until a player is within 32 blocks, then comes apart like a broken controller,
  dropping its items and fuel (its tank is lost) in front of them; it keeps no `layout` while it waits;
  a structure with fireboxes keeps one fuel slot (`MultiblockMachineBlockEntity.fuel`, filled by hand or through any
  firebox) and burns it at the vanilla rate when its FE buffer cannot pay (`MachineBlockEntity.drawPower`); a lit item burns down even when nothing is crafted, as in a furnace. The
  Smelter (`SmelterBlockEntity`, 3 inputs) takes one fluid output port in a middle-layer brick: a 4,000 mB tank for
  recipe `fluid_results`; without it such a recipe waits (`NO_FLUID_PORT`). A port part fills or empties a held bucket.
  Recipes with `fluid_ingredients` run only on a machine with a fluid input (`MachineBlockEntity.fluidInput`): checked
  when the recipe is picked (same-fluid ingredients add up), drained at commit with the items. The Assembler tank
  takes only fluids its recipes use. The Assembler (`machine/assembler/`, Mods#207,
  `AssemblerGameTests`) is a 5x2x3 template (`ASSEMBLER_LAYERS`) laid out like its model, with a 4,000 mB input tank behind
  its fluid input port. `AssemblerRenderer` lays the real items of the craft on the model's empty bones `item_slot_0..2` and
  `item_out` (synced as `shownInputs`, `shownResult`, `shownOutput`) and draws an energy port in the firebox's place; the
  chimneys stand one block above the structure. A structure whose blocks move raises `layoutVersion()`: a machine saved
  with a lower one comes apart as the old Smelter does.
  The kinetic input port (`compat/create/`, registered only when Create is loaded; data names it through
  `neoforge:mod_loaded` or lenient ids; its recipe and loot table are hand-written in `src/main/resources` because
  datagen runs without Create; immovable: `PushReaction.BLOCK` and `create:non_movable`) is a third drive at every energy port position (and in the Smelter's firebox hatch): a Create kinetic block that stays
  in place when its structure forms (`FormsInPlace`) and powers crafts while it turns at 32 RPM or more (`KineticDrive`,
  4 SU per RPM). Power order: rotation, FE, fuel. The machine screen shows a fuel slot under a flame when the structure
  has fireboxes and a tank gauge for the fluid input or output (`MachineMenu.writeOpenData` flags).
  The gas ports (`compat/mekanism/`, spec 035, registered only when Mekanism is loaded, data named as for Create) fit where a fluid
  port does: beside them in the Settling Tank, in place of the fluid input port in the Assembler and the Injector, in place of a middle-layer
  brick in the Smelter. A machine has one 4,000 mB tank, the `gas_tank` attachment of its master block, filled by the input port and
  drained by the output port, by hand from either; radioactive chemicals are refused. No recipe uses gas yet. The models of the
  formed Smelter and Assembler do not draw a gas port. GameTests: `GasPortGameTests`, through `MekanismTestSupport`.
  `arffornia:line` (`LineShape`): an entry, a straight run of 3x3 casing rings around an open centre (windows allowed
  in segment rings), then an exit block; ports sit in the end rings. The Tunnel Kiln (`machine/tunnel/`,
  `TunnelKilnGameTests`, 7x6x30 `platform_tunnel`) runs single-ingredient `arffornia:machine` recipes: each lot stays
  its recipe time inside, one lot per segment, and the kiln pauses unless every chunk it spans is block-ticking.
  Rule-based shapes reach the client through `MultiblockShapes.STREAM_CODEC`.
- Heliostat Field (spec 022, `machine/heliostat/`): free-placed `heliostat_mirror` blocks (no ticker) linked with the
  Wrench (mirror, then `heliostat_receiver`; pending link in the `wrench_link` data component). Only the receiver
  ticks, once per second: it rechecks one mirror (`MirrorCheck`: loaded, within 16 blocks, `canSeeSky`, clear line,
  at most 17 block reads), reads sun and weather from `SkyConditions` (one computation per level per second) and caps
  heat with `HeliostatMath.cappedHeat`. Water in, `arffornia:steam` (`c:steam`) out, pushed to neighbours; the
  `steam_turbine` burns it into FE. Balance numbers are in the `arffornia:machine_stats` block data map
  (`MachineStat` holds each default and code cap; a value above the cap is rejected). `ReceiverRenderer` draws every
  mirror head of a field. GameTests: `HeliostatFieldGameTests` (35x10x35 `platform_field`; time and weather tests run
  in their own batches), `SteamTurbineGameTests`.
- Particle Accelerator ring (spec 022 items 5-6, `machine/accelerator/`): the Injector (`injector_controller` in a
  3x3x3 template, master `particle_injector`) holds the only copy of its ring: pylons in beam order, linked segments,
  each segment's last `RingValidator.checkSegment` (length 4-24, clear line, at most 24 block reads, unloaded cells are
  never read and make it unknown), a ring id and a generation. `RingValidator.evaluate` judges the ring from those
  cached checks without world reads (closed, level +-2, bend per Mk 45/60/90 and 45 at the Injector, 4-64 pylons,
  48 blocks, 128-block span, 16 boosters, `min(12, L/40)` detectors one per segment, energy ceiling clamped to
  `energy_cap`). Pylons (`accelerator_pylon_mk1..3`, three blocks, block entity on the head, no ticker) and detectors
  (`spectrometer`, 5x5x5 with the core on the beam) never tick. `AcceleratorRings` (SavedData) indexes every ring so a
  pylon belongs to one ring even while its Injector is unloaded; `NeighborNotifyEvent` on a segment's line or a broken
  pylon reaches the Injector at once, or waits there as a notice it reads when it loads. Wrench: Injector, then each
  pylon, then the Injector closes the ring; a ring pylon then a free pylon re-routes; two neighbours again unlink; sneak
  on a pylon opens `PylonScreen` (role, boost, colour, unlink; checked by `PylonConfig.apply`), sneak on the Injector
  lists the ring's problems. `InjectorRenderer` draws the guide beams. GameTests: `AcceleratorRingGameTests`
  (72x8x40 `platform_ring`).
- Particle Accelerator run (spec 022 item 7): `arffornia:accelerator` recipes (`AcceleratorRecipe`: items, optional
  fluid, `detector` block id, `energy`, `focus`, results, stage) from the website datapack, shown in JEI. The Injector
  (2 item slots, an 8000 mB tank behind the fluid port, FE) runs OPEN -> READY -> SPIN_UP -> COLLIDING -> DUMP/BEAM_LOSS:
  it starts by itself on the first recipe (by id) the ring can run, gains `boost levels x booster_gain x min(1, L/L_ref)`
  per lap of `L/64` s, draws `booster_fe_per_tick` per boost level, and collides once per detector every 20 ticks,
  taking inputs and giving results in one step. A redstone signal or empty inputs dump the beam (half its energy is
  kept); lost power, overheating (boost levels over `free_boost_levels + coolers x cooler_capacity`) or a broken ring
  lose it: `BeamLoss` breaks the first block within `beam_loss_range` (code cap 16) as the ring's owner, never
  unbreakable or accelerator blocks, never in unloaded chunks, then 30 s cool-down. The run reads no pylon; a detector
  in an unloaded chunk idles. Detectors: Spectrometer, Calorimeter, Quantum Trap, Void Analyser (same 5x5x5 shell).
  GameTests: `AcceleratorRunGameTests`.
- Particle Accelerator FX (spec 022 item 8, `client/accelerator/`): client-only, animated from the Injector's state
  sync (`InjectorBlockEntity.BeamView`: run state and its start tick, the recipe's detector for the beam colour, the
  spin-up end tick, the ring's detectors, where a lost beam left and ended); nothing is sent per tick. `BeamFx` is pure
  geometry (beam by stage colour, spin-up pulse, collision flash/arcs, event display, loss flare, cool-down) drawn
  through `BeamBrush` into `AcceleratorRenderTypes` (additive `GLOW`, alpha-blended `SOOT`); `BeamEffects` adds sparks
  and sounds once per event, scaled by the particle setting and capped at 160 particles per tick for all rings. Fades
  by distance (beam 96-176 blocks, detector FX 48-112). Cost: `BeamFxCostTest` (5 full rings), server tick budget in
  `AcceleratorRunGameTests`. Look at it with `make scene SCENE=accelerator_fx|accelerator_rings`; a `Shot` with
  `frames > 1` writes `name_00.png`... every 2 ticks (turn them into a GIF with ImageMagick).
- Formed multiblocks are drawn by GeckoLib (`MultiblockMachineRenderer`, required dependency, shipped by the pack): the
  master block's id names `geo/block/<id>.geo.json`, `animations/block/<id>.animation.json` and `textures/block/<id>.png`
  (+ `_glowmask`). They are exported by Arffornia_Assets `node tools/pix/geckolib.mjs <model> --name <id>` and copied in;
  never edit them by hand. `MachineClips` picks the clip from what the update tag syncs (`working`, `burning`, `blocked`,
  `fireboxes`): the mechanism goes `start`, `working`, `stop`, `idle` and always ends its cycle, or `jam`, `blocked` when the
  output is full; the fire is a controller of its own (`light`, `fire`, `die`, `cold`), registered last so it wins on shared
  bones. Steam puffs are `particle_effects` keys of the clip whose locator is `x y z` in the model. The bone `drive_firebox`
  is hidden when the structure has no firebox. A master block with `LIT` gives light while it is hot. Look at a model with
  `make scene SCENE=machine_smelter`. `make scene-gpu SCENE=first_open` writes the time of each frame of a first opening in `opening.txt`.
  A variable-size structure has no single model: the Alloy Furnace uses `BuiltBlocksRenderer`, which draws the blocks
  it was built from (channels molten while working, and
  the ports with `PortBlock.WORKING`, a state only this renderer sets: a port placed in the world never moves).
- Hand-placed blocks: walls of the same block join through the model loader `arffornia:connected` (`client/model/ConnectedModel`,
  5 tiles of 4 quarters). Models and textures are exported by Arffornia_Assets `node concepts/hand-blocks/v3/export.mjs` (`v4/export.mjs` for the
  energy and fluid ports and the Smelter and Assembler controllers) and copied in; never edit them by hand, except to drop a box without a
  face, which makes Minecraft refuse the model (`PortLooksTest`). The window of a controller plays from the moment it is placed, since most formed machines hide it; the Alloy Furnace draws its own blocks, through `MultiblockMachineBlockEntity.lookOf`: its Smelter controllers are `lit` and its firebox burns only while there is fire. `firebox_still.png` is the one texture drawn here by hand, without flames. Every face of a connected model needs a `cullface` (`ShippedConnectedModelsTest`). A block with a mechanism
  in front has a shape half a texel short (`FrontShape`) so the game lights the mechanism from outside: build it with `FrontShape.solid` and
  override the support shape and pathfinding, or it stops carrying torches and redstone (`PortFrontGameTests`). Look at them with `make scene SCENE=hand_blocks`, and with `SCENE=ports` for the ports in hand, by night and with pipes on formed machines.
- `minecraft:bricks`, the brick of the Smelter's plan, is redrawn to match the brick of the finished machines: four tiles picked at random
  (`assets/minecraft/blockstates/bricks.json`, `textures/block/bricks_1..3`). It changes every brick block of the game; brick stairs, slabs and walls
  use the first tile. Exported by Arffornia_Assets `node tools/pix/brick-block.mjs` and copied in. Look at both with `make scene SCENE=machine_brick`.
- Space Elevator (spec 025, amendment 2026-12-08, `block/spaceelevator/`): the kit (`SpaceElevatorItem`, recipe chest +
  4 iron + 4 copper ingots) places a controller facing the player plus the console above it; the tower stands behind
  it, 19x19 by 55 (`ElevatorLayout`, local x -9..9, y 0..54, z 0..18). The cells are the Arffornia_Assets model's
  collision: `python3 tools/elevator/layout.py <Assets>/concepts/pix/space_elevator/space_elevator.bbmodel` voxelises it
  (hoops and field rings swept through a turn) into `src/main/resources/arffornia/elevator/layout.txt`, the phase of a
  cell being the earliest of the bones in it (foundation: pads, legs, bay, deck to y 16; tower: mast, rails, hoops to
  51; crown: crown and spire to 54); re-run it when the model's shape changes. The capsule port (`CAPSULE_PORT`, local
  (9, 0, 9), west when the front faces south) takes from hoppers and pipes only what the goal and the next phase still
  miss (`CapsuleIntake`); the Noyau port (`NOYAU_PORT`, (-9, 0, 9), `NoyauPort`) takes the open stage's module items still
  missing and holds nothing. Threshold and module come from the website's state (`StageModule`), never from constants.
  What it took waits in the Elevator's NBT (`NoyauLedger`); `NoyauDeliveries` sends it through the progression outbox only
  once the chunks around the port and the feeding player's file are on the disk, and under one event id until answered:
  sending earlier would count items a crash gives back. Placement is refused (`SpaceElevatorItem.refusal`,
  red action bar) when the team already has one (`PlacedElevators`), a cell is not air or replaceable, or under 70 % of
  the base stands on sturdy ground (`ElevatorSite`); the client draws the whole tower as a green or red ghost while
  the kit is held (`client/multiblock/ElevatorPreview`). Three phases (`ElevatorPhases`: costs, `DELIVERY_PHASE`,
  `MODULE_PHASE`) are paid from the Elevator's storage with the Build button (`ServerboundBuildElevatorPacket`,
  `SpaceElevatorBlockEntity.buildNextPhase`) and raise `space_elevator_part_block` states (collision only: they draw
  nothing, their `look` model only serves the placement ghost and break particles); parts cannot be mined while their controller stands: the part block's hardness is -1 (what Create drills and
  other block breakers check), players mine the console and orphan parts at `MINING_HARDNESS` through
  `getDestroyProgress`, and `ElevatorPartGuard` cancels the break event (creative players). Breaking the controller
  removes the built phases and drops the kit plus every material paid. Machines break no state of the part block, the
  console and orphan parts included. Before a phase rises, `ElevatorClearance` moves every living entity or vehicle in its
  cells, with its riders, to the nearest safe standing spot up to 3 blocks outside the footprint (no liquid, fire,
  magma, cactus, berry bush, wither rose or powder snow); a water animal (fish, squid, dolphin) goes to the nearest
  water instead, and with none a wild one is removed while a named, bucketed or persistent one blocks the build. With no spot the build answers
  `OCCUPIED` and consumes nothing. An entity in a hole under the foundation is not moved. G2: deliveries open at `ElevatorPhases.DELIVERY_PHASE` (FOUNDATION); set it to
  `CROWN` to require the whole tower. Tutorial plots and sandbox progressions skip the site checks and count as fully
  built. `elevator_built` (with `phase`) is published on the `TriggerBus`; `team_has` takes `min_phase`; the bot solution
  is `build_elevator`. The controller draws the Arffornia_Assets model with GeckoLib
  (`client/multiblock/SpaceElevatorRenderer`): `python3 tools/elevator/import_model.py <Assets checkout>` exports and
  copies it (it re-sorts keyframes: GeckoLib plays them in file order), then re-run `layout.py` if the shape changed.
  `ElevatorModelParts` maps each top-level bone to its phase like `layout.py` (field rings stand with the tower, as
  their cells do). One controller plays `unpowered`,
  or `idle` once the crown stands (`isPowered`, which also gates the glow layer), blending 10 ticks; `LAUNCH_EVENT` and
  `STAGE_EVENT` (from `Progressions.stageOpened`) trigger `launch` and `stage_up_<n>`. `builtPhase()`, not `phase()`, decides what is drawn, so a
  tutorial plot draws no tower. The render box is `ElevatorLayout.renderBox`, the view distance the chunk render
  distance, and past 64 blocks the animation freezes (`freezeAnimation`). GameTests: `SpaceElevatorBuildGameTests`,
  `SpaceElevatorSafetyGameTests` (23x57x23 `platform_elevator`, written by `tools/elevator/platform.py`); screenshots: `make scene SCENE=elevator`.
