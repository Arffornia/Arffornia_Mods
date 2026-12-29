---
paths:
  - "src/main/java/fr/thegostsniperfr/arffornia/recipe/**"
  - "src/main/java/fr/thegostsniperfr/arffornia/mixin/**"
  - "src/main/java/fr/thegostsniperfr/arffornia/compat/grids/**"
  - "src/main/java/fr/thegostsniperfr/arffornia/client/recipe/**"
  - "src/main/java/fr/thegostsniperfr/arffornia/progression/**"
  - "src/main/java/fr/thegostsniperfr/arffornia/api/**"
  - "src/main/java/fr/thegostsniperfr/arffornia/block/**"
  - "src/main/java/fr/thegostsniperfr/arffornia/datagen/**"
  - "src/main/java/fr/thegostsniperfr/arffornia/command/**"
  - "src/generated/resources/**"
  - "src/main/resources/data/**"
---

# Recipes, progression and milestones

- Recipes and bans come from the website datapack (`<server>/arffornia/recipe-pack.zip`), fetched at boot before the
  data packs load (15 s timeout, cached file otherwise, so starting never reloads) and by `/arffornia recipes reload`
  (the reload loads in the background, the server keeps ticking); an API outage keeps the last valid pack. Without any
  pack on disk nothing is banned.
