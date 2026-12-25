---
navigation:
  title: Power several machines
  parent: getting-started/index.md
  position: 31
  icon: mekanism:basic_universal_cable
item_ids:
  - mekanism:basic_universal_cable
  - mekanism:metallurgic_infuser
  - mekanism:ingot_steel
  - mekanism:enriched_iron
---

# Power several machines

A cable carries electricity to **every machine that touches it**.

<GameScene zoom="4">
  <Block id="mekanismgenerators:heat_generator" x="0" y="0" z="0" p:facing="east" />
  <Block id="mekanism:basic_universal_cable" x="1" y="0" z="0" />
  <Block id="mekanism:basic_universal_cable" x="2" y="0" z="0" />
  <Block id="mekanism:basic_universal_cable" x="3" y="0" z="0" />
  <Block id="mekanism:basic_universal_cable" x="4" y="0" z="0" />
  <Block id="mekanism:metallurgic_infuser" x="1" y="1" z="0" p:facing="north" />
  <Block id="mekanism:enrichment_chamber" x="2" y="1" z="0" p:facing="north" />
  <Block id="ae2:inscriber" x="3" y="1" z="0" p:facing="north" />
  <Block id="ae2:charger" x="4" y="1" z="0" p:facing="north" />
</GameScene>

1. Start the cable at the **front** of the <ItemLink id="mekanismgenerators:heat_generator" />. See [First electricity](electricity.md) to place it safely.
2. Run it past your machines. Nothing to set: any side works, except the face of AE2 machines.
3. A machine is slow? They share the power. Add a second generator on the same cable.

## Make the cable

<ItemLink id="mekanism:ingot_steel" /> × 2, with <ItemLink id="minecraft:redstone" /> × 1 between them: you get 8 cables.

**Not the steel of the Smelter.** Crucible steel does not work here. This one comes from the <ItemLink id="mekanism:metallurgic_infuser" />, your first machine. It needs no cable: put it right in front of the generator.

1. Put <ItemLink id="minecraft:charcoal" /> in its small slot on the left, and iron ingots in the middle. You get <ItemLink id="mekanism:enriched_iron" />.
2. Put the enriched iron back in the middle. You get <ItemLink id="mekanism:dust_steel" />.
3. Smelt the dust in a furnace.

One charcoal is enough for one steel ingot.
