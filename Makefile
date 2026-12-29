# Thin wrappers over Gradle (ModDevGradle). Memory is capped for small machines; override with GRADLE_ARGS.
GRADLE ?= ./gradlew
GRADLE_ARGS ?= --no-daemon -Dorg.gradle.jvmargs=-Xmx2g

.PHONY: rocket-model rocket-demo rocket-demo-check scene-gifs scene-gpu perf perf-check perf-models perf-textures perf-client check build test gametest lint data run-client run-server clean screens screens-approve scene achievement-screens tutorial-screens ponder-screens station-screens zone zone-preview spawn-preview capsule-preview playthrough playthrough-deps webgui-runtime gui-lint gui-lint-check

## check: what CI runs (compile + unit tests + jar)
check:
	$(GRADLE) $(GRADLE_ARGS) build

build:
	$(GRADLE) $(GRADLE_ARGS) assemble

## test: unit tests (JUnit)
test:
	$(GRADLE) $(GRADLE_ARGS) test

## gametest: headless GameTest server (exits non-zero when a required test fails)
gametest:
	$(GRADLE) $(GRADLE_ARGS) runGameTestServer

## lint: no linter is configured yet; javac warnings are the lint
lint:
	$(GRADLE) $(GRADLE_ARGS) compileJava

## data: run datagen into src/generated/resources
data:
	$(GRADLE) $(GRADLE_ARGS) runData

run-client:
	$(GRADLE) $(GRADLE_ARGS) runClient

run-server:
	$(GRADLE) $(GRADLE_ARGS) runServer

clean:
	$(GRADLE) $(GRADLE_ARGS) clean

SCREENS_DIRS = earlywindow/build/screens build/screens
# WebGUI is a required client dependency (compileOnly in Gradle); same file as Provisioning's launcher lock.
WEBGUI_JAR = run/screens/mods/webgui-neoforge-2.0.0+mc1.21.1.jar
WEBGUI_URL = https://cdn.modrinth.com/data/tDw1xQja/versions/Vq4172Jo/webgui-neoforge-2.0.0%2Bmc1.21.1.jar
WEBGUI_SHA1 = 415479a12c8a541f3cb7604bc29d9aefc811fd22
# The pack's own WebGUI client config (Provisioning config/launcher/storage/config/webgui/server.json): without it a
# singleplayer dev world shows WebGUI's developer HUD over every screenshot.
# WebGUI downloads its Chromium runtime from Maven Central on first start and gives up on the browser at the first
# error; Central answers 429 to CI runners, sometimes for minutes. This installs it beforehand, as WebGUI's
# NativeInstaller would (same archive, checksum and completion marker), from Google's mirror of Central first.
WMC_RUNTIME_DIR ?= $(HOME)/.wmc/runtime
WMC_CEF = 135.0.20
WMC_JCEF = jcef-ca49ada+cef-135.0.20+ge7de5c3+chromium-135.0.7049.85
WMC_PATH = me/friwi/jcef-natives-linux-amd64/$(subst +,%2B,$(WMC_JCEF))/jcef-natives-linux-amd64-$(subst +,%2B,$(WMC_JCEF)).jar
WMC_MIRRORS = https://maven-central.storage-download.googleapis.com/maven2 https://repo1.maven.org/maven2
WMC_SHA256 = 25248d6063e470ddbb83bb59634d47d6fc8025c75abc921c2525ccb50abdeb2d
WMC_DIR = $(WMC_RUNTIME_DIR)/$(WMC_CEF)/linux-amd64
webgui-config = mkdir -p $(1)/config/webgui && printf '{\n  "autoHudOnJoin": false,\n  "mainMenuUrl": ""\n}\n' > $(1)/config/webgui/server.json

## screens: spec 007 screen tests (needs a display: xvfb-run -a -s "-screen 0 1920x1080x24" make screens)
screens:
	rm -rf $(SCREENS_DIRS) build/screens-report run/screens/arffornia/motd.*.txt run/screens/config/arffornia-client.toml
	$(GRADLE) $(GRADLE_ARGS) :earlywindow:jar :earlywindow:visualTest
	mkdir -p run/screens/mods run/screens/config
	cp earlywindow/build/libs/arffornia-earlywindow.jar run/screens/mods/
	test -f $(WEBGUI_JAR) || curl -fsSL --retry 3 --retry-all-errors --retry-delay 5 -o $(WEBGUI_JAR) $(WEBGUI_URL)
	echo "$(WEBGUI_SHA1)  $(WEBGUI_JAR)" | sha1sum -c --quiet
	$(call webgui-config,run/screens)
	printf 'earlyWindowProvider = "arffornia"\nearlyWindowFBScale = 2\nearlyWindowWidth = 1920\nearlyWindowHeight = 1080\n' > run/screens/config/fml.toml
	mkdir -p run/screens/arffornia
	printf '{"id":1,"title":"Season 2 opens Friday","date":"2026-11-20","url":"http://127.0.0.1:8000/news/1"}' > run/screens/arffornia/news.en.json
	printf '{"id":1,"title":"La saison 2 ouvre vendredi","date":"2026-11-20","url":"http://127.0.0.1:8000/news/1"}' > run/screens/arffornia/news.fr.json
	for lang in en_us fr_fr; do \
		printf 'onboardAccessibility:false\nlang:%s\n' $$lang > run/screens/options.txt && \
		$(GRADLE) $(GRADLE_ARGS) runClientScreens || exit 1; \
	done
	python3 tools/screens/screens.py compare build/screens-report $(SCREENS_DIRS)