- Recipes added by KubeJS or in code cannot be disabled by the datapack; remove them at their source.
- A machine belongs to the progression it was placed for (#18): linked synchronously from the placer's synced
  progression, it keeps it across team changes and stops while that progression is retired (team soft-deleted).
  `-1` (pre-#18 saves) means unlinked: pick it up and place it again. Gameplay reads `Progressions`, never HTTP.
- A team departure is saved (`TeamDepartures`) and sent until the website confirms it, always with the time it happened:
  the website decides from these times who left last and gets the progression. Send nothing else about a player before
  their pending departures (`TeamDepartureSender.afterDepartures`), or the website ignores them as older.
- The website may join a progression to another one and then answers for both with the id it kept. `MergedProgressions`
  links the machines to that id; a new block entity that stores a progression id must implement `ProgressionLinked` and
  call `MergedProgressions.loaded` in `onLoad`.
- Only the owning team uses a machine (decision D9, #205): opening its menu, every payload on it (Elevator build and
  launch), keeping its menu open (`stillValid`) and the Wrench go through
  `MachineProgressions.checkUse`/`isOwner` against the player's active progression; a refused click returns
  `MachineProgressions.REFUSED` (consumes it, so the held item is not used). Heliostat mirrors and receivers belong to
  their placer's team and need a known progression to be placed; one placed before that is linked by nobody (pick it
  up and place it again). Another team's Detector on a ring's beam blocks it like any block (saves from before are rechecked on load). Giving items between teams is not
  controlled.
- Spec 017 milestones are keyed by **key**, never row id. Gates are `arffornia:stage/<n>`, `arffornia:milestone/<key>`
  or the legacy `arffornia:milestone/<id>` (all digits, what today's datapack emits). A milestone is completed through
  one path only: the player targets it and delivers its items in the Space Elevator (or an admin runs
  `/arffornia progression add`). Owning or crafting an item never completes one. Both go through
  `ProgressionEventSender.milestoneCompleted`, which returns a `MilestoneResult` (rule 3 from the model read with its
  ETag into `ProgressionModels`); the Elevator consumes items only on `COMPLETED`. `arffornia:milestone/*` advancements
  in an older website datapack are inert (craft ones fail to parse and are skipped). The event waits in `ProgressionEventOutbox` (SavedData)
  until `POST /progressions/{id}/events` acknowledges it, with retry. Stages are opened by the website only.
- Milestone lock (L2, machines plan v2 section 1): `arffornia:staged` (`recipe/staged/`) wraps one crafting recipe
  with a `gate` (any gate form above) and an optional `title` (`{"en", "fr"}`, the milestone's name for messages).
  `matches()` refuses only when `CraftingPlayer` names a player whose active progression has not passed the gate; the
  player is set around `CraftingMenu.slotChangedCraftingGrid` (`mixin/CraftingMenuMixin`, crafting table and 2x2
  grid), around the other mods' lookups listed below, and inside `LockedResults`, never around a vanilla or backpack
  take: NeoForge's `CommonHooks.getCraftingPlayer()` is not read, since it is set while a result is taken and a refusal
  there makes the leftovers the grid's own stacks (duplication). The one take-time wrap, AE2's `CraftingTermSlot.doClick`,
  is safe: a refused lookup makes `craftItem` return before it extracts or calls `makeItem`, and AE2's
  `getRemainingItems` falls back to empty stacks, not the grid's own. `CraftingGrids.rematch` re-matches the
  player's 2x2 grid (even behind another open menu) and an open crafting table whenever their progression or its state
  changes, gains and losses: from `Progressions.store`, `refreshPlayer` and the tutorial sandbox `sync`; leaving a
  plot closes the open menu first (`PlotAllocator.exit`); a 2x2 grid left behind another open menu still goes home (#191). No player (Create mechanical crafter, AE2,
  vanilla Crafter, any fake player) passes: owner decision G1, the
  stage gate on Arffornia materials (L1) holds those back. Other mods' player grids hold the lock too (#187, owner
  decision 2026-12-09), each config in `arffornia.<mod>.mixins.json` loaded only with its mod (`requiredMods`):
  the AE2 crafting terminal sets the player around its output lookup and around `CraftingTermSlot.doClick` (which looks
  the recipe up again before taking anything; a stale locked output is refused before that, so "craft all" does not
  loop). AE2 also recomputes the output on the client with no player: the client hides a staged recipe the synced
  progression has not unlocked (`StagedCraftingRecipe.hiddenOnClient`), since the server's empty output sends nothing
  when the grid is filled server-side (JEI transfer, refills). The Sophisticated Backpacks crafting upgrade sets the
  player around `CraftingUpgradeContainer.updateCraftingResult`, and clears its last recipe and result list when
  nothing matches (its "next result" buttons would show a locked result again); Crafting Tweaks compress/decompress around `CompressMessage.assembleResult`.
  `compat/grids/OtherModGrids` re-matches an open AE2 terminal or backpack upgrade from `CraftingGrids.rematch`.
  Refined Storage's crafting grid matches once per block with no player, so the lock holds at the take:
  `mixin/ResultSlotMixin` adds `mayPickup` to every `ResultSlot` that does not override it, refusing a player when
  only a staged recipe that refuses them makes the shown result (`LockedResults`, crafting recipes only; a slot with
  no crafting grid is not judged). RS shows that shared result to locked viewers without a padlock. A refused pickup changes nothing,
  so a stale result after a loss of access (any grid, select-result buttons included) is neither taken nor duplicated.
  AE2 pattern encoding refuses a locked recipe too (owner decision 2026-12-23, `PatternEncodingTermMenuMixin`): the
  terminal's output is matched for its player on the server and hidden on the client, `LockedCraftPreview` draws the
  padlock and the reason there, and a click on Encode writes nothing, keeps both pattern slots and says why in chat.
  Patterns that already exist still craft (D8). A processing pattern names no recipe, so it is never judged.
  GameTests: `OtherGridsLockGameTests`
  (Sophisticated Core and Backpacks, Refined Storage, Crafting Tweaks and Balm are GameTest pack mods). A staged recipe must
  replace the original under the original's id: a refused staged recipe lets the lookup go on, so a copy of the
  original left in place would still craft. A shaped inner recipe gives a
  `StagedShapedRecipe` (a `ShapedRecipe`, so the recipe book lays it out), anything else a `StagedDelegatingRecipe`.
  Client: `client/recipe/LockedCraftPreview` draws the locked result dimmed under a padlock in the empty output slot
  with the reason on hover; JEI shows the requirement on the output and a padlock (`StagedCraftingExtension`).
  GameTests: `StagedCraftingGameTests`.
- Grids that match with no player and keep the answer ask `recipe/staged/LockedRecipes` for the player in front of
  them: Mekanism QIO windows (dashboard block and portable, shared by everyone at the dashboard) through
  `QIOCraftingWindowMixin` on Mekanism's own per-player checks (`canViewRecipe` hides the result and refuses pickup,
  `validateAndUnlockRecipe` refuses click, number key and shift-click craft-all before any ingredient is used); the
  Integrated Terminals crafting tab through `TerminalCraftingTabMixin` on Cyclops Core's shared recipe cache, re-matched
  by `CraftingGrids.rematch`. Mekanism's only crafting automation, the Formulaic Assemblicator, has no player and
  passes (G1). GameTests: `QioCraftingLockGameTests` (IT, ID, Cyclops Core and Common Capabilities are GameTest pack
  mods so the IT mixin is proven to apply).
- Mod-owned recipes, block loot tables and block tags are generated (`make data`, `datagen/`) into `src/generated/resources`. The Arffornia component recipes (`ComponentRecipeProvider`) are crafting JSON under `recipe/component/` with a `neoforge:mod_loaded` condition per input mod, except the stage 2-3 basics (polymer plate, energy lattice, machine core pack, growth matrix, pressure frame, power pack, mob matrix) and the Create iron sheet, which are `arffornia:machine` Assembler recipes under `recipe/assembler/`: a base route from vanilla, Create, AE2, Mystical Agriculture and Arffornia items (the playable slice, docs#183) plus the old other-mod recipe as a spec 029 `route.kind: alternative` (docs `make slice-proof` proves the slice); their textures come from Arffornia_Assets `npm run items:components`. The spec 028 material recipes (`MaterialRecipeProvider`, `recipe/smelter/`, `recipe/alloy_furnace/`) are `arffornia:machine` JSON; an input from a tag that may be empty without other mods (tin, zinc, lead, coal coke) adds a `neoforge:not` + `neoforge:tag_empty` condition, vanilla-backed tags (iron, copper) do not, and a machine tries recipes with more ingredients first, so an optional combo beats its base recipe. The stage 1 keystone recipes (`KeystoneRecipeProvider`, spec 028: hand crank, Water Wheel, mechanical press and mixer, heat generator, enrichment chamber, ME Drive) are written at the originals' ids as `arffornia:staged` with their `tutorial/<key>` gate, six of them with an Arffornia part; `mods.toml` orders the mod after Create, Mekanism, Mekanism Generators and AE2 so these files replace theirs, and the website pack, loaded last, writes the same ids and wins. A dump reads them as their inner recipe (docs `recipe_graph.py`). `/arffornia dump recipes` (`graph/RecipeGraphDump`) writes what players can craft and says what the website pack changed (#231): a row it wrote has `from_pack` and `pack_original` (the file under it, as its mod ships it; absent when there is none or it does not decode), and each id the game did not load from it is a line of `banned.jsonl` with reason `banned` or `unreadable`; docs `recipe_graph.py compact` reads a dump without the pack's changes. Component inputs from other mods must stay ungated in the generated progression (docs `make progression-generate DUMP=<dump> GEN_ARGS="--basics <file>"`, verdict `clean`). Crate loot tables and crate definitions stay hand-written. `make data` needs the WebGUI jar in `run/mods/`. FTB Teams/SophisticatedStorage are not declared in `mods.toml`.
- The team's current goal is `ProgressionSnapshot.targetKey`, read from the website's state (which keeps a target on the
  milestone just finished, so ask `hasOpenTarget()`, never `targetKey != null`). Every write goes through
  `Progressions.store`, which resends the HUD line (`TargetNameSync`) to each online member and refreshes their open Space
  Elevators (`ElevatorGoals.refreshOpen`): do not add another send next to a change. Without an open target the Elevator
  offers `ProgressionModel.nextGoals` (at most 3) and never picks one itself; a click is only a request, checked like the graph's.
- Milestone gifts (`gift/`, #272): `data/<ns>/arffornia/milestone_gift/<path>.json` holds `milestone` (key), `items` (item stacks) and `text` (`en` and `fr`, both required: what the items are for); an item of another mod needs a
  `neoforge:mod_loaded` condition, and without its mod the gift is off while the milestone still completes. Each gift is given once per progression, to one player:
  who completed the milestone, else any online member, else the first one back; a dead player, one in a tutorial plot
  or one whose team the website has not confirmed since login or a team change (`PlayerRefreshRetries.isConfirmed`) is passed over, what does not fit waits in `LootStash`. `MilestoneGiftLedger` (SavedData) says who has it and is
  written to disk before the items are given; the player file holds the received grant ids next to the items. A milestone dropped and
  completed again gives nothing more, only `/arffornia admin reset` (all) lets a team earn its gifts again. A gift
  added later is not given to teams that already passed its milestone. Look at the messages with
  `make scene SCENE=gifts SCENE_LANG=en_us|fr_fr`. GameTests: `MilestoneGiftGameTests`.
- Code that goes through every recipe of the pack reads results with `RecipeResults.of`: a recipe of another mod may throw, and is then passed over and logged once.
- Choices (`recipe/choice/`, docs#152): an item one of our recipes makes and that the loaded recipes also make another way. `RecipeReader` reads what each recipe spends (crafting, our machines, Create mixing, pressing, milling and crushing, AE2 Inscriber, Mekanism infuser through its item conversions; anything else, a second result or a chance is left out, never guessed), `RecipeSaving` compares the same number made, nothing is written by hand or priced. JEI shows a "2 ways" badge on every recipe page of the item (`ChoiceMark`) and a "Compare the ways" page (`ChoiceCategory`); "What now?" says how many ways a missing item has. Pages: `make scene SCENE=choices SCENE_LANG=en_us|fr_fr`. GameTests: `RecipeChoiceGameTests`.
