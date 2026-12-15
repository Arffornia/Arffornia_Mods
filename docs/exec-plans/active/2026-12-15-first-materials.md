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
- [ ] PR opened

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
- 2026-12-16 `make gametest`: All 537 required tests passed (29 in `FirstMaterialsGameTests`).
- 2026-12-16 `make check`: green.

Placeholder art until Assets#26: the 12 item icons, the firebox block (vanilla furnace face and bricks) and the wood tar
fluid (tinted water).

## Surprises and follow-ups
- Each fake player keeps advancement progress for the whole pack until the server stops. One per test pushed the
  GameTest server (1.5 GB heap under a 6 GB cgroup) out of memory in the accelerator batch; the material tests share two.
- Left for Mods#207: draining fluid ingredients, the Assembler, a fuel slot in a menu. Left for Mods#208: keystones.
