---
paths:
  - "src/main/java/fr/thegostsniperfr/arffornia/tutorial/**"
  - "src/main/java/fr/thegostsniperfr/arffornia/command/tutorial/**"
  - "src/main/java/fr/thegostsniperfr/arffornia/trigger/**"
  - "src/main/java/fr/thegostsniperfr/arffornia/compat/ftbteams/**"
  - "src/main/resources/data/**/arffornia_tutorial*/**"
  - "src/main/resources/data/arffornia/dimension*/**"
  - "src/main/java/fr/thegostsniperfr/arffornia/datagen/TutorialPlotProvider.java"
  - "src/test/java/fr/thegostsniperfr/arffornia/**/*Tutorial*"
---

# Tutorials engine, plots, command, shipped files and telemetry (spec 023)

- Tutorials (spec 023, `tutorial/`): files are `data/<ns>/arffornia_tutorial/<id>.json` (schema in docs
  `specs/023-tutorials/tutorial.schema.json`), validated by `TutorialParser` against `TutorialFormat` (typed triggers,
  actions, solution actions); a refused file is logged with its path and its previous version stays (`TutorialRegistry`). A tutorial naming a sandbox milestone (plot tutorials), item or block that did not load is refused with no previous version (`TutorialRegistry.missingContent`), so it is never offered or started; `TutorialLoader` loads `SandboxMilestones` first for that check.
  Game events go through the `trigger/TriggerBus` (hooks publish there; `Tutorials` and `Achievements` subscribe), so a
  new trigger is published once. `Tutorials` runs the sessions on the server thread and keeps the `arffornia:tutorials`
  attachment; client UI and telemetry plug in through `TutorialHooks` (client actions arrive in `clientAction`), plots
  through `TutorialSpaces`. A world tutorial (`first_steps`) runs while its player waits in the plot queue, stays in
  progress while a plot runs and resumes when the player is home. Client reports (`screen_opened`, `cinematic_done`, `confirm`) only pace: they never complete
  a server-trigger step, and a file cannot end a rewarded tutorial or give items on one. `TutorialBot` plays a file by
  its `solution` steps (`insert_item` takes `"slot": "fuel"`) through the real game paths (GameTests, `/tutorial admin test`). Skipping a step applies its
  effect (no dead end): `Tutorials.skipStep` first plays the step's solution (`TutorialBot.playForSkip`), every action
  in a plot (sandbox, inventory restored on exit), only `target_milestone` in the real world (a skip never gives items,
  places blocks or completes a real milestone), then ends the step if the solution did not.
  A step's block highlights are stops of a route (`TutorialRoute`): the server shows only the last whose `when` holds for a member
  (`has_ingredients`, `has_delivery`, `has_item`...) and re-checks every 5 ticks; its `text` replaces the step's hint. The target `team_block` is the team's
  Space Elevator in the real world, a landmark without trail or arrow. When a wall stands between the usual spot and the block, its target names where to `stand` (feet block): the trail, the arrow and a lit tile lead there first, until the player is there or has the
  middle of the block in sight within 4.5 blocks. Never outline
  something the player cannot use yet: give it a `when` (`TutorialLintTest`, `TutorialGuidanceGameTests`). In a plot `place_block`
  has a `pos` and the block is refused elsewhere, tour blocks cannot be broken, and the tour's goal cannot be cleared once targeted
  (`TutorialSandbox.target`), so what later steps point at is always there. A resume replays the done steps like a rebuild.
  What a step in a plot (`new_player`, `first_line`) hands out goes in its Workshop barrel (`stock`: `pos`, `item`, `count`; `PlotStock`), never in the
  inventory: one share for each member there, one more for a friend who joins, emptied when the next step starts. The
  barrel is the step's first stop, with a text that names the item and its use, and the next stop waits for
  `stock_taken` (one share of everything is out). The template's `stock` marker places the barrel and its sign.
  `launch_tower` takes the view of the player whose act launched the rocket (`WATCH_LAUNCH`), nobody else's.
  Previous step and Restart (menu and pause screen, `Tutorials.previousStep`/`restart`): in a plot the plot is pasted
  again in one tick (`TutorialSpaces.rebuild`, tour items taken back, members at the spawn, 3 s cool-down), then the
  steps before the target replay their solutions and their `set_block`/`power_on`/`give`/`stock`/`clear` actions
  (`TutorialFormat.REPLAYED_ON_REBUILD`) with triggers ignored, and the target starts with its `on_enter`. A machine the replay left holding items is marked `replayed` (`PlotMarkers.markReplayedMachines`): it fires no trigger (`machine_output`, `recipe_locked`, `machine_unpowered`) until something other than its own crafting changes its inputs (its unpowered timer and lock refusal then start over), so an echo of an earlier step never completes the target; a step completing on a machine trigger must therefore have the player load that machine's inputs. Only the party leader (`TutorialSession.leader`: the owner, else the first online member) rebuilds a plot; others get `NOT_LEADER` and a notice, and their menu and pause screen grey out Previous step and Restart with that notice as tooltip (`leader` in the menu and step packets, `TutorialUi.otherLeader`; a join or leave fires `TutorialHooks.membersChanged`, which re-sends every member's step packet). In the real
  world nothing is undone or given: the target is the nearest earlier step whose `skip_if` does not hold (a step whose
  goal the world still shows is passed over; `NOTHING_BEFORE` otherwise), and Restart lets `skip_if` cascade from the
  first step. So a step whose result can still be in the world needs a `skip_if` that sees it. Rewards stay granted once
  (`rewarded`); the tour's Wrench is one of them, so it is given after the inventory comes back.