## achievement-screens: spec 024 Achievements screen and toasts, EN and FR, into build/achievements (needs a display)
achievement-screens:
	rm -rf build/achievements
	mkdir -p run/screens/mods
	test -f $(WEBGUI_JAR) || curl -fsSL --retry 3 --retry-all-errors --retry-delay 5 -o $(WEBGUI_JAR) $(WEBGUI_URL)
	echo "$(WEBGUI_SHA1)  $(WEBGUI_JAR)" | sha1sum -c --quiet
	$(call webgui-config,run/screens)
	for lang in en_us fr_fr; do \
		printf 'onboardAccessibility:false\nlang:%s\nguiScale:3\n' $$lang > run/screens/options.txt && \
		$(GRADLE) $(GRADLE_ARGS) runClientAchievements || exit 1; \
	done

## tutorial-screens: spec 023 welcome card, HUD, menu and cards, EN and FR, into build/tutorials (needs a display)
tutorial-screens:
	rm -rf build/tutorials
	mkdir -p run/screens/mods
	test -f $(WEBGUI_JAR) || curl -fsSL --retry 3 --retry-all-errors --retry-delay 5 -o $(WEBGUI_JAR) $(WEBGUI_URL)
	echo "$(WEBGUI_SHA1)  $(WEBGUI_JAR)" | sha1sum -c --quiet
	$(call webgui-config,run/screens)
	for lang in en_us fr_fr; do \
		rm -rf run/screens/saves/arffornia-tutorial-screens* && \
		printf 'onboardAccessibility:false\nlang:%s\nguiScale:3\ntutorialStep:none\npauseOnLostFocus:false\n' $$lang > run/screens/options.txt && \
		$(GRADLE) $(GRADLE_ARGS) runClientTutorials || exit 1; \
	done

GUI_LINT_OUT ?= $(CURDIR)/build/gui-lint

GUI_LINT_LANGS ?= en_us fr_fr

## gui-lint: every Arffornia screen and the HUD at GUI scales 1-4 (1080p), 4 (1280x960) and auto (4K), EN and FR, then the checker (tools/gui-lint); report in GUI_LINT_OUT/report.md. GUI_LINT_ONLY=toast,hud shoots only the screens whose name starts so, GUI_LINT_CONFIGS=1080p,4k only the window sizes
gui-lint:
	rm -rf $(GUI_LINT_OUT)/shots $(GUI_LINT_OUT)/diagnostics $(GUI_LINT_OUT)/retries.md run/screens/saves/arffornia-gui-lint*
	mkdir -p run/screens/mods
	test -f $(WEBGUI_JAR) || curl -fsSL --retry 3 --retry-all-errors --retry-delay 5 -o $(WEBGUI_JAR) $(WEBGUI_URL)
	echo "$(WEBGUI_SHA1)  $(WEBGUI_JAR)" | sha1sum -c --quiet
	$(call webgui-config,run/screens)
	for lang in $(GUI_LINT_LANGS); do \
		printf 'onboardAccessibility:false\nlang:%s\nguiScale:2\ntutorialStep:none\npauseOnLostFocus:false\nshowAutosaveIndicator:false\nrenderDistance:4\n' $$lang > run/screens/options.txt && \
		tools/gui-lint/watch-client.sh $(GUI_LINT_OUT) $$lang \
			$(XVFB_RUN) -a -s "-screen 0 3840x2160x24" $(GRADLE) $(GRADLE_ARGS) runClientGuiLint -PguiLintOut=$(GUI_LINT_OUT)/shots -PguiLintOnly=$(GUI_LINT_ONLY) -PguiLintConfigs=$(GUI_LINT_CONFIGS) || exit 1; \
	done
	$(MAKE) gui-lint-check

LESSONS_DIR = run/lessons
LESSONS_OUT ?= $(CURDIR)/build/lessons

.PHONY: lesson-mods lesson-screens lesson-check
lesson-mods:
	$(MAKE) $(WEBGUI_JAR)
	mkdir -p $(LESSONS_DIR)/mods
	echo "$(WEBGUI_SHA1)  $(WEBGUI_JAR)" | sha1sum -c --quiet
	cp $(WEBGUI_JAR) $(LESSONS_DIR)/mods/
	$(call webgui-config,$(LESSONS_DIR))
	$(GRADLE) $(GRADLE_ARGS) syncLessonMods

$(WEBGUI_JAR):
	mkdir -p $(dir $(WEBGUI_JAR))
	curl -fsSL --retry 3 --retry-all-errors --retry-delay 5 -o $(WEBGUI_JAR) $(WEBGUI_URL)

