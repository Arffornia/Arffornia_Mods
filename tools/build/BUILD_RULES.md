# Builder craft rules for AI-generated zones

Rules an agent follows when it designs a Minecraft zone with `tools/build` (spawn, event arena, boss lair...).
They come from a short read of builder guides (sources at the end) and are written so each one can be checked
on a screenshot or by `tools/build/check.py`. The player-experience rules (wayfinding, landmarks, safe zone) are
in the UX rulebook (HUB-01..HUB-14, REC-*); this file is about craft: what makes a build read as made by a
skilled human and not as "a box with a roof".

| # | Rule | How the DSL helps | Check |
|---|---|---|---|
| B1 | **No flat walls.** A wall longer than 5 blocks has at least 2 depth layers: a plinth at the foot, pilasters or pillars that stand 1 block out, windows set 1 block in, a cornice at the top. | `wall()` draws plinth, pilasters every `bay` blocks, recessed openings and a cornice | Screenshot at eye level: no run of 6+ blocks in one plane |
| B2 | **Depth needs a structural reason** (overhang, buttress, window reveal, sill, frame). Do not add bumps only to break a surface. | Depth comes from `pillar`, `wall(bay=...)`, `roof(overhang=...)`, never random offsets | Review: each protrusion carries something |
| B3 | **Palette of 3-5 blocks per surface role**: one main (60-70 %), one secondary (20-30 %), one accent (5-10 %), plus detail shapes (stairs, slabs, walls) of the same materials. One colour family per zone; the accent is the only saturated colour. | `Palette` roles with weights; accents are a separate role used sparingly | `check.py` prints the block share per role; accent share <= 10 % |
| B4 | **Gradient and weathering**: walls darken toward the ground (heavier, rougher block at the foot, cleaner and lighter above), with a few cracked or mossy blocks where water would sit. Variation is deterministic (seeded hash), so a rebuild gives the same result. | Gradient roles (`grad=[...]` by height) and weighted picks seeded by position | Screenshot: the foot of each wall reads darker than its top |
| B5 | **Roofs overhang** the wall by 1-2 blocks on every side and never meet the wall flush. Pitched roofs use stairs on the slope and slabs on the ridge; flat roofs get a parapet or cornice. Roof underside is not visible as a plain block slab from inside. | `roof_gable(overhang=1..2)`, `roof_barrel`, `roof_sawtooth`, `parapet` | Screenshot: a shadow line under every roof edge |
| B6 | **Frame the volume**: corners, openings and long walls get pillars or posts every 3-5 blocks, in a darker or contrasting block, from the plinth to the cornice. | `pillar()`, `wall(bay=4)` | Top-down or 3/4 shot: rhythm of posts visible |
| B7 | **Scale to a 2-block-tall player**: doors and passages are 3 wide x 4 high at least in public buildings, ceilings 5+ blocks in halls, rails at 1 block, counters at 1 block, steps of half a block (slabs) where people walk. Nothing taller than 3 blocks blocks a sightline that the UX rules need. | Primitives take sizes in blocks; doorways default to 3x4 | Eye-level screenshot: the door is clearly bigger than the player |
| B8 | **Silhouette first**: each building has one readable shape from 60 blocks away (dome, sawtooth, barrel vault, bowl, mast). Two buildings of one zone never share a silhouette. | One roof family per module | Aerial shot: each module nameable by its shape |
| B9 | **Terrain blending**: the build sits in its ground: an organic footprint (never the zone's square), terraces and rock outcrops on the outline, paths that fade into the grass before the edge, groves rather than a scatter of trees. The ground beyond is unknown until placement: mark every footprint column with `ground_at` and the mod fills under it and grades a `blend` ring into the real terrain. | `ground_at()`, `tree()`, zone `meta["blend"]` | Preview on real terrain: `edge_*` cameras show no floating platform and no cut cliff |
| B10 | **Integrated light**: light sources are part of the design (lanterns on posts and chains, shroomlight or froglight inside lamps, light hidden under slabs, in floors behind glass or trapdoors), never torches spammed on walls. The whole walkable area keeps block light >= 1 so no monster spawns. | `lamp()`, `floor_light()`, `ceiling_light()`; check computes the light flood | `check.py`: 0 spawnable dark surfaces in the footprint |
| B11 | **Readable ground plan**: main paths 5 wide, secondary 3 wide, edged with a border block; paths lead the eye to a landmark at their end. Plazas at path junctions. | `path(width, border)` | Top-down shot: paths continuous, branches distinct |
| B12 | **Detail budget**: one decorative point of interest per 16x16 area near the path (rule HUB-12). Detail goes at eye level and at entrances, not everywhere. | Modules place their own few details | Top-down count |
| B13 | **Colour accent per area** (wayfinding): each branch has one accent colour used on its entrance frame, lights and floor inlay, and nowhere else. | `Palette.accent(branch)` | Screenshot of each entrance: accent visible |

## How an agent applies them

1. Pick the palette and the accent per area first (B3, B13); write them in the zone file before any geometry.
2. Block out volumes and paths at full scale (B7, B8, B11), build, preview the aerial and top-down shots.
3. Add depth layers (B1, B2, B5, B6), then light (B10), then terrain edges (B9), then details (B12).
4. After every build: `python3 tools/build/check.py <zone>` and look at every PNG of the preview. Iterate.

## Sources (read 2026-12-08)

- WesterosCraft, *Exteriors* building fundamentals: depth only with structural logic (overhangs, buttresses,
  window reveals, sills); a roof without eaves looks unfinished; avoid long unbroken runs of one block; weather
  materials logically (sun on ridges, water at eaves). https://westeroscraft.com/docs/building/fundamentals/exteriors
- Sportskeeda, *4 best ways to add depth to your Minecraft build* (recessed windows, frames with stairs and
  trapdoors). https://sportskeeda.com/minecraft/4-best-ways-add-depth-minecraft-build
- Sportskeeda, *10 best block palettes* and palette guides (main 60-70 %, secondary 20-30 %, accent 5-10 %; same tone,
  varied texture). https://sportskeeda.com/minecraft/best-block-palettes-next-minecraft-build
- Switchblade Gaming, *Minecraft building tips*: overhangs of 2 blocks, pillars every 3-5 blocks, gradients of
  similar blocks (individual writer's numbers, treated as defaults not laws). https://www.switchbladegaming.com/minecraft/building-tips/
- Minecraft.net, *Make your houses better* (official article on depth, roofs and palettes; read as search
  snippet only). https://www.minecraft.net/en-us/article/make-your-houses-better
- Sportskeeda, *Tips to make your Minecraft base look better*: terraform around the build, custom trees, hide light
  sources under partial blocks. https://sportskeeda.com/minecraft/best-tips-make-minecraft-base-look-better
- Minecraft Wiki, *Mob spawning* (Java): overworld monsters need block light 0 and a solid complete top surface; no
  spawning on glass, trapdoors, leaves, copper grates; bottom slabs are not a complete top surface.
  https://minecraft.wiki/w/Mob_spawning
