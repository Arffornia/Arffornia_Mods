---
paths:
  - "src/main/java/fr/thegostsniperfr/arffornia/achievement/**"
  - "src/main/java/fr/thegostsniperfr/arffornia/client/achievement/**"
  - "src/main/java/fr/thegostsniperfr/arffornia/trigger/**"
  - "src/main/java/fr/thegostsniperfr/arffornia/paths/**"
  - "src/main/java/fr/thegostsniperfr/arffornia/contract/**"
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
- Contract of the week (spec 033, `contract/`; the website's half is Arffornia_Website `docs/api/contracts.md`): the website
  decides, the mod counts and shows. Same `GoalEvaluator`, same `QuestOutbox`: a share is an entry with a contract number
  and a random UUID, and the count it came from lives in the same file, written before the share leaves. Only a named
  `item_crafted` or `entity_killed` counts (`Contract.COUNTED`): the other triggers fire for a whole team or can be looped.
  `Quests.counts` refuses fake players by identity in the player list, since Create's Deployer goes by its owner's UUID.
  A contract the mod cannot count, or `404`, shows nothing and logs one line. Players read "share" / "part", never "crate".
