---
navigation:
  title: Heliostat Field
  parent: multiblocks/index.md
  icon: arffornia:heliostat_receiver
item_ids:
  - arffornia:heliostat_receiver
  - arffornia:heliostat_mirror
  - arffornia:steam_turbine
---

# Heliostat Field

Mirrors on the ground bounce sunlight onto a <ItemLink id="arffornia:heliostat_receiver" optional /> at the top of a tower.
The receiver boils water into steam, and a <ItemLink id="arffornia:steam_turbine" optional /> turns the steam into FE.

<GameScene zoom="3">
  <Block id="arffornia:machine_casing" x="3" y="0" z="3" />
  <Block id="arffornia:machine_casing" x="3" y="1" z="3" />
  <Block id="arffornia:machine_casing" x="3" y="2" z="3" />
  <Block id="arffornia:machine_casing" x="3" y="3" z="3" />
  <Block id="arffornia:heliostat_receiver" x="3" y="4" z="3" />
  <Block id="arffornia:steam_turbine" x="4" y="0" z="3" />
  <Block id="arffornia:heliostat_mirror" x="0" y="0" z="0" />
  <Block id="arffornia:heliostat_mirror" x="3" y="0" z="0" />
  <Block id="arffornia:heliostat_mirror" x="6" y="0" z="0" />
  <Block id="arffornia:heliostat_mirror" x="0" y="0" z="6" />
  <Block id="arffornia:heliostat_mirror" x="3" y="0" z="6" />
  <Block id="arffornia:heliostat_mirror" x="6" y="0" z="6" />
  <Block id="arffornia:heliostat_mirror" x="0" y="0" z="3" />
  <Block id="arffornia:heliostat_mirror" x="6" y="0" z="1" />
</GameScene>

## Build it

1. Put the receiver at the top of a tower and pipe water into it.
2. Place <ItemLink id="arffornia:heliostat_mirror" optional /> blocks around the tower, at most 16 blocks from the receiver.
3. Use the <ItemLink id="arffornia:wrench" optional /> on a mirror, then on the receiver, to link them. A mirror serves one receiver.
4. Pipe the steam from the receiver into a steam turbine. The receiver also pushes steam into a turbine that touches it.

Right-click the receiver to see how many mirrors are in the sun, its heat and its tanks.

## What a mirror needs

- Open sky above it.
- A clear line to the receiver. Glass and leaves let the light through, solid blocks do not.
- Its chunk loaded. A mirror in an unloaded chunk counts again once it is loaded and checked.

The receiver checks one mirror per second, in turn. A broken mirror stops counting at once.

## Sun, weather and caps

- Mirrors give full heat at noon, less in the morning and the evening, and none at night.
- Rain cuts the heat to 40 %, a thunderstorm to 10 %.
- A receiver takes at most **48 mirrors**. Its heat never passes its cap: each mirror adds less than the one before.
  For more power, build another field.
- A steam turbine makes at most 200 FE per tick, from 20 mB of steam.

Steam is `arffornia:steam`, in the `c:steam` tag, so machines from other mods that use that tag accept it.
