# First Arffornia materials, wood tar and the firebox (spec 028, Mods#206)

Status: active · Owner: agent session of 2026-12-15 · Started: 2026-12-15 · Issue: https://github.com/Arffornia/Arffornia_Mods/issues/206
Spec: https://github.com/Arffornia/docs/blob/main/docs/specs/028-first-arffornia-materials.md - twelve stage 1 items, the Assembler, keystone replacements

## Goal
The mod registers the wood tar fluid and bucket and the eleven material and part items, the `arffornia:firebox`, and
`MachineRecipe` fluid fields. The Smelter forms with or without a fluid output port and runs wood tar, blister steel,
crucible steel (plus the coke combo) and galena crystal; the three-kiln Alloy Furnace runs gunmetal; both run on
fireboxes with no FE in the world.
Out of scope: the Assembler, the kinetic input port and the seven part recipes (Mods#207), keystone replacements and
the Water power milestone (Mods#208), final models and textures (Assets#26), generator mapping (docs#155).

## Context
- `recipe/MachineRecipe.java`: the `arffornia:machine` recipe; `machine/RecipeProcessor.java` runs it per tick and
  draws FE through `MachineEnergyStorage.consume`.
- `multiblock/`: Wrench formation. The Smelter is a template (`data/arffornia/structure/smelter.nbt`, datagen
  `MultiblockStructureProvider`); the Alloy Furnace is a `LinkedUnitsShape` of Smelter kilns around a crucible.
  Formed blocks become `MultiblockPartBlockEntity`s that remember the original block; ports reach the master.
- Machine recipes of the mod's own materials are datagen JSON (`datagen/`), like `ComponentRecipeProvider`.
- GameTests: `gametest/SmelterGameTests.java`, `AlloyFurnaceGameTests.java`, pack mods in `build.gradle`
  (Create gives zinc, Mekanism tin and lead, Immersive Engineering coal coke).

## Acceptance criteria
- [ ] Items, fluid and bucket registered, with en_us and fr_fr names from the spec.
- [ ] Codec and stream codec round-trip with and without fluids.
- [ ] One GameTest per material recipe on the formed machine, and one for the coke combo (base recipe still runs without coke).
- [ ] The Smelter forms with and without the fluid output port; wood tar fills the port.
- [ ] Wood tar on a Smelter and gunmetal on an Alloy Furnace run with fireboxes only, no FE source (GameTests).
- [ ] Recipe dump lists the five recipes with their fluids.

## Plan
1. Registration: fluid, bucket, liquid block, 11 items, firebox block, lang en/fr, placeholder textures, firebox recipe,
   loot, tags — verify: `make check` green; GameTest `materialsAreRegistered`.
2. `MachineRecipe` `fluid_ingredients` / `fluid_results` — verify: GameTest round trip with and without fluids.
3. Shape substitutes (energy port position accepts the firebox; one middle-layer brick may be a fluid output port) for
   templates and linked units, synced to the client hologram — verify: GameTests Smelter forms with port / firebox.
4. Machine power and fluids: firebox fuel buffer, power drawn from FE then fuel; Smelter output tank; a fluid-result
   recipe waits without a port (`NO_FLUID_PORT` status); bucket fill on use; Smelter gets 3 input slots for the
   coke combo (saved inventories remapped) — verify: GameTests per recipe, firebox-only runs.
5. Material recipes by datagen (5 + coke combo) — verify: GameTest recipe dump lists them with `fluid_results`.
6. Review, PR, merge, tutorial playthroughs on main.

## Progress
- [x] Step 1 (2026-12-16)
- [x] Step 2 (2026-12-16)
- [x] Step 3 (2026-12-16)
- [x] Step 4 (2026-12-16)
- [x] Step 5 (2026-12-16)
- [x] Step 6 (2026-12-16)
- [x] Docs, AGENTS.md and rules updated
- [x] PR opened: #225, merged as 00e9ba1 (2026-12-16)

## Mods#207: the Assembler (2026-12-16)
Issue: https://github.com/Arffornia/Arffornia_Mods/issues/207 · branch `feat/207-assembler`.
Goal: the Assembler multiblock (3x2x3, `MachineTypes.ASSEMBLER`, `SlotLayout(4, 2)`, 4,000 mB tar tank), its three
drives (energy input port, firebox, Create kinetic input port, also accepted at the Smelter and kiln energy port), the
seven part recipes and two combos, fluid ingredients drained, the fuel slot and tank in the machine screen, JEI, Ponder,
guide page. Out of scope: keystone replacements (Mods#208), final model (Assets#26).

7. Fluid ingredients: `RecipeProcessor` checks the machine's fluid input when it picks a recipe and drains it at commit
   — verify: GameTests `tarredPlankDrainsExactly100mBOfTar`, `tarredPlankWaitsWithAnEmptyTank`.
8. Kinetic port (`compat/create/`, registered only with Create): a Create kinetic block that stays in place when the
   structure forms (`FormsInPlace`), powers crafts at 32 RPM or more (`KineticDrive`), 4 SU per RPM — verify: GameTests
   `kineticPort*`.
9. Assembler: blocks, block entity, structure and substitutes by datagen, recipes by datagen — verify: GameTests per
   drive, per part, per combo, no-Create firebox runs.
10. Menu: fuel slot under a flame and a tank gauge in `MachineScreen`; protocol 1.11 — verify: `make gui-lint` shots.
11. JEI category, Ponder scene, guide page en and fr — verify: in-game screenshots, ux-evaluator.
12. Review, PR, merge, playthroughs on main, Assembler GUI screenshots FR and EN at GUI scale 2 and 3.

Progress (Mods#207):
- [x] Steps 7-11 written; tests by an independent writer from the acceptance criteria (2026-12-16)
- [ ] Step 12

Decisions (Mods#207):
| Date | Decision | Options considered | Why | Decided by |
|---|---|---|---|---|
| 2026-12-16 | Fluid ingredients are drained at commit, not when the craft starts | start (spec text) / commit | items are taken at commit so a stopped craft never loses inputs; the fluid follows the same rule | agent (reversible) |
| 2026-12-16 | Rotation powers first, then FE, then fuel | any order | rotation is free once a wheel turns; FE and fuel are spent | agent (reversible) |
| 2026-12-16 | The kinetic port stays a Create block in the formed structure (`FormsInPlace`) | part block / stay in place | a part block would cut the shaft | agent (reversible) |
| 2026-12-16 | Without Create, substitutes drop the kinetic port's id instead of failing the definition | fail / drop | dev runs and datagen have no Create | agent (reversible) |
| 2026-12-16 | A tie between recipes of equal ingredient count goes to the larger yield | id order / yield | a combo with as many ingredients as its base (thermopile, crystal detector) must win | agent (reversible) |
| 2026-12-16 | `NO_ENERGY` reads "No fuel or power" for every machine | new status / reword | the spec's status, true for every drive | agent (reversible) |

## Mods#208: stage 1 keystone recipes (2026-12-16)
Issue: https://github.com/Arffornia/Arffornia_Mods/issues/208 · branch `feat/208-keystone-recipes` · docs branch
`feat/208-keystone-dump`.
Goal: the six spec 028 replacements (Water Wheel, mechanical press and mixer, heat generator, enrichment chamber, ME
Drive) and the tutorial's hand crank ship at the originals' ids as `arffornia:staged` with their `tutorial/<key>` gate;
the tutorial unlocks and crafts the hand crank; the generator reads a mod-shipped lock as its inner recipe; the stage 1
tutorial file moves to `017-progression-model/`. Out of scope: lock-only keystones (infuser, inscriber, altar: the
website pack locks them from the generated progression), website re-import.

13. `KeystoneRecipeProvider` (datagen), mods.toml ordering after Create, Mekanism, Mekanism Generators, AE2 — verify:
    GameTests `KeystoneRecipeGameTests` (part grid crafts after the gate, not before; original grid crafts nothing with
    or without a player; one crafting recipe per keystone).
14. Tutorial: First power unlocks the hand crank; barrel, step text en/fr, playthrough — verify: tutorial GameTests,
    `make playthrough TUT=new_player|first_steps NO_SKIP=1`.
15. docs: `recipe_graph.py` unwraps `arffornia:staged` dump lines; tutorial file moved — verify: `make test-scripts`,
    `make progression-generate` + `progression-check` on a dump with this branch.
16. Review, PRs, merge, playthroughs on main.

Progress (Mods#208):
- [x] Step 13 (2026-12-16)
- [ ] Step 14: done 2026-12-16 except the playthroughs on main
- [x] Step 15 (2026-12-16)
- [ ] Step 16

Decisions (Mods#208):
| Date | Decision | Options considered | Why | Decided by |
|---|---|---|---|---|
| 2026-12-16 | The mod ships all seven keystone recipes already wrapped in `arffornia:staged` with their stage 1 gate | plain replacements, site wraps (spec text) / wrapped in the mod | the lock holds before the website re-imports a new proposal and in the tutorial sandbox, as the Water Wheel did; the site writes the same ids and wins | agent (reversible) |
| 2026-12-16 | Q7 of spec 028 taken as the spec recommends (A): the tutorial's First power unlocks the hand crank. Brian to confirm in the playtest; no log row decides Q7 | A keep the crank lock / B no Water power micro-milestone | issue #208's "What" asks for it; B would undo the Water power micro-milestone of 2026-12-09 | agent (reversible) |

## Decision log
| Date | Decision | Options considered | Why | Decided by |
|---|---|---|---|---|
| 2026-12-15 | `fluid_results` entries are `{fluid, amount}` like the spec's proof data, not NeoForge's `{id, amount}` | spec form / FluidStack codec | the generator proof data and docs#155 read that form | agent (reversible) |
| 2026-12-15 | Fluid ingredients are decoded and synced now; draining them is Mods#207 (no machine of #206 has a fluid input) | implement now untested / with the Assembler | only the Assembler consumes fluids, its GameTests prove it | agent (reversible) |
| 2026-12-15 | Smelter goes from 2 to 3 input slots | 3 slots / drop the combo | the coke combo has three ingredients | agent (reversible) |
| 2026-12-15 | Firebox fuel burns 1 fuel tick per craft tick per batch, FE is used first when present | per firebox / per batch | spec: 1 coal = 8 crafts of 200 ticks | agent (reversible) |
| 2026-12-15 | The recipe round trip (AC2) is a GameTest, not a JUnit test | JUnit / GameTest | the codecs need registries and the repo has no JUnit test that boots Minecraft | agent (reversible) |
| 2026-12-15 | The firebox refuses fuel that leaves an item behind (lava bucket) and is insert-only | accept and eject the bucket / refuse | the menu has no fuel slot, so a remainder would jam it | agent (reversible) |
| 2026-12-15 | Breaking a Smelter loses the tar in its tank, as with other mods' tanks without a block item | keep in the item / spill / lose | a 4,000 mB tank is small; keeping it needs a filled-block item | agent (reversible) |

## Verification evidence
- 2026-12-16 (Mods#208) `make gametest`: All 583 required tests passed (8 in `KeystoneRecipeGameTests`).
- 2026-12-16 (Mods#208) `make progression-generate` + `make progression-check` (docs branch `feat/208-keystone-dump`)
  on the 2026-12-15 full-pack dump with this branch's Arffornia items, recipes and the seven keystone lines merged in:
  370 of 370 milestones completable, 0 leaks, 0 never craftable, 0 originals left unwrapped; Water power unlocks
  `create:water_wheel`, First power `create:hand_crank`. A fresh full-pack dump of the branch was not taken.
- 2026-12-16 `make gametest`: All 537 required tests passed (29 in `FirstMaterialsGameTests`).
- 2026-12-16 `make check`: green.

Placeholder art until Assets#26: the 12 item icons, the firebox block (vanilla furnace face and bricks) and the wood tar
fluid (tinted water).

## Surprises and follow-ups
- Each fake player keeps advancement progress for the whole pack until the server stops. One per test pushed the
  GameTest server (1.5 GB heap under a 6 GB cgroup) out of memory in the accelerator batch; the material tests share two.
- Left for Mods#207: draining fluid ingredients, the Assembler, a fuel slot in a menu. Left for Mods#208: keystones.
