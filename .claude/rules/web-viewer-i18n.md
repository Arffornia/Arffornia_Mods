---
paths:
  - "src/main/java/fr/thegostsniperfr/arffornia/client/web/**"
  - "src/main/java/fr/thegostsniperfr/arffornia/api/**"
  - "src/main/java/fr/thegostsniperfr/arffornia/i18n/**"
  - "src/main/java/fr/thegostsniperfr/arffornia/client/icon/**"
  - "src/main/java/fr/thegostsniperfr/arffornia/network/**"
  - "src/main/resources/assets/arffornia/lang/**"
---

# Website viewer, website text and item icons

- The progression key opens the website viewer in WebGUI's Chromium (`client/web/`, spec 018 D2 a). WebGUI is a required CLIENT dependency (`neoforge.mods.toml`, shipped by Provisioning); servers start without it. In a tutorial plot the page shows the plot's own target, deliveries and quantities: it asks `{type:'tour'}`, answered from `ClientboundTourGoalsPacket` (`TourPage`). There is no other progression screen: when the browser runtime fails, the screen shows an error. `make run-client` needs the WebGUI 2.0.0 jar in `run/mods/` (it is `compileOnly`, so GameTests run without it). One browser per session, loaded on join at 1 fps, `webFps` (30) while open, closed on leaving. The page gets the player's read-only website token through `window.arfforniaQuery` (a CEF message router of ours, answered only for the page origin the server sent), never in a URL; never log it. Targets go page → `ServerboundTargetMilestoneKeyPacket` → rule 3 on the server (`ServerPayloadChecks.canTarget`) → website `set-target` by key; it is the only targeting payload. The page is zoomed by half the GUI scale, capped to keep at least 1280x720 CSS px (`PageZoom`, reapplied on every load end because Chromium drops a zoom set before load), and printable keys go to JCEF with their character (WebGUI 2.0.0 sends none, which JCEF on Linux turns into `Delete`).
- Website text follows the reader's game language (ADR 0009): GETs that bring text back use `ApiHttp.getJson`/`getJsonAsService`
  with the Minecraft language code, which sends `?locale=` and `Accept-Language` (`ApiText`). Server calls use the player's
  `clientInformation().language()`; broadcasts pick per recipient (`MilestoneAnnouncement`, `ShopAnnouncement`).
  A language change is picked up: title news is refetched and cached per locale (`arffornia/news.<locale>.json`), the
  WebGUI page reloads on the next open, `TargetNameSync` resends the HUD target. Show fetched text with `WebsiteText.of`.
- Item icons for the website come from the client itself: `-Darffornia.exportItemIcons=<dir>` renders every item at
  the title screen by registry id (`client/icon/ItemIconExport`), writes `manifest.json` and quits. Run it through
  Arffornia_Website `scripts/icons/export.sh`; renders that need a level or player are listed as `failed`.