## lesson-screens: the lessons of the help with the pack mods, at every size of the GUI lint, EN and FR, then its checker; report in LESSONS_OUT/lint/report.md
lesson-screens: lesson-mods
	rm -rf $(LESSONS_OUT)/lint $(LESSONS_DIR)/saves
	for lang in $(GUI_LINT_LANGS); do \
		printf 'onboardAccessibility:false\nlang:%s\nguiScale:2\ntutorialStep:none\npauseOnLostFocus:false\nshowAutosaveIndicator:false\nrenderDistance:4\n' $$lang > $(LESSONS_DIR)/options.txt && \
		$(XVFB_RUN) -a -s "-screen 0 3840x2160x24" $(GRADLE) $(GRADLE_ARGS) runClientGuiLint -PguiLintDir=$(LESSONS_DIR) -PguiLintOut=$(LESSONS_OUT)/lint/shots -PguiLintOnly=lesson_ || exit 1; \
		rm -rf $(LESSONS_DIR)/saves; \
	done
	python3 tools/gui-lint/gui_lint.py $(LESSONS_OUT)/lint/shots --report $(LESSONS_OUT)/lint/report.md --json $(LESSONS_OUT)/lint/violations.json

## lesson-check: from the help key to each step of a lesson, turned with the mouse, resources read again, closed and freed; pictures, frame times (real GPU, headless weston) and report.txt in LESSONS_OUT/<lang>
lesson-check: lesson-mods
	for lang in $(GUI_LINT_LANGS); do \
		rm -rf $(LESSONS_OUT)/$$lang $(LESSONS_DIR)/saves && \
		printf 'onboardAccessibility:false\nlang:%s\nguiScale:3\ntutorialStep:none\npauseOnLostFocus:false\nshowAutosaveIndicator:false\nrenderDistance:6\nenableVsync:false\nmaxFps:260\nsoundCategory_master:0.0\n' $$lang > $(LESSONS_DIR)/options.txt && \
		ARF_GPU_WIDTH=1920 ARF_GPU_HEIGHT=1080 $(CURDIR)/tools/perf/gpu-run.sh $(GRADLE) $(GRADLE_ARGS) runClientLessons -PlessonsOut=$(LESSONS_OUT)/$$lang || exit 1; \
		cat $(LESSONS_OUT)/$$lang/report.txt; \
	done

## gui-lint-check: the checker's own tests, then the checker on the last gui-lint shots (fails on a P0 violation)
gui-lint-check:
	python3 -m unittest discover -s tools/gui-lint
	python3 tools/gui-lint/gui_lint.py $(GUI_LINT_OUT)/shots --report $(GUI_LINT_OUT)/report.md --json $(GUI_LINT_OUT)/violations.json

PONDER_OUT ?= $(CURDIR)/build/ponder

STATION_OUT ?= $(CURDIR)/build/station

## station-screens: the Station Compass from the first-join kit, in hand and its tooltip, EN and FR, into STATION_OUT (xvfb)
station-screens:
	rm -rf $(STATION_OUT) run/screens/saves/arffornia-station
	mkdir -p run/screens/mods run/screens/config/webgui/web
	test -f $(WEBGUI_JAR) || curl -fsSL -o $(WEBGUI_JAR) $(WEBGUI_URL)
	echo "$(WEBGUI_SHA1)  $(WEBGUI_JAR)" | sha1sum -c --quiet
	printf '<!doctype html>\n<style>html,body{background:transparent}</style>\n' > run/screens/config/webgui/web/hud.html
	for lang in en_us fr_fr; do \
		printf 'onboardAccessibility:false\nlang:%s\nguiScale:3\npauseOnLostFocus:false\ntutorialStep:none\nrenderDistance:4\n' $$lang > run/screens/options.txt && \
		rm -rf run/screens/saves/arffornia-station && \
		env -u WAYLAND_DISPLAY -u DISPLAY $(XVFB_RUN) -a -s "-screen 0 1920x1080x24" $(GRADLE) $(GRADLE_ARGS) runClientStation -PstationOut=$(STATION_OUT) || exit 1; \
	done

## ponder-screens: spec 023 Ponder scenes (several frames each), tooltips and rules page, EN and FR, into PONDER_OUT (needs a display)
ponder-screens:
	rm -rf $(PONDER_OUT) run/screens/saves/arffornia-ponder
	mkdir -p run/screens/mods
	test -f $(WEBGUI_JAR) || curl -fsSL --retry 3 --retry-all-errors --retry-delay 5 -o $(WEBGUI_JAR) $(WEBGUI_URL)
	echo "$(WEBGUI_SHA1)  $(WEBGUI_JAR)" | sha1sum -c --quiet
	$(call webgui-config,run/screens)
	for lang in en_us fr_fr; do \
		printf 'onboardAccessibility:false\nlang:%s\nguiScale:3\npauseOnLostFocus:false\ntutorialStep:none\nrenderDistance:4\n' $$lang > run/screens/options.txt && \
		rm -rf run/screens/saves/arffornia-ponder && \
		$(GRADLE) $(GRADLE_ARGS) runClientPonder -PponderOut=$(PONDER_OUT) || exit 1; \
	done