- Tutorial plots (spec 023 item 3): dimension `arffornia:tutorial` (void, `data/arffornia/dimension*/tutorial.json`),
  `PlotAllocator` (config `tutorial.maxPlots` 6, `warmPlots` 2 for `arffornia:new_player`; grid 1,024 blocks apart;
  clear then paste over ticks; queue with a 30 s `roomReady` offer; plots of disconnected members held 2 min). Entering
  writes `SavedInventory` (inventory, Curios slots, XP, position) into the `arffornia:tutorials` attachment **before** the swap (same player file as the
  inventory, so a crash cannot split them); every way out (leave, disconnect, server stop, `/kill`, login with a save
  present) goes through `PlotAllocator.restore`. An accessory whose slot is gone and that finds no room waits in `LootStash`, told on the way home; a plot's own items never go there. `TutorialPlotGuards` refuse entry to non-members, any exit not made by
  the allocator, blocked commands (`tutorial.blockedCommands`), drops, the ender chest, damage, mobs and blocks outside
  the `arffornia:tutorial_editable` tag. Targeting and delivering in the dimension go to the session's sandbox
  (`TutorialSandbox`), never to the website; achievements ignore the dimension except `tutorial_completed`. The
  GameTest server has no data pack dimensions: `arffornia.tutorialDimension=minecraft:the_end` runs the plots in the End.
- The rocket's island (`RocketIsland`, config `tutorial.rocketIslandVisits`, off by default): `/rocket` takes a player to one
  shared copy of the tour's islet (`PlotLandmark`, row -2 of the tutorial dimension) and brings them back. It is not a
  tutorial session: a visitor is whoever stands in that row with a `SavedInventory`, so the plot guards, the login and the
  respawn give everything back. The way home is loaded before the teleport. Five minutes between two walks, never to come back. Never give a visitor an item: what they hold
  is thrown away. `RocketIslandGameTests`; pictures: `make scene-gpu SCENE=rocket_island`.
- `/tutorial` (`command/tutorial/TutorialCommand`): begin/leave/skip/invite+join/tips for players
  (`arffornia.tutorial.play`, `.invite`, everyone), `admin start|reset|status|plots|gate` (`.admin`, op 2) and
  `admin goto|template save|test` (`.author`, op 2); `/tutorial` alone opens the client menu. The tutorial gate (`tutorial/gate/`) is unbreakable,
  starts its tutorial after 3 s on the pad (`GateCountdowns`) and is bound with `/tutorial admin gate <pos> <id>`.
