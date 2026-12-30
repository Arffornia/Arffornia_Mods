---
paths:
  - "src/main/java/fr/thegostsniperfr/arffornia/client/tutorial/**"
  - "src/main/java/fr/thegostsniperfr/arffornia/client/playthrough/**"
  - "src/main/java/fr/thegostsniperfr/arffornia/tutorial/TutorialUi.java"
  - "src/main/java/fr/thegostsniperfr/arffornia/client/mixin/**"
  - "src/test/playthrough/**"
---

# Tutorial client UI and playthrough (spec 023)

- Tutorial client UI (spec 023 item 5): `tutorial/TutorialUi` is the server side (a `TutorialHooks`: tracker, client
  actions, welcome card on first join, queue and room cards, resume offer, menu; answers through
  `ServerboundTutorialRequestPacket`, client reports through `ServerboundTutorialReportPacket`, client triggers only).
  `client/tutorial/` draws it in the title screen's look (`TutorialPaint`: TTF families, hex plates): `WelcomeScreen`
  (Esc shows a tip naming the menu key and `/tutorial`), `TutorialHud` (tracker next to the target line with a recipe's
  needs and 3x3 grid, the chip until a tutorial starts or the player closes it, queue), `TipToast`, `TutorialMenuScreen`
  (Start: the welcome choices again, tutorials, rules, tips log, settings), `TutorialCardScreen`, `TutorialCamera` (`camera_path`; `camera_tour`: up to 8 captioned shots, 40 s in all, cut through
  black: the opening film, see below), `TutorialHighlights` (block outline and
  beam, slot and `TutorialWidgetHost` widget outlines). A `TutorialWidgetHost` answers `tutorialGuidance(id)`: the boxes to outline and the words to show now, the widget itself only while it answers a click (the Space Elevator outlines the missing items until Launch works). The widget `machine` outlines a machine's own slots in turn (`MachineGuide`: fuel, ingredients, result). Texts expand `%key:<mapping>%`, `%item:<id>%`, `%cap:<key>%` (a key no mapping holds) and `%mouse:left|right%` (`KeyText`): keys show as caps and mouse buttons as icons, never as letters or words (only a mouse button bound with Ctrl, Shift or Alt shows as a cap with its name). What the player picks in F8 or on their path stays on the goal line until done, dropped or replaced (`client/help/Followed`).
  Join a friend (item 9): `tutorial/TutorialFriends` (team request, answer, one teleport) through
  `compat/ftbteams/FTBTeamsJoin` (FTB Teams' own invite and join; the friend's party or a new one), client `FriendScreen`.
  `power_on` and `scene` are drawn by whoever registers `TutorialClient.registerAction`. Keys default to Ctrl+U and
  Ctrl+H (`TutorialKeyDefaults`, checked against `src/test/resources/keys/pack-keys.txt`). During a cinematic the player's body, name tag and
  effect particles are hidden for every viewer, without a potion effect: the server sends `cinematic_body` to
  everyone (`TutorialUi.hideBody`, once when a film starts and once when it ends, never without one; a second start during a film is ignored), the client cancels the render and
  the name tag (`CinematicBodies`) and drops effect particles (`LivingEntityEffectParticlesMixin`). Screenshots: `make tutorial-screens` (EN and FR into `build/tutorials`);
  on NixOS run it as `nix develop -c make tutorial-screens` (the devShell sets `LD_LIBRARY_PATH` and `__GLX_VENDOR_LIBRARY_NAME=mesa` for `Xvfb`).
- A shot's `target` (`from`, `to`: two corners in the plot, whole blocks) is the one thing its caption names: `FilmCallout` outlines it and draws a line from it to
  the caption, projected again each frame. One target per caption, and a caption that names what the shot shows; a shot that sweeps too wide loses it (`TourFilmTest`).