## screens-approve: copy the last screens run into src/test/screens/baselines
screens-approve:
	python3 tools/screens/screens.py approve $(SCREENS_DIRS)

SCENE ?= all
SCENE_LANG ?= en_us
SCENE_OUT ?= $(CURDIR)/build/scenes
SCENE_RENDER_DISTANCE ?= 6
SCENE_DIR = run/scene
# Mekanism gives the alloy scenes their tin and bronze; same file and sha1 as Provisioning's launcher lock.
MEKANISM_JAR = $(SCENE_DIR)/mods/Mekanism-1.21.1-10.7.14.79.jar
MEKANISM_URL = https://edge.forgecdn.net/files/6486/993/Mekanism-1.21.1-10.7.14.79.jar
MEKANISM_SHA1 = dcde0b00a50cb9f9965f6f619700347f4c6a2321
# Create gives the tour scene its delivery items and the Water Wheel recipe, and turns the gear of the hand_blocks scene; same file and sha1 as Provisioning's lock.
CREATE_JAR = $(SCENE_DIR)/mods/create-1.21.1-6.0.6.jar
CREATE_URL = https://edge.forgecdn.net/files/6641/610/create-1.21.1-6.0.6.jar
CREATE_SHA1 = 07453cffbd20bdc5acc8ea7afb472bf55538958b
# AE2 gives the gifts scene its meteorite compass and the choices scene its Inscriber; same file and sha1 as Provisioning's lock.
AE2_JAR = $(SCENE_DIR)/mods/appliedenergistics2-19.2.10.jar
AE2_URL = https://edge.forgecdn.net/files/6488/853/appliedenergistics2-19.2.10.jar
AE2_SHA1 = 9a395ab19190a6ab1c18d84b79c9fa9cab55423a
# Draws AE2's Inscriber recipes in JEI for the choices scene; same file and sha1 as Provisioning's lock.
AE2_JEI_JAR = $(SCENE_DIR)/mods/ae2jeiintegration-1.2.0.jar
AE2_JEI_URL = https://edge.forgecdn.net/files/5748/513/ae2jeiintegration-1.2.0.jar
AE2_JEI_SHA1 = 69bfbeca11c604a5da3be548ae582d5afbdc3d17
XVFB_RUN = $(shell command -v xvfb-run || echo nix run nixpkgs\#xvfb-run --)

ZONE ?= station
ZONE_OUT ?= $(CURDIR)/build/$(ZONE)-preview
ZONE_DIR = run/zone

## zone: generate a tools/build zone (structure tiles + manifest into src/main/resources, full and per-module .nbt into build/zones) and check it
zone:
	python3 tools/build/build.py $(ZONE)
	python3 tools/build/check.py $(ZONE)

## zone-preview: screenshots of a zone placed by /arffornia zone place on real terrain (fixed seed, a site with relief), from the manifest cameras, into ZONE_OUT (xvfb)
zone-preview:
	rm -rf $(ZONE_DIR)/saves $(ZONE_OUT)
	mkdir -p $(ZONE_DIR)/mods $(ZONE_DIR)/config
	test -f $(ZONE_DIR)/mods/$(notdir $(WEBGUI_JAR)) || curl -fsSL --retry 3 --retry-all-errors --retry-delay 5 -o $(ZONE_DIR)/mods/$(notdir $(WEBGUI_JAR)) $(WEBGUI_URL)
	echo "$(WEBGUI_SHA1)  $(ZONE_DIR)/mods/$(notdir $(WEBGUI_JAR))" | sha1sum -c --quiet
	printf 'earlyWindowWidth = 1600\nearlyWindowHeight = 900\n' > $(ZONE_DIR)/config/fml.toml
	$(call webgui-config,$(ZONE_DIR))
	printf 'onboardAccessibility:false\nrenderDistance:12\nsimulationDistance:6\npauseOnLostFocus:false\ntutorialStep:none\nlang:en_us\nfov:0.0\n' > $(ZONE_DIR)/options.txt
	$(XVFB_RUN) -a -s "-screen 0 1600x900x24" $(GRADLE) $(GRADLE_ARGS) runClientZone -Pzone=arffornia:$(ZONE) -PzoneOut=$(ZONE_OUT) $(if $(ZONE_CAPSULE),-PzoneCapsule=true)
	cat $(ZONE_OUT)/shots.txt $(if $(ZONE_CAPSULE),,$(ZONE_OUT)/audit.txt) | head -n 30

## spawn-preview: the Arffornia Station spawn (zone station): generate, check, then preview into build/spawn-preview
spawn-preview:
	$(MAKE) zone ZONE=station
	$(MAKE) zone-preview ZONE=station ZONE_OUT=$(CURDIR)/build/spawn-preview

## capsule-preview: the station's milestone capsule (/arffornia station launch) shot as frames from the capsule_* cameras by day and night, then one GIF and a 6-frame contact sheet each into CAPSULE_GIFS
CAPSULE_GIFS ?= $(CURDIR)/docs/station/capsule
# GIF frames are 0.2 s apart: launch, low climb, halfway, near the top, summit flash, summit ring
CAPSULE_SHEET_FRAMES = 003 015 030 045 061 064
capsule-preview:
	$(MAKE) zone-preview ZONE=station ZONE_OUT=$(CURDIR)/build/capsule-preview ZONE_CAPSULE=1
	mkdir -p $(CAPSULE_GIFS)
	for seq in $$(sed -n 's/_00\.png$$//p' $(CURDIR)/build/capsule-preview/shots.txt); do \
		magick -delay 10 -loop 0 $$(ls $(CURDIR)/build/capsule-preview/$${seq}_*.png | sort -V | awk 'NR % 2 == 1') \
			-resize 1000x -fuzz 2% -layers Optimize $(CAPSULE_GIFS)/$$seq.gif || exit 1; \
		rm -rf $(CURDIR)/build/capsule-preview/sheet && mkdir -p $(CURDIR)/build/capsule-preview/sheet; \
		magick $(CAPSULE_GIFS)/$$seq.gif -coalesce $(CURDIR)/build/capsule-preview/sheet/f_%03d.png || exit 1; \
		magick montage $(foreach f,$(CAPSULE_SHEET_FRAMES),$(CURDIR)/build/capsule-preview/sheet/f_$(f).png) \
			-tile 3x2 -geometry 500x+4+4 -background '#111' -quality 85 $(CAPSULE_GIFS)/$${seq}_sheet.jpg || exit 1; \
	done
	ls -la $(CAPSULE_GIFS)

## scene-gpu: the scene on a headless weston with the real GPU (frame times worth comparing, SCENE_WIDTH x SCENE_HEIGHT window, SCENE_FPS_FRAMES frames per _fps shot); never on the desktop
SCENE_FPS_FRAMES ?= 1500
SCENE_WIDTH ?= 1920
SCENE_HEIGHT ?= 1080
scene-gpu:
	ARF_GPU_WIDTH=$(SCENE_WIDTH) ARF_GPU_HEIGHT=$(SCENE_HEIGHT) $(MAKE) scene SCENE=$(SCENE) SCENE_OUT=$(SCENE_OUT) SCENE_LANG=$(SCENE_LANG) XVFB_RUN="$(XVFB_WRAP) $(CURDIR)/tools/perf/gpu-run.sh" GRADLE_ARGS="$(GRADLE_ARGS) -PsceneFpsFrames=$(SCENE_FPS_FRAMES) -PsceneWidth=$(SCENE_WIDTH) -PsceneHeight=$(SCENE_HEIGHT)"

## scene-sound: a launch heard from 20 and from 150 blocks, then the machines, in real time (about 12 min); the sound goes to SCENE_OUT/sound.wav through a sink of its own, never to the speakers, and every sound played is listed in SCENE_OUT/played.txt
.PHONY: scene-sound
scene-sound:
	$(MAKE) scene-gpu SCENE=rocket_sound SCENE_OUT=$(SCENE_OUT) SCENE_LANG=$(SCENE_LANG) SCENE_RENDER_DISTANCE=14 GRADLE_ARGS="$(GRADLE_ARGS) -PsceneTimeoutMs=1080000" XVFB_WRAP=$(CURDIR)/tools/scene/record-sound.sh

## scene-gifs: one GIF per frame sequence (<name>_00.png, <name>_01.png...) of the last scene in SCENE_OUT, 33 ms a frame as shot, the first frame held 0.3 s and the last 1.2 s, GIF_WIDTH px wide, into SCENE_GIFS
SCENE_GIFS ?= $(SCENE_OUT)/gifs
GIF_WIDTH ?= 960
scene-gifs:
	mkdir -p $(SCENE_GIFS)
	for seq in $$(sed -n 's/_00\.png$$//p' $(SCENE_OUT)/shots.txt); do \
		frames=$$(ls $(SCENE_OUT)/$${seq}_*.png | sort -V); \
		magick -loop 0 -delay 30 $$(echo "$$frames" | head -1) -delay 33x1000 $$(echo "$$frames" | sed '1d;$$d') -delay 120 $$(echo "$$frames" | tail -1) \
			-resize $(GIF_WIDTH)x -fuzz 3% -layers Optimize $(SCENE_GIFS)/$$seq.gif || exit 1; \
	done
	ls -la $(SCENE_GIFS)

## rocket-model: bakes the rocket site (meshes, texture, ports, collision, reference motion) from commit ROCKET_REF of the checkout ASSETS
ROCKET_REF ?= HEAD
rocket-model: ROCKET_SRC := $(CURDIR)/build/rocket-model
rocket-model:
	rm -rf $(ROCKET_SRC) && mkdir -p $(ROCKET_SRC)
	git -C $(ASSETS) archive --output=$(ROCKET_SRC)/assets.tar $(ROCKET_REF) concepts/space-elevator-2
	tar xf $(ROCKET_SRC)/assets.tar -C $(ROCKET_SRC) --strip-components=2
	python3 tools/rocket/bake.py $(ROCKET_SRC)/models/c6_rocket.bbmodel $(ROCKET_SRC)
	node tools/rocket/golden.mjs $(ROCKET_SRC) > src/test/resources/rocket/motion.txt
	python3 tools/elevator/platform.py
	git -C $(ASSETS) rev-parse $(ROCKET_REF) > tools/rocket/model-commit.txt

## rocket-demo: opens the game on the desktop in a clearing of a generated landscape with the Space Elevator kit, its materials, the first goals of the real progression and a Create belt; DEMO_RENDER_DISTANCE chunks are drawn
DEMO_RENDER_DISTANCE ?= 16
DEMO_DISPLAY ?= $(CURDIR)/tools/scene/on-desktop.sh
rocket-demo:
	$(MAKE) scene SCENE=rocket_demo SCENE_LANG=$(SCENE_LANG) SCENE_RENDER_DISTANCE=$(DEMO_RENDER_DISTANCE) XVFB_RUN=$(DEMO_DISPLAY)

## rocket-demo-check: plays the demo by itself on a headless weston with the real GPU, from the kit to the bigger site, and writes a picture per step into SCENE_OUT; fails when a step never ends
rocket-demo-check:
	ARF_GPU_WIDTH=$(SCENE_WIDTH) ARF_GPU_HEIGHT=$(SCENE_HEIGHT) $(MAKE) rocket-demo SCENE_OUT=$(SCENE_OUT) SCENE_LANG=$(SCENE_LANG) DEMO_DISPLAY=$(CURDIR)/tools/perf/gpu-run.sh GRADLE_ARGS="$(GRADLE_ARGS) -PscenePilot=true"

## scene: dev screenshots of a built scene (SCENE=smelter|smelter_screen|guide_labels|alloy_furnace|alloy_craft|heliostat|settling_tank|tunnel_kiln|tour|elevator|machine_brick|rocket|rocket_details|rocket_night|rocket_fps|rocket_live|rocket_sound|rocket_play|rocket_view|rocket_land|rocket_film|rocket_far|rocket_bench|stage_opening|hand_blocks|ports|port_faces|hand_machines|machine_smelter|machine_assembler|first_open|gifts|choices|all, SCENE_LANG=en_us|fr_fr) into SCENE_OUT, under xvfb
scene:
	rm -rf $(SCENE_DIR)/saves $(SCENE_OUT)
	mkdir -p $(SCENE_DIR)/mods $(SCENE_DIR)/config $(SCENE_DIR)/arffornia
	test -f $(SCENE_DIR)/mods/$(notdir $(WEBGUI_JAR)) || curl -fsSL --retry 3 --retry-all-errors --retry-delay 5 -o $(SCENE_DIR)/mods/$(notdir $(WEBGUI_JAR)) $(WEBGUI_URL)
	echo "$(WEBGUI_SHA1)  $(SCENE_DIR)/mods/$(notdir $(WEBGUI_JAR))" | sha1sum -c --quiet
	$(call webgui-config,$(SCENE_DIR))
	test -f $(MEKANISM_JAR) || curl -fsSL --retry 3 --retry-all-errors --retry-delay 5 -o $(MEKANISM_JAR) $(MEKANISM_URL)
	echo "$(MEKANISM_SHA1)  $(MEKANISM_JAR)" | sha1sum -c --quiet
	if [ "$(SCENE)" = gifts ] || [ "$(SCENE)" = choices ]; then \
		test ! -f $(AE2_JAR).unused || mv $(AE2_JAR).unused $(AE2_JAR); \
		test -f $(AE2_JAR) || curl -fsSL --retry 3 --retry-all-errors --retry-delay 5 -o $(AE2_JAR) $(AE2_URL); \
		echo "$(AE2_SHA1)  $(AE2_JAR)" | sha1sum -c --quiet; \
	else test ! -f $(AE2_JAR) || mv $(AE2_JAR) $(AE2_JAR).unused; fi
	if [ "$(SCENE)" = choices ]; then \
		test -f $(AE2_JEI_JAR) || curl -fsSL --retry 3 --retry-all-errors --retry-delay 5 -o $(AE2_JEI_JAR) $(AE2_JEI_URL); \
		echo "$(AE2_JEI_SHA1)  $(AE2_JEI_JAR)" | sha1sum -c --quiet; \
	else rm -f $(AE2_JEI_JAR); fi
	if [ "$(SCENE)" = tour ] || [ "$(SCENE)" = hand_blocks ] || [ "$(SCENE)" = port_faces ] || [ "$(SCENE)" = hand_machines ] || [ "$(SCENE)" = machine_smelter ] || [ "$(SCENE)" = machine_assembler ] || [ "$(SCENE)" = gifts ] || [ "$(SCENE)" = choices ] || [ "$(SCENE)" = rocket_demo ]; then \
		test ! -f $(CREATE_JAR).unused || mv $(CREATE_JAR).unused $(CREATE_JAR); \
		test -f $(CREATE_JAR) || curl -fsSL --retry 3 --retry-all-errors --retry-delay 5 -o $(CREATE_JAR) $(CREATE_URL); \
		echo "$(CREATE_SHA1)  $(CREATE_JAR)" | sha1sum -c --quiet; \
	else test ! -f $(CREATE_JAR) || mv $(CREATE_JAR) $(CREATE_JAR).unused; fi
	printf 'earlyWindowWidth = 1600\nearlyWindowHeight = 900\n' > $(SCENE_DIR)/config/fml.toml
	printf 'onboardAccessibility:false\nrenderDistance:$(SCENE_RENDER_DISTANCE)\nsimulationDistance:$(SCENE_RENDER_DISTANCE)\nmaxFps:260\nenableVsync:false\npauseOnLostFocus:false\ntutorialStep:none\nlang:$(SCENE_LANG)\n' > $(SCENE_DIR)/options.txt
	cd tools/scene/recipe-pack && python3 -c "import sys,zipfile,pathlib; z=zipfile.ZipFile(sys.argv[1],'w',zipfile.ZIP_DEFLATED); [z.write(p) for p in sorted(pathlib.Path('.').rglob('*')) if p.is_file()]" $(CURDIR)/$(SCENE_DIR)/arffornia/recipe-pack.zip
	$(XVFB_RUN) -a -s "-screen 0 1600x900x24" $(GRADLE) $(GRADLE_ARGS) runClientScene -Pscene=$(SCENE) -PsceneOut=$(SCENE_OUT)
	[ "$(SCENE)" = rocket_demo ] || cat $(SCENE_OUT)/shots.txt

TUT ?= new_player
# NO_SKIP=1: a failed step ends the run instead of being skipped, so a pass means the tutorial was played without a skip.
NO_SKIP ?=
PLAYTHROUGH_OUT ?= $(CURDIR)/build/playthrough/$(TUT)
PLAYTHROUGH_DIR = run/playthrough
PLAYTHROUGH_LANG ?= en_us
SOPHCORE_JAR = $(PLAYTHROUGH_DIR)/mods/sophisticatedcore-1.21.1-1.3.45.992.jar
SOPHCORE_URL = https://edge.forgecdn.net/files/6555/839/sophisticatedcore-1.21.1-1.3.45.992.jar
SOPHCORE_SHA1 = cb05b974b604a64041c606b57166e57990440a78
SOPHSTORAGE_JAR = $(PLAYTHROUGH_DIR)/mods/sophisticatedstorage-1.21.1-1.4.34.1156.jar
SOPHSTORAGE_URL = https://edge.forgecdn.net/files/6538/426/sophisticatedstorage-1.21.1-1.4.34.1156.jar
SOPHSTORAGE_SHA1 = ad5e962d1834525bb9be3f81a6497ace08e911dc

## webgui-runtime: installs WebGUI's Chromium runtime (linux-amd64) into WMC_RUNTIME_DIR unless it is already there
webgui-runtime:
	@if [ "$$(cat '$(WMC_DIR)/.wmc-complete' 2>/dev/null)" = $(WMC_SHA256) ]; then echo "WebGUI runtime $(WMC_CEF) present in $(WMC_DIR)"; else \
		set -e; tmp=$$(mktemp -d); trap 'rm -rf "$$tmp"' EXIT; \
		for mirror in $(WMC_MIRRORS); do \
			curl -fsSL --retry 3 --retry-all-errors --retry-delay 10 -o "$$tmp/natives.jar" "$$mirror/$(WMC_PATH)" \
				&& echo "$(WMC_SHA256)  $$tmp/natives.jar" | sha256sum -c --quiet && break; \
			rm -f "$$tmp/natives.jar"; \
		done; \
		test -f "$$tmp/natives.jar"; \
		rm -rf '$(WMC_DIR)'; mkdir -p '$(WMC_DIR)'; \
		unzip -p "$$tmp/natives.jar" '*.tar.gz' | tar xz -C '$(WMC_DIR)'; \
		printf '%s' $(WMC_SHA256) > '$(WMC_DIR)/.wmc-complete'; echo "WebGUI runtime $(WMC_CEF) installed in $(WMC_DIR)"; fi

## playthrough-deps: downloads and checks what a playthrough needs (WebGUI's browser runtime, the pack mods it loads)
playthrough-deps: webgui-runtime
	mkdir -p $(PLAYTHROUGH_DIR)/mods $(PLAYTHROUGH_DIR)/config
	test -f $(PLAYTHROUGH_DIR)/mods/$(notdir $(WEBGUI_JAR)) || curl -fsSL --retry 3 --retry-all-errors --retry-delay 5 -o $(PLAYTHROUGH_DIR)/mods/$(notdir $(WEBGUI_JAR)) $(WEBGUI_URL)
	echo "$(WEBGUI_SHA1)  $(PLAYTHROUGH_DIR)/mods/$(notdir $(WEBGUI_JAR))" | sha1sum -c --quiet
	$(call webgui-config,$(PLAYTHROUGH_DIR))
	test -f $(PLAYTHROUGH_DIR)/mods/$(notdir $(CREATE_JAR)) || curl -fsSL --retry 3 --retry-all-errors --retry-delay 5 -o $(PLAYTHROUGH_DIR)/mods/$(notdir $(CREATE_JAR)) $(CREATE_URL)
	echo "$(CREATE_SHA1)  $(PLAYTHROUGH_DIR)/mods/$(notdir $(CREATE_JAR))" | sha1sum -c --quiet
	test -f $(SOPHCORE_JAR) || curl -fsSL --retry 3 --retry-all-errors --retry-delay 5 -o $(SOPHCORE_JAR) $(SOPHCORE_URL)
	echo "$(SOPHCORE_SHA1)  $(SOPHCORE_JAR)" | sha1sum -c --quiet
	test -f $(SOPHSTORAGE_JAR) || curl -fsSL --retry 3 --retry-all-errors --retry-delay 5 -o $(SOPHSTORAGE_JAR) $(SOPHSTORAGE_URL)
	echo "$(SOPHSTORAGE_SHA1)  $(SOPHSTORAGE_JAR)" | sha1sum -c --quiet

## playthrough: plays tutorial TUT (new_player|first_steps|first_line) as a player would, screenshots and report into PLAYTHROUGH_OUT (NO_SKIP=1: no skip allowed; PLAYTHROUGH_LANG=fr_fr: the French texts); run through `nix develop -c` (xdotool, Chromium libraries)
playthrough: playthrough-deps
	rm -rf $(PLAYTHROUGH_DIR)/saves $(PLAYTHROUGH_DIR)/logs $(PLAYTHROUGH_DIR)/crash-reports $(PLAYTHROUGH_DIR)/hs_err_pid*.log $(PLAYTHROUGH_OUT)
	printf 'earlyWindowWidth = 1600\nearlyWindowHeight = 900\n' > $(PLAYTHROUGH_DIR)/config/fml.toml
	printf 'onboardAccessibility:false\nrenderDistance:6\nsimulationDistance:6\nmaxFps:30\npauseOnLostFocus:false\ntutorialStep:none\nguiScale:3\nlang:$(PLAYTHROUGH_LANG)\n' > $(PLAYTHROUGH_DIR)/options.txt
	env -u WAYLAND_DISPLAY -u DISPLAY $(XVFB_RUN) -a -s "-screen 0 1600x900x24" $(GRADLE) $(GRADLE_ARGS) runClientPlaythrough -Ptutorial=$(TUT) -PplaythroughOut=$(PLAYTHROUGH_OUT) $(if $(NO_SKIP),-PnoSkip=true)

PERF_OUT ?= $(CURDIR)/build/perf
PERF_COMMIT = $(shell git rev-parse --short HEAD 2>/dev/null || echo unknown)$(shell git diff --quiet HEAD 2>/dev/null || echo -dirty-$$(git diff HEAD | sha1sum | cut -c1-8))

## perf: spec 032 server benchmark (50 Smelters, Tunnel Kilns, Settling Tanks, Heliostat Field, running accelerator ring, Space Elevator) then the budget gate; JSON and report.md into PERF_OUT (CI=1: CI time factor)
perf:
	rm -f $(PERF_OUT)/server.json $(PERF_OUT)/report.md
	$(GRADLE) $(GRADLE_ARGS) runPerfServer -PperfOut=$(PERF_OUT)/server.json -PperfCommit=$(PERF_COMMIT)
	$(MAKE) perf-check

## perf-check: the budget gate on the last results in PERF_OUT (tools/perf/budgets.json), and the checker's own tests
perf-check:
	python3 -m unittest discover -s tools/perf
	python3 tools/perf/check.py results --server $(PERF_OUT)/server.json $(if $(wildcard $(PERF_OUT)/client.json),--client $(PERF_OUT)/client.json) $(if $(CI),--ci) --report $(PERF_OUT)/report.md

## perf-models: cube and bone budgets of every GeckoLib model (world, distance LOD, GUI cutaway), and no GUI model in a world renderer
perf-models:
	python3 tools/perf/check.py models src/main/resources/assets/arffornia src/main/java

## perf-textures: what our pictures and models cost on the card, computed from the files (needs python3 with numpy and Pillow)
perf-textures:
	python3 tools/perf/textures.py src/main/resources/assets/arffornia src/generated/resources/assets/arffornia

## perf-client: frame times of the perf scene on the real GPU (headless weston on the NVIDIA GLX, tools/perf/gpu-run.sh) into PERF_OUT/client.json; local only
perf-client:
	$(MAKE) scene SCENE=perf SCENE_OUT=$(PERF_OUT)/client-shots SCENE_RENDER_DISTANCE=12 XVFB_RUN=$(CURDIR)/tools/perf/gpu-run.sh
	python3 tools/perf/check.py fps $(PERF_OUT)/client-shots/fps.txt $(PERF_OUT)/client.json --gpu "$$(cat $(PERF_OUT)/client-shots/gpu.txt 2>/dev/null || echo unknown)" --commit $(PERF_COMMIT)
