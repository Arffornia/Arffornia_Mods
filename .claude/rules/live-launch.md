---
paths:
  - "src/main/java/fr/thegostsniperfr/arffornia/launch/**"
  - "src/main/java/fr/thegostsniperfr/arffornia/client/launch/**"
  - "src/main/java/fr/thegostsniperfr/arffornia/config/LaunchConfig.java"
  - "src/main/java/fr/thegostsniperfr/arffornia/network/ClientboundLiveLaunchPacket.java"
---

# Live launch (spec 033, section 1)

- Off by default (`liveLaunch.enabled` in `arffornia-common.toml`) until the owner picks a look. Progress made while it is
  off never launches later.
- `Progressions.store` gives every newly stored state to `LiveLaunches.progressed`, whatever completed the milestone
  (Elevator, command, website). `liveLaunch.trigger`: `MILESTONE` (every one) or `STAGE` (only opened stages).
- `LaunchLedger` (SavedData) holds what waits and, forever, what was played, so a repeated website answer cannot launch
  twice. A launch is marked played and the world data written before the packets leave: a crash can lose one, never
  repeat one. The countdown is not saved, so a restart starts it again. An account reset calls `forget`.
- A launch waits until a member is online outside a tutorial plot. Teams that wait during the spacing leave together,
  on one card, at most 3 drawn.
- **Never send an Elevator's position** to a client that does not already hold its chunk: `LiveLaunches.flight` sends a
  bearing rounded to 10 degrees instead, and nothing at all across dimensions.
- With the launch on, the Elevator's `stage_up` animation plays at the launch, not when the stage is detected.
- Tests: `LaunchLedgerTest` (rules over time), `LiveLaunchGameTests` (real store and real packets, one batch per test).