- Opening film (the top-level `preview` of a tutorial's file, only `new_player` has one): it plays by itself once per player, over the first
  step of their first start (`film_shown` in their progress; not on a resume, a restart, or for a friend who joins later), then only from the
  menu. The session never waits for it: the step is already there behind it. Every way out (jump key, leave, disconnect, respawn, another
  world) goes through `TutorialCamera.stop`, which gives back the view, the HUD and the keys. The view leaves the player only after the
  game's loading screen closed, since that screen waits for the ground under the player to be drawn. No step moves the player's camera or
  view, nor turns their head toward a target (owner, 2026-12-23, about the steps only; the film was asked back on 2026-12-29). `TourFilmTest`,
  `TutorialFilmGameTests`.
- Tutorial playthrough (`client/playthrough/`): `nix develop -c make playthrough TUT=new_player|first_steps|first_line|first_line_home` plays a tutorial
  as a player would under Xvfb: real key and mouse events through `xdotool` (current bindings, modifiers included),
  container clicks through the client game mode, walking along a path of visible blocks, text found where it is drawn
  (`ScreenText`, fed by `GuiGraphicsTextMixin` only during a run) and on the viewer page (`PlaythroughWeb`, read-only).
  The player solution is `src/test/playthrough/<id>.json` (actions, clues that must have been on screen, budgets of
  twice the spec targets; a target `line:x,y,z` is a place of the `FirstLine` picture, counted from the Assembler Controller the player placed; `fixtures` only stand for play the tutorial assumes: `chest`, `progression` (the website
  account), `model_snapshot` (milestones with their real cost from the committed model snapshot), `page_state` (the
  page gets the player's state from the dev backend, since the website's state endpoint needs a real token)). `start.after_escape` checks
  the closed welcome card: tip on screen, tracker on the HUD, choices back within `max_inputs`. A failed step is skipped
  only with the tracker's hold-to-skip; `NO_SKIP=1` ends the run instead, so a pass means no skip at all. Dev client runs
  get the pack's WebGUI config (`webgui-config` in the Makefile), so WebGUI's developer HUD stays off. Output: screenshots, `report.json`, `report.md` (per-frame metrics of every
  cinematic, per shot: a cut is counted, not measured as a jump) in `build/playthrough/<id>`; exit 1 when a step fails. The viewer page is the committed
  snapshot of the website's embed page (`src/test/playthrough/web`, refreshed from production with
  `tools/playthrough/refresh-web.sh`, which stops when the site's model differs from `model-snapshot.json`: refresh that one first), served on loopback by `PageServer`; `-PembedUrl=<url>` uses a live website instead.
  `make playthrough` first installs WebGUI's Chromium runtime (`make webgui-runtime`, into `~/.wmc/runtime`), so a run
  needs no network. CI: `playthrough.yml` replays both tutorials on every PR (docs-only changes excepted); a failed run
  uploads the report, the last 20 screenshots, the game logs and any `hs_err` file.
  `expect_guide` proves what the player is told at that moment: `hint` (lang key), and optionally `at` (the block that
  alone is outlined), `outlines` (`widget:<id>` or `item:<id>` on the open screen) and `recipe` (the tracker shows one).
  In the world it also fails when nothing on screen leads to the outlined block, except to a landmark without a trail.
  `wait_screen` with `recipe` wants the recipe beside that screen; `expect_no_screen` wants the world in view and
  `expect_toast` (`text`) a message on screen, `expect_text` any text up to its first argument. `expect_launch_view`
  (`watch_s`, optional `leave`) wants the view on the rocket without a key, and the key that leaves it on screen.
  `start.then` lists actions done after the welcome card; `place` with `against` (a side) sneaks and clicks that neighbour; `wait_item` uses the held item
  on a target until the player has `item`. `point_at` rests the pointer on an item, `take_all` can name one `item`.
  `page_wheel_after_key` (`key`: X key name or code) fails when a wheel event reaches the page with `ctrlKey` after that key is released.
  `page_done` marks the tour's goal as done by the team. A `text` is a lang key, plain text or `{"en", "fr"}`;
  `PLAYTHROUGH_LANG=fr_fr` plays in French, without the clue check (clues are in English). Actions for the rewind and
  the film: `watch_camera` (to its last shot, two screenshots a shot), `pause_button` and `menu_button` (`text`, optional `row`, `confirm`, `expect_step`), `skip_camera`.
- Guided view of a launch (`client/rocket/RocketCamera`): Launch closes the console and opens it for the player who pressed;
  others get the key on screen. The key, damage or death gives the view back. `RocketFilm` places the camera for open land, and
  `rocket/ClearShot` turns each place around the rocket until it is free and sees it (`GuidedViewLandTest`,
  `make scene SCENE=rocket_land`): never move the camera without it.
- Beginner help: `client/keys/BeginnerKeys` lists the keys a newcomer needs; `BeginnerKeysScreen` opens on join while one is
  unset and gives the pack's setting back. `HelpScreen` (key `key.arffornia.help`, F8) answers "What now?" with three
  `help/NextSteps` computed on the server, and plain questions with `client/help/HelpSearch` over `HelpIndex` (topics
  `gui.arffornia.howto.<id>` with their `.words`, guide pages, goal titles, recipes), offline. A new topic is one line in
  `HelpIndex.TOPICS`, its two texts and a line in `HelpSearchTest`. `paths/PathMeeting` shows the four paths after the
  tour (`PathScreen`) to a player without one. Any other player home from the tour, replayed or left, with no tutorial
  running, gets one next action (`NextSteps.afterTour`, `ClientboundAfterTourPacket`): a message with the help key, and
  the quest on the goal line. The website keeps the choice and gives the kit as a pending reward (`PathsClient`).
