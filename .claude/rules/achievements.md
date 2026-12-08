---
paths:
  - "src/main/java/fr/thegostsniperfr/arffornia/achievement/**"
  - "src/main/java/fr/thegostsniperfr/arffornia/client/achievement/**"
  - "src/main/java/fr/thegostsniperfr/arffornia/trigger/**"
  - "src/main/resources/assets/arffornia/achievements/**"
---

# Achievements (spec 024)

- Achievements (spec 024, `achievement/`): the website is the record and the catalogue's source
  (`GET /api/achievements/catalogue`, cached in `<game>/arffornia/achievements.json`; the jar ships the starting set in
  `assets/arffornia/achievements/catalogue.json`, a copy of Arffornia_Website `resources/achievements/catalogue.json`).
  `Achievements.fire(player, TriggerEvent)` evaluates the game triggers of the `TriggerBus` (hooks in `Multiblocks`,
  `ProgressionEventSender`, `TargetMilestones`, `Progressions.store` for `stage_opened`, `RecipeProcessor`, `CrateOpening`,
  FTB Teams, `trigger/TriggerEvents` for vanilla events); creative and spectator players earn nothing. Unlocks go to the `arffornia:achievements` attachment and the
  `AchievementOutbox` (SavedData, flushed every 20 s, idempotent per player, id and level); a team achievement credits
  every FTB party member at fire time. Web, admin and backfilled unlocks come back as notices every 60 s (one summary
  toast for backfills). Toast and firework are client-only (`client/achievement`), one toast at a time; the screen is
  ours (`/achievements`, pause-menu button). Screenshots: `xvfb-run -a -s "-screen 0 1920x1080x24" make achievement-screens`
  writes the screen and the toasts in EN and FR to `build/achievements`.
