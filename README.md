# Arffornia (NeoForge mod)

Official mod of the Arffornia Minecraft server (MC **1.21.1**, NeoForge **21.1.x**), installed on both the server and
the client. It implements the progression gameplay: a graph of milestones (stages, unlocks, requirements) stored and
edited on the Arffornia website, the **Space Elevator** that completes milestones from delivered items, milestone-locked
crafting recipes (`arffornia:staged`), the multiblock machines, recipe banning for gated items, shop/vote reward claiming,
FTB Teams sync, an in-game progression viewer (key `G`, the website page in the WebGUI embedded browser, required on the client), a HUD target label and JEI integration.
It talks to the Laravel website API (`ApiConfig.baseUrl`) over HTTP.

Architecture docs: https://arffornia.github.io/docs/components/mod/

## Requirements
- JDK 21 (Temurin recommended). Gradle is provided by the wrapper.
- ~2 GB of RAM for Gradle; the first build downloads and decompiles Minecraft (several minutes).
- Optional at runtime: FTB Teams (team sync), JEI (recipe view).

## Quickstart
```sh
make check          # ./gradlew build: compile, tests, jar
make run-client     # dev client (runs/ is git-ignored)
make run-server     # dev dedicated server
```
The jar is written to `build/libs/arffornia.jar`.

## Commands
| Command | What it does |
|---|---|
| `make check` | `./gradlew build` (what CI runs) |
| `make build` | Build the jar only |
| `make test` | JUnit tests |
| `make gametest` | `runGameTestServer`, headless GameTests |
| `make data` | Datagen into `src/generated/resources` |
| `make run-client` / `make run-server` | Dev runs |

All targets cap Gradle at 2 GB and disable the daemon; override with `GRADLE_ARGS=...`.

## Configuration
Two config files. `config/arffornia-common.toml` (shipped to clients too, no secrets):

| Section / key | Meaning |
|---|---|
| `api.baseUrl` | Website API base URL (prod `https://arffornia.com/api`) |
| `rewards.allowedPermissionPrefixes` | LuckPerms nodes a reward may grant (default `cosmetic.`, `arffornia.reward.`) |
| `rewards.allowedRankGroups` | LuckPerms groups a reward may add (default empty: rank rewards stay pending) |

`config/arffornia-server.toml` (created and read **only on a dedicated server**; clients never have it):

| Section / key | Meaning |
|---|---|
| `api.clientId`, `api.clientSecret` | Website service-account credentials |

With empty credentials the authenticated API calls stay disabled (logged at start). In production the server file is templated by [Arffornia_Provisioning](https://github.com/Arffornia/Arffornia_Provisioning) (`config/server/...`). Never commit real values.

## Rewards
Shop, vote and daily-streak rewards come from the website API (`/api/rewards/*`, service account with the
`reward_service` role) as typed entries: `item`, `permission`, `rank`, `lucky_box`, `key` (crate keys); `currency`
and `cosmetic` entries are already applied by the website. Nothing is run as a command.
The mod lists a player's pending rewards, claims each one with an idempotency key, then delivers it: items go to the
inventory (overflow drops at the player's feet), LuckPerms changes go through its API, and a lucky box `ns:path`
rolls the loot table `data/ns/loot_table/lucky_box/path.json` (default `arffornia:streak` ships with the mod; a
datapack can override it). A reward with an unknown type, item, box, node or group is not claimed and stays pending.
On join the mod records the daily connection, which queues the streak reward on the website.

In production the server file is templated by
[Arffornia_Provisioning](https://github.com/Arffornia/Arffornia_Provisioning) (`config/server/...`) and the client file
ships with empty secrets (`config/launcher/...`). Never commit real values.

## In-game commands
`/arffornia progression ...` (admin: add/remove/list milestones, set requirements, move items) and
`/arffornia shop claim_reward` (players). Permissions are checked in `util/Permissions.java`.
`/gm0` to `/gm3 [players]` are short forms of `/gamemode`, open to whoever may use it.

## Release process
Bump `mod_version` in `gradle.properties`, merge to `main`, then push a tag `vX.Y.Z`. The `Build` workflow runs
`./gradlew githubRelease`, which attaches `arffornia.jar` to a GitHub release. Provisioning downloads that asset.

## Contributing
See [CONTRIBUTING.md](CONTRIBUTING.md) and [AGENTS.md](AGENTS.md). Security issues: [SECURITY.md](SECURITY.md).

## License
Code: [MIT](LICENSE), © Brian Perret and Arffornia contributors.
Textures, models and other art under `src/main/resources/assets/arffornia/`: [CC BY 4.0](LICENSE-ASSETS);
credit "Brian Perret and Arffornia contributors". The sounds are part of it: they are computed by `tools/sounds` of
Arffornia_Assets (`docs/SOUNDS.md` there), with no recording and no downloaded sample.
`TEMPLATE_LICENSE.txt` is the NeoForge MDK template's MIT license; it stays because the build files derive from the MDK.

NOT AN OFFICIAL MINECRAFT PRODUCT. NOT APPROVED BY OR ASSOCIATED WITH MOJANG OR MICROSOFT.
Minecraft mappings are covered by the [Mojang mappings license](https://github.com/NeoForged/NeoForm/blob/main/Mojang.md).
