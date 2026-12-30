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
  `make gui-lint GUI_LINT_ONLY=machine_sheet,pin_`. The guide offers a machine only if it is of use in the pack (`MachineWork.useful`: a loaded recipe makes its controller and it has a recipe to run, or its block `worksWithoutRecipes`), if the player has or had its controller, or in creative; the Connect tab shows its first recipe (`MachineWork.first`). Its list can be pinned to the HUD (`client/guide/PinnedList`, blocks or
  `Materials`: the plan's and this mod's blocks taken apart, whole crafts) and follows the last controller of that machine looked at. Chests count
  only from `ChestMemory`: what the client saw in the chests the player opened, 32 blocks and 10 minutes at most. Never ask the server what a chest holds: it cannot tell whether the player could open it. Using a controller builds: `GuidedBuild` places one block of the lowest free layer per use, through the item's own placement (`ItemStack.useOn`), so claims and every other mod answer as for a hand; there is no packet, and it must stay so (`GuidedBuildGameTests`). Every part of a plan drops itself when broken by hand. The plan faces where its controller faces,
  never the player, whatever blocks stand around it (a cuboid whose connected blocks put the controller in one side face takes that front; a structure built another way and one block short keeps its own); a kiln's controller shows its crucible's plan but never forms it (`Multiblocks.planTrigger`). `Formation.units` is stored on the master (`units()`), and
  `MachineBlockEntity.craftTicks` lets a machine scale recipe time with it. GameTests: `CuboidMultiblockGameTests`,
  `AlloyFurnaceGameTests` (13x5x13 `platform_wide` template).
  A port has a mouth (`PortMouth`, `PortBlock.FACING`, towards the player who placed it, on a side no full block covers; the kinetic one goes by Create's axis plus `reversed`),
  the only side a pipe, a hopper, a funnel or a shaft works through; matching compares blocks, never states. By hand (bucket, fuel, gas) a port works from any side.
  The property `every_side` is true only on a port saved before that rule (a missing property loads as the default, true): such a port keeps every side it had, and a formed part
  keeps its saved `sides`. So `defaultBlockState()` is an old port: build new ones with `PortBlock.of(kind, side)`. On forming, `Multiblocks.turnPorts` turns a new port to where the machine's
  model draws it (`MultiblockMasterBlock.modelledPorts`, `MultiblockShape.mouth`), else outwards; `MultiblockMachineRenderer` draws the ports the model does not have. The Wrench turns a loose
  port and opens or closes one side of a formed one; on a hopper, pipe or belt against a closed side it opens that side (`MultiblockPartBlockEntity.closedPortBeside`). The look-at plate is `PortSight`. GameTests: `PortFacesGameTests`; pictures: `make scene SCENE=port_faces`.
  Fluid ports (`fluid_input`, `fluid_output`) reach `MultiblockMachineBlockEntity.fluidView`. A master refuses a
  definition past its code caps in `MultiblockMasterBlock.checkShape` (spec 022 caps rule). The Settling Tank
  (`machine/settling/`, `SettlingTankGameTests`, 12x11x12 `platform_tank`) sizes its tank from the interior volume.
- What clients see of a formed machine: the layout (parts, original block, size) goes with `getUpdateTag` only, when the chunk is sent or the block changes.
  What changes while it works goes in `writeState`/`readState`, sent alone by `sendState()` once per tick at most. A new field of a machine goes there, never
  through `sendBlockUpdated`, which sends every part again. `MachineSyncGameTests` plays the client from the real packets (joins late, leaves, comes back).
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
  takes only fluids its recipes use. A player can lock the Assembler on one recipe
  (`RecipeSelection.LOCKABLE`, menu buttons from `MachineMenu.SET_RECIPE`, `MachineData.RECIPE`; both name a recipe by its
  place in `MachineRecipe.allOf`): it then waits for that recipe, its input slots take only its parts and keep a slot for each,
  and a leftover shows `EXTRA_ITEMS`. Without a lock the first recipe that fits runs. GameTests: `AssemblerRecipeLockGameTests`. The Assembler (`machine/assembler/`, Mods#207,
  `AssemblerGameTests`) is a 5x2x3 template (`ASSEMBLER_LAYERS`) laid out like its model, with a 4,000 mB input tank behind
  its fluid input port. `AssemblerRenderer` lays the real items of the craft on the model's empty bones `item_slot_0..2` and
  `item_out` (synced as `shownInputs`, `shownResult`, `shownOutput`); the
  chimneys stand one block above the structure. A structure whose blocks move raises `layoutVersion()`: a machine saved
  with a lower one comes apart as the old Smelter does.
  A hopper that leads into a Firebox gets only fuel from the output port above it (`MultiblockPartBlockEntity.isOverAFireboxHopper`):
  the first lesson's line would else jam on the Smelter's steel, which stays in the Smelter.
  The kinetic input port (`compat/create/`, registered only when Create is loaded; data names it through
  `neoforge:mod_loaded` or lenient ids; its recipe and loot table are hand-written in `src/main/resources` because
  datagen runs without Create; immovable: `PushReaction.BLOCK` and `create:non_movable`) is a third drive at every energy port position (and in the Smelter's firebox hatch): a Create kinetic block that stays
  in place when its structure forms (`FormsInPlace`) and powers crafts while it turns at 32 RPM or more (`KineticDrive`,
  4 SU per RPM). Power order: rotation, FE, fuel. The machine screen shows a fuel slot under a flame when the structure
  has fireboxes and a tank gauge for the fluid input or output (`MachineMenu.writeOpenData` flags).
  The gas ports (`compat/mekanism/`, spec 035, registered only when Mekanism is loaded, data named as for Create) fit where a fluid
  port does: beside them in the Settling Tank, in place of the fluid input port in the Assembler and the Injector, in place of a middle-layer
  brick in the Smelter. A machine has one 4,000 mB tank, the `gas_tank` attachment of its master block, filled by the input port and
  drained by the output port, by hand from either; radioactive chemicals are refused. No recipe uses gas yet. GameTests: `GasPortGameTests`, through `MekanismTestSupport`.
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
- The GuideME book follows the pack (`client/guide/GuidePages`): the page of a machine that `MachineWork.useful` leaves out is not there
  (index, search and item links included), nor is a sentence that links to such a machine or names a mod that is not
  loaded (`GuideText.OPTIONAL_MODS`: a new "With X, ..." needs its line there, `GuideTextTest`). Write what depends on a mod or
  on an idle machine as its own sentence.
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
  lose it: `BeamLoss` stops at the first block within `beam_loss_range` (code cap 16) and never breaks it, hurts only
  players in its way, never loads a chunk (owner decision 2026-12-24), then 30 s cool-down. The run reads no pylon; a detector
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
  `make scene SCENE=machine_smelter`. The belt, needle and valve are bones of these clips
  (`MachineModelsTest`); the Smelter's screen has its own clips, sampled by `CutawayModel`, and no gauge: it hangs on the wall the screen takes away. `make scene-gpu SCENE=first_open` writes the time of each frame of a first opening in `opening.txt`.
  A variable-size structure has no single model: the Alloy Furnace uses `BuiltBlocksRenderer`, which draws the blocks
  it was built from (channels molten while working, and
  the ports with `PortBlock.WORKING`, a state only this renderer sets: a port placed in the world never moves).
- On and off (owner, 2026-12-29): whatever moves, glows or burns does so for as long as the machine does, then dies down softly. The server syncs
  only the on/off (`working`, `burning`, or the menu's `BURN`); the client turns it into a level from 0 to 1 with `client/gui/LiveLevel`, one per
  thing shown: screens feed it the clock, renderers the world's ticks. GeckoLib models have their own `light`/`fire`/`die` and `start`/`stop` clips. Never tie a
  loop or a light to a screen's opening animation, and never let the flames' clock depend on the craft. `make scene SCENE=fire` films fires that go out.
- Smoke that must read from afar comes from the client ticker of the machine's block (`SmelterBlock.getTicker`), never from `animateTick`: that one
  reaches a block about once a second at 12 blocks and never past 32. A puff near the eye is not drawn (`KilnSmokeParticle.nearFade`). Look at it with `make scene-gpu SCENE=machine_smoke`
  (12 and 40 blocks, beside, on top, ten machines timed); `SCENE=machine_port` films the item input port at rest beside one at work, `SCENE=machine_signs` times the sign over a machine.
- Hand-placed blocks: walls of the same block join through the model loader `arffornia:connected` (`client/model/ConnectedModel`,
  5 tiles of 4 quarters). Models and textures are exported by Arffornia_Assets `node concepts/hand-blocks/v3/export.mjs` (`v4/export.mjs` for the
  energy and fluid ports and the Smelter and Assembler controllers) and copied in; never edit them by hand, except to drop a box without a
  face, which makes Minecraft refuse the model (`PortLooksTest`). The window of a controller plays from the moment it is placed, since most formed machines hide it; the Alloy Furnace draws its own blocks, through `MultiblockMachineBlockEntity.lookOf`: its Smelter controllers are `lit` and its firebox burns only while there is fire. `firebox_still.png` is the one texture drawn here by hand, without flames. Every face of a connected model needs a `cullface` (`ShippedConnectedModelsTest`). A block with a mechanism
  in front has a shape half a texel short (`FrontShape`) so the game lights the mechanism from outside: build it with `FrontShape.solid` and
  override the support shape and pathfinding, or it stops carrying torches and redstone (`PortFrontGameTests`). Look at them with `make scene SCENE=hand_blocks`, and with `SCENE=ports` for the ports in hand, by night and with pipes on formed machines.
- `minecraft:bricks`, the brick of the Smelter's plan, is redrawn to match the brick of the finished machines: four tiles picked at random
  (`assets/minecraft/blockstates/bricks.json`, `textures/block/bricks_1..3`). It changes every brick block of the game; brick stairs, slabs and walls
  use the first tile. Exported by Arffornia_Assets `node tools/pix/brick-block.mjs` and copied in. Look at both with `make scene SCENE=machine_brick`.
- Space Elevator (`block/spaceelevator/`, `rocket/`, `client/rocket/`): a rocket on a quay. The kit (`SpaceElevatorItem`)
  places a controller facing the player, the launch post; the quay is in front of it, the rocket and its tower behind.
  Everything about the shape comes from one file, `src/main/resources/arffornia/rocket/site.txt` (`RocketSite`: levels,
  stands, ports, collision by eighths of a block), and `assets/arffornia/rocket/level<n>.bin`, both baked from the
  Arffornia_Assets model by `make rocket-model ASSETS=<checkout>` with the reference motion of `RocketMotionTest`. Never
  edit them by hand; the same command swaps the model (`ROCKET_REF=<commit>` pins it, `tools/rocket/model-commit.txt` says
  which one is in). `RocketModelTest` checks, at every level and build step, that no part, solid cell or halo stands alone
  in the air: halos follow the lit cubes of the model, never written positions. A new lamp class or a lost moving bone stops the export. A film: `make scene-gpu SCENE=rocket_film`. `ElevatorLayout` turns them into cells by level and build phase.
- Every level stands on the same 24 x 30 blocks (`GROUND` in `bake.py`, `ElevatorLayoutTest`): a level only grows upwards.
- Levels: a finished site (three phases of `ElevatorPhases`, paid from its storage) follows the team's stage
  (`SpaceElevatorBlockEntity.grow`: stage 1 is level 0, stage 4 and later level 3), never under a flying rocket, and only when
  every new cell is free; otherwise it stays as it is and tells the team what is in the way, on a card after a flight. It
  waits while a neighbour's post nearby is not loaded: invisible blocks look alike. A claim counts as the team's
  own by its last seen roster (`StageKeys.membersOf`), so a site also grows with nobody online.
- Quay: `Want.of` lists what the goal then the next build phase still ask, on the server. Every port of a stand takes any
  of it, by pipe through its visible mouth only (`QuayIntake`, a plain item handler: hoppers, Create, AE2;
  `ElevatorLayout.portFront`, baked with the model) or by hand from anywhere (`QuayHand`), never more than asked,
  and gives nothing back. What the goal does not ask goes on to `NoyauPort`, the
  stage module's intake, which has no block of its own: threshold and module come from the website's state (`StageModule`), never from
  constants. What it took waits in the Elevator's NBT (`NoyauLedger`); `NoyauDeliveries` sends it through the progression
  outbox only once the chunks around the port and the feeding player's file are on the disk, and under one event id until
  answered: sending earlier would count items a crash gives back.
- Goods: `QuayGoods` draws the brought items themselves on the pallets, under the crane and in the hold; the sample goods of
  the model are not baked. `ElevatorLayout.ofStand` says which wants a stand shows.
- Flight: `RocketPad` (saved, sent in the update tag) holds the level, the last `RocketShow` (size, level, lever tick), since
  when the crane loads, and the last stage the big flight was flown for. One goal per flight: `LaunchState` says why the console's Launch button waits,
  and the server refuses a launch while the rocket is out. A right click on the post only opens the screen. It changes only on events; every pose is `RocketMotion.pose` of the world
  clock, so late joiners and restarts need nothing. The goal counts when Launch is pressed. The controller has no ticker: `scheduleTick` calls it back when the rocket is down again (whoever stands on the pad is moved) and at the end of a flight.
- A stage that opens is open at once; `RocketPad.openStage` owes it a flight, asked again after each flight and after a load.
  `StageNews` tells each player once, at that lift-off, from the stage saved with the player: no case for an absence or a plot.
  Without a rocket yet, a goal's pallets fly up (`CargoShot`).
- After a load, `SiteWakeUps` calls the controller once its chunk ticks, then until all its ground was seen: the block tick
  saved with a chunk still counts what was left at the unload. That is when a site repairs its own cells (`repair`).
- Seen from afar: `LaunchNews` sends one `ClientboundFarLaunchPacket` to everyone within `FarView.RANGE` (1024 blocks, same
  dimension). `FarLaunches` draws what flies of a site the client does not have, through a lens with its own far plane and
  the end of the depth buffer, so land always hides it; as soon as the site's block entity is there, the near scene takes over. Whoever looks elsewhere
  reads one action bar line with the team and the side. The tower
  is never drawn from afar, so `FarView.isShown` ends before anything stands on it. Pictures: `make scene-gpu SCENE=rocket_far SCENE_RENDER_DISTANCE=10`.
- News of a launch: one chat line per player (`MilestoneAnnouncement`, with what the rocket does for a teammate who does not
  see it). Keys, gifts, a teammate's achievement and the grown site are cards (`ClientboundTeamNewsPacket`,
  `ClientboundSiteNoticePacket`, drawn by `SiteToast`). Fireworks at the post are client particles: a firework entity
  there hurts who stands at the post. GameTests: `LaunchEffectsGameTests`, `SiteLoadingGameTests`.
- The part blocks draw nothing (the rocket renderer draws the site, `QuayRenderer` the boards and the sign of an unfinished site). `PartLook.HULL` cells, the rocket itself, collide only while it stands on its pad. They
  cannot be mined while their controller stands: hardness -1 (what Create drills check), `MINING_HARDNESS` through
  `getDestroyProgress` for the console and orphans, and `ElevatorPartGuard` cancels the break event (creative players).
  Breaking the controller removes the site and drops the kit plus every material paid. Machines break no state of it.
- At night `RocketLights.floods` lights the model like floodlights (the shader fades them with distance and shades what is
  above the deck); `SpaceElevatorPartBlock.lamps` lights the ground with the game's own block light. By day both are off or unseen.
  Flames and halos are drawn after the clouds (`RocketClient.glowStage`), or a cloud behind a flame covers it.
- Placement is refused (`SpaceElevatorItem.refusal`) when the team already has one (`PlacedElevators`), a cell is taken, or
  under 70 % of the base stands on sturdy ground (`ElevatorSite`). `SiteLand` keeps the kit, the build steps, growth and
  repair out of other teams' claims and placed zones: ask it before raising any cell. `ElevatorPreview` draws the site as a green or red ghost.
  Before cells rise, `ElevatorClearance` moves every living entity or vehicle in them to the nearest safe spot outside the
  footprint, or answers `OCCUPIED` and consumes nothing. Deliveries open at `ElevatorPhases.DELIVERY_PHASE`.
- Tutorial plots and sandbox progressions skip the site checks, count as fully built and show the post alone: `builtPhase()`,
  not `phase()`, says what stands. A controller saved before the rocket (no `layout` in its NBT) takes its tower down once
  somebody of its team is near, and drops the kit and materials.
- GameTests: `RocketElevatorGameTests`, `SpaceElevatorBuildGameTests`, `SpaceElevatorSafetyGameTests` (templates written by
  `tools/elevator/platform.py`, which reads `site.txt`). Pictures: `make scene SCENE=elevator|rocket|rocket_details|rocket_night|rocket_play|rocket_live`.
  Operators: `/arffornia rocket launch|jump|hold|resume` acts on the nearest site.
