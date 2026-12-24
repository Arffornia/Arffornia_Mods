---
paths:
  - "src/main/java/fr/thegostsniperfr/arffornia/achievement/**"
  - "src/main/java/fr/thegostsniperfr/arffornia/client/achievement/**"
  - "src/main/java/fr/thegostsniperfr/arffornia/trigger/**"
  - "src/main/java/fr/thegostsniperfr/arffornia/paths/**"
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
- Path quests (spec 027, `paths/`) use the same engine: `GoalEvaluator` reads any `Goal` (a badge or a `QuestDef`) with
  `Criteria`. Never write a second evaluator. The catalogue is `GET /api/paths/quests?since=`, cached on disk. A quest
  this server cannot follow (trigger or field absent from `TriggerFields`, unknown condition, item of a missing mod) is
  logged and hidden, never half read: a new trigger or field goes in `TriggerFields` and in the website's
  `trigger-registry.json`.
- A finished quest is stored in the `QUESTS` attachment, then in the `QuestOutbox` (SavedData) with a key that never
  changes, so a retry counts once. `PATHS.reported` holds what the website acknowledged: at a join, what is done but not
  acknowledged goes back in the outbox. A quest of a path the player left is held until they return to it.