- Shipped tutorials (spec 023 items 7 and 8): `data/arffornia/arffornia_tutorial/{new_player,first_steps,field_guide}.json`,
  texts in the lang files (`ShippedTutorialsTest`: both languages, objective 60/72 and hint 100 characters). Milestone
  keys are the website's (`tutorial/first_power`): `TutorialLintTest` checks every milestone, `%key:%` mapping and item a
  tutorial names against `src/test/resources/progression/model-snapshot.json` (refresh with
  `tools/progression/refresh-model-snapshot.sh`), `keys/pack-keys.txt` and `progression/pack-items.txt`. The tour's plot
  `structure/tutorial/factory_v1.nbt` is generated by `datagen/TutorialPlotProvider` (`make data`); look at it with
  `make scene SCENE=tour SCENE_LANG=en_us|fr_fr` (adds Create to `run/scene/mods`). Its data structure blocks are
  replaced at paste by `PlotMarkers`: `spawn:<yaw>`, `power:<group>` (teal copper bulbs lit by `power_on`, server side in
  `TutorialWorldHooks`), `ingredients:<item>` (filled from the crafting recipes at paste time, D9),
  `deliver:<milestone>`, `tower:<dx>,<dy>,<dz>` (`PlotLandmark`: a finished Space Elevator on its own islet outside the
  plot, linked to no team; the action `launch_tower` plays its launch). Each session has a negative sandbox progression id (`TutorialSandbox`): inside a plot
  `Progressions.activeProgressionOf` returns it and `Progressions.find` builds its snapshot, so the Space
  Elevator (details from `data/<ns>/arffornia_tutorial_milestone/<key>.json`, `SandboxMilestones`, e.g.
  `tutorial/first_power.json`) and multiblocks gate on the sandbox through their usual paths; machines pasted with the
  plot are relinked on entry. Gate `arffornia:tutorial/<name>` opens only for a sandbox that delivered
  `tutorial/<name>`. The tour's unlock is Create's hand crank at the plot's crafting table (spec 028; the Water Wheel moved to
  the Water power milestone): the mod ships `data/create/recipe/crafting/kinetics/hand_crank.json` as `arffornia:staged`
  gated `arffornia:milestone/tutorial/first_power` (generated by `KeystoneRecipeProvider`; the website datapack writes the
  same path and wins), so it opens once the sandbox delivered First power. `PlacedElevators` (SavedData)
  records placed Space Elevators per progression for `team_has block`. `machine_unpowered` fires
  after 20 s without energy (`MachineBlockEntity`), `claim_entered` from FTB Chunks (`compat/ftbchunks/ClaimWatch`).
  Tips on what any modpack player knows (recipes, map, land, grave) are the `basics` category of `field_guide.json`; their toast has `"known": "basics"`,
  which adds "I know this pack": the hint key in the world, a click over a screen, ends the whole category (`Request.TIPS_KNOWN`).
  A tip may wait on a client report too: `pause_menu_closed` is sent when the player is back in the world. Not on opening: at 1080p the menu's
  buttons leave a toast no room. `reward_waiting` fires when a click on the claim command in the chat gives the
  reward, so not while the inventory is full. Menu names in a tip are the game's own, in both languages (French: "Graphismes").
- `first_line` (docs `specs/023-tutorials/first-line.md`) links a Smelter to an Assembler in the plot `line_v1.nbt` (same provider, `buildLine`), then
  `first_line_home` follows the same line in the world, where only `machine_output` counts, so any layout passes. `item_obtained` fires for ground
  pickups only: a step that waits for a stack taken from a container or a filled bucket uses the tick trigger `item_held`. A `place_block` step with
  `facing` refuses the block pointing elsewhere (`TutorialPlotGuards.facesAsAsked`). `form_smelter` takes the Wrench back so the Assembler cannot
  form before its own step. `open_port` comes last of the links: `port_opened` fires when the Wrench opens a side of a formed port, here the one above the hopper. The `sheet` step waits for `screen_opened` `machine_sheet` (U on a controller). The `title` action closes an open container, which would hide it; `close_screen` closes it without a word. Its GameTests: `FirstLineGameTests`.
  Its reward is one magma block, so it ends on a short `wait` step: a rewarded file cannot end on a client report.
  From First power until it is finished or put off (`TutorialUi.dueLesson`), the goal line shows this lesson instead of the goal (`Kind.LESSON`): the menu key opens it, the hint key held puts it off.
  `FirstLine` is the same line as a plan, drawn by `LineScreen` (last card of the lesson, "Connect" tab of both machines): change it with the room.
- Everything a stage 1 or 2 text or goal asks for must exist in the small beta pack: `SmallPackTest`, against the committed copy that
  `tools/progression/refresh-small-pack.sh <provisioning> <docs>` refreshes.
- Tutorial telemetry (spec 023, `tutorial/telemetry/`): `TutorialTelemetry` is a `TutorialHooks` that counts Prometheus metrics (never labelled by player) and queues funnel events in `TutorialEventOutbox` (SavedData) for `POST /api/tutorial/events`, flushed every 20 s, bounded to 5000 events and 14 days. A server stop or a switch to another tutorial is not recorded as the player quitting. The welcome card and the tip category switch must call `TutorialTelemetry.welcomeChoice` and `tipCategoryChanged` from their serverbound packet handlers.
