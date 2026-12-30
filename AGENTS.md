# AGENTS.md — Arffornia_Mods

Guide for AI agents and newcomers. Read this before changing anything.

## Purpose
NeoForge 1.21.1 mod (`modid` `arffornia`, package `fr.thegostsniperfr.arffornia`) for the Arffornia server and client:
milestone progression backed by the website API, Space Elevator, milestone-locked crafting recipes (`arffornia:staged`), machines,
recipe banning, shop/vote rewards, FTB Teams sync, in-game progression viewer (website page in WebGUI), JEI.

## Repo map
| Path (under `src/main/java/fr/thegostsniperfr/arffornia/`) | What |
|---|---|
| `Arffornia.java`, `ArfforniaClient.java`, `Config.java`, `config/` | Mod entry points, lifecycle events, config specs |
| `api/service/ArfforniaApiService.java`, `api/dto/` | HTTP client singleton (Gson) to the Laravel API, DTO records |
| `block/`, `block/entity/` | Space Elevator (`block/spaceelevator/`: controller, console and phase part blocks, layout, site check, kit item), block entities |
| `machine/`, `multiblock/` | Machines, multiblock shapes, heliostat field, particle accelerator (spec 022) |
| `screen/`, `client/screen/`, `client/gui/` | Menus (server), screens (client), GUI design system (`ArfTokens`, `ArfKit`) |
| `client/screen/title/` | Spec 007 title screen (`ArfTitleScreen`) |
| `client/web/` | Progression viewer: the website page in WebGUI's Chromium |
| `network/` | Payloads registered in `PacketHandler` |
| `progression/` | Server-side progression state: attachment, `ProgressionStore` SavedData, `Progressions` refresh/sync, machine rules |
| `recipe/` | `arffornia:machine` recipe type, `staged/` milestone lock; `recipe/pack/` loads the website recipe datapack |
| `tutorial/`, `client/tutorial/`, `trigger/` | Tutorials (spec 023), client UI, the shared `TriggerBus` |
| `achievement/`, `client/achievement/` | Achievements (spec 024) |
| `cosmetic/`, `client/cosmetic/` | Hats and pets worn on the website (spec 027): off unless `cosmeticsEnabled`; `/arffornia cosmetic try` without the website, `make scene SCENE=cosmetics` |
| `paths/`, `client/help/PathScreen` | The four paths and their quests (spec 027), evaluated by `achievement/GoalEvaluator` |
| `station/`, `zone/`, `scene/` | Station hub, code-built zones, dev scene screenshots |
| `report/`, `client/report/` | `/bug` and the pause menu button: a player's problem report, relayed to the website (Arffornia_Website `docs/api/problem-reports.md`) |
| `gift/` | Milestone gifts, one per team, from `milestone_gift` data files |
| `command/`, `shop/`, `compat/`, `client/jei/` | Commands, rewards (`RewardHandler`, `HttpRewardsClient`), FTB Teams/capabilities, JEI plugin |
| `src/main/resources/`, `src/generated/resources/` | Hand-written and datagen (`make data`) assets and data |
| `src/main/templates/META-INF/neoforge.mods.toml` | Mod metadata (expanded from `gradle.properties`) |
| `earlywindow/` | Gradle subproject: spec 007 early loading window (own jar, no Minecraft classes) |
| `tools/` | Zone builder, gui-lint, token/font/key generators, scene and screen helpers |
| `.github/workflows/` | `ci.yml` (PR build), `build.yml` (tag release), `prerelease.yml` (`edge`, `pr-<n>`), `promote-beta.yml` (by hand: a tested `edge` becomes the `beta` pre-release; the private beta still installs `edge` until infra#234 is merged), `security.yml`, `ui-tests.yml`, `gametest.yml`, `ingame-gates.yml` (gui-lint), `playthrough.yml` (tutorial playthroughs, every PR), `perf.yml` (spec 032 benchmark and budgets) |

## Commands
- `make check` (= `./gradlew build`), `make test`, `make gametest` (`runGameTestServer`), `make data`, `make run-client`.
- Performance (spec 032): `make perf` (server benchmark + budget gate), `make perf-models`, `make perf-client` (local GPU).
- Visual checks: `make screens`, `make gui-lint`, `make scene SCENE=…`, `make tutorial-screens`, `make playthrough TUT=…`,
  `make zone ZONE=…`; details in the matching `.claude/rules/*.md`.
- Gradle: always `--no-daemon -Dorg.gradle.jvmargs=-Xmx2g`; never run two Gradle builds at once. A cold build takes
  ~8 min (Minecraft decompilation); later builds are cached. Maven Central may answer 429: retry once after a pause.
- On NixOS run client, xvfb and screenshot targets through `nix develop -c` (JDK 21, xvfb-run, GLFW libraries).

## Conventions
- English for code, comments, logs, docs, commits, issues and PRs.
- Player-facing text goes through lang keys in `assets/arffornia/lang/en_us.json` **and** `fr_fr.json`
  (`Component.translatable`, styles via `ChatFormatting`, no `§` codes in new code).
- Conventional Commits (`fix(elevator): ...`); branches `fix/…`, `security/…`, `test/…`, `ci/…`, `docs/…`, `chore/…`.
- One PR per issue, `Closes #n`, body: What / Why / How it was tested / Risk & revert.
- World access only on the server thread: hop back with `server.execute(...)` / `thenAcceptAsync(..., server)` after HTTP.
- Gameplay reads `Progressions`, never HTTP. Milestones are keyed by key, never row id.
- Look at every PNG before claiming a visual change works.

## Hard rules
- No secrets in the repo (config defaults are placeholders; real values come from provisioning). Secrets go in
  `config/ServerSecretsConfig.java` only: COMMON and SERVER-type configs reach clients.
- Do not replace the owner's libraries (Nexus_*) with third-party ones.
- Agents may merge their own PR after green CI and an `/arffornia:review` stamp (owner decision 2026-11-07, docs/decisions/log.md). Tags, releases and production changes are the owner's. Do not touch the release workflow's secret usage.
- Owner decisions: docs/decisions/log.md in Arffornia/docs.
- Design decisions belong to the maintainer: issues labelled `needs-decision` are not to be implemented
  (recipe redesign #14, rewards #15, gating #16, machines/multiblocks #17).
- A milestone completes only by delivery in the Space Elevator (or `/arffornia progression add`); never from owning
  or crafting an item.
- Unfixed security weaknesses: neutral issue/PR wording, no exploit details.
- Validate every serverbound payload on the server (open menu, distance, ownership, unlock state).
- Never log the player's website token.

## Testing strategy
- GameTests (`@GameTestHolder(Arffornia.MODID)`, `make gametest`) for world behaviour, against an in-memory
  progression backend and the real pack mods (`gameTestPackMods`).
- JUnit unit tests for pure logic (`make test`).
- No client GameTest framework in 1.21.1: screenshot tests (`make screens`), `make gui-lint`, scene and playthrough
  runs cover the client. Other screens are checked by hand.

## Gotchas
Topic gotchas live in path-scoped rules, loaded when you touch matching files:
| File | Topic |
|---|---|
| `.claude/rules/java-neoforge.md` | NeoForge conventions (payloads, threads, client split, attachments, datagen) |
| `.claude/rules/recipes-progression.md` | Recipe datapack, machine progression links, milestones, datagen recipes |
| `.claude/rules/web-viewer-i18n.md` | WebGUI progression viewer, website text language, item icon export |
| `.claude/rules/zones-station.md` | Dev scenes, code-built zones, station hub, living tether |
| `.claude/rules/achievements.md` | Achievements (spec 024) |
| `.claude/rules/tutorials.md` | Tutorial engine, plots, `/tutorial`, shipped tutorials, telemetry |
| `.claude/rules/tutorial-client.md` | Tutorial client UI, playthrough runner |
| `.claude/rules/gui.md` | GUI design system, gui-lint, title screen, screenshot tests |
| `.claude/rules/ponder-client-defaults.md` | Ponder scenes, pack key defaults, other mods' client settings |
| `.claude/rules/machines-multiblocks.md` | Multiblocks, heliostat, particle accelerator, GeckoLib models |
| `.claude/rules/sounds.md` | Sounds of the rocket, the quay and the machines |
| `.claude/rules/earlywindow.md` | Early loading window, motion tests |
| `.claude/rules/build-config-gametest.md` | `build.gradle`, config secrets, GameTest ids and pack mods |
| `.claude/rules/performance.md` | Performance benchmark, budgets, model budgets (spec 032) |

## Related repos
- `Arffornia_Website` — Laravel API and DB (`routes/api.php`), source of milestones/recipes/rewards.
- `Arffornia_Provisioning` — server/launcher config templates (`arffornia-common.toml`, `arffornia-server.toml`) and mod list.
- `Arffornia_Proxy` — Velocity plugin forwarding votes and the MOTD. `Arffornia_Assets` — textures, models, title screen places (also the early window's).
- `Nexus_Mods` — owner's mod tooling library.

## AI harness (agent-kit v2)
- `.claude/settings.json` (agent-kit plugin: hooks for fmt, `make check` and the end-of-task review gate; deny rules; sandbox), `.claude/rules/*.md`. Harness friction or corrections → `/arffornia:harness-feedback`.
- `REVIEW.md` + `risk.yml` drive the depth of the end-of-task review (`/arffornia:review`, in the session; no AI review in CI); `GOLDEN_PRINCIPLES.md`; `PROGRESS.md` is the session handoff.
- Architecture guards: `src/test/java/.../architecture/ArchitectureTest.java` (runs in `make test`/`make check`);
  pre-existing violations are frozen in `src/test/resources/archunit_store/`, which may only shrink.
