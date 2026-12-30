---
paths:
  - "build.gradle"
  - "settings.gradle"
  - "gradle.properties"
  - "src/main/java/fr/thegostsniperfr/arffornia/config/**"
  - "src/main/java/fr/thegostsniperfr/arffornia/Config.java"
  - "src/main/java/fr/thegostsniperfr/arffornia/gametest/**"
  - "src/test/java/fr/thegostsniperfr/arffornia/**"
  - "src/main/templates/**"
---

# Build, config and GameTests

- The GameTest server also loads the pack mods the Arffornia components consume (Create, Mekanism and Mekanism Generators, AE2, Oritech, IF, PneumaticCraft, Mystical Agriculture, Just Dire Things, IE and their libraries) and the player crafting grids the milestone lock covers (Sophisticated Core and Backpacks, Refined Storage, Crafting Tweaks with Balm, Integrated Terminals with Integrated Dynamics, Cyclops Core and Common Capabilities), and Curios for the accessory slots: `gameTestPackMods` in `build.gradle`, synced into `run/gametest/mods` by `syncGameTestPackMods`, same files as Provisioning's server lock. `ComponentRecipeGameTests` crafts every crafting-table component from those real items; `AssemblerGameTests` makes the Assembler basics by both their base and alternative routes.
- Ids a GameTest stores in the shared server (progressions, recipe and milestone keys, rewards) come from `GameTestIds.next()`, never a counter of the test class (`GameTestIdsTest` enforces it). A test that installs its own `PlotAllocator` runs in its own batch and restores the server's in an `@AfterBatch`. The others share the server's rooms: `GameTestRooms` frees a room as soon as its players disconnect and accepts the offer for a player who waited, so a test must disconnect every player it brought into a plot.
- A test player leaves with `GameTestPlayers.leave` (or `leaveServer`), never `getPlayerList().remove` (`GameTestPlayersTest` enforces it): without the game's disconnect flag, retries and lessons keep running for them and hold over 2 MB each. That class also empties fake players' advancements and cancels Integrated Dynamics' welcome book. The server has 3 GB and stops on OutOfMemoryError; look for what holds players before raising it.
- GameTests run against an in-memory progression backend (see #25, #26).
- `build.gradle` dev client run hardcodes a username/UUID.
- Secrets go in `config/ServerSecretsConfig.java` (`arffornia-server.toml`, registered on `Dist.DEDICATED_SERVER` only). The COMMON
  config is shipped to clients, and SERVER-type configs sync to clients: never put secrets in either.
