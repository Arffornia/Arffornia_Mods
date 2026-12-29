---
navigation:
  title: Double your ores
  parent: getting-started/index.md
  position: 33
  icon: mekanism:enrichment_chamber
item_ids:
  - mekanism:enrichment_chamber
  - mekanism:alloy_infused
  - mekanism:basic_control_circuit
  - mekanism:steel_casing
---

# Double your ores

A furnace makes one ingot from one ore. Send the ore through an <ItemLink id="mekanism:enrichment_chamber" /> first and you get more.

| You put in | You get |
|---|---|
| Raw ore × 3 | Dust × 4, so 4 ingots |
| The ore block itself × 1 | Dust × 2, so 2 ingots |

To bring back the block itself, mine it with a **Silk Touch** pickaxe. Without one, use raw ore: it still pays. Not for copper: one ore drops 2 to 5 raw copper, so mine it without Silk Touch.

<GameScene zoom="4">
  <Block id="mekanismgenerators:heat_generator" x="0" y="0" z="0" p:facing="east" />
  <Block id="mekanism:basic_universal_cable" x="1" y="0" z="0" />
  <Block id="mekanism:basic_universal_cable" x="2" y="0" z="0" />
  <Block id="mekanism:enrichment_chamber" x="2" y="1" z="0" p:facing="north" />
</GameScene>

1. Deliver the goal **Ore doubling** in your Space Elevator: <ItemLink id="arffornia:drive_core" /> × 16, <ItemLink id="arffornia:osmium_lattice" /> × 16 and <ItemLink id="mekanism:ingot_osmium" /> × 64. It unlocks the chamber.
2. Make the chamber, as shown below. Place it against a power cable. In the picture it is the block on top of the cable. See [Power several machines](cables.md).
3. Right-click it and put iron, copper, gold or osmium ore in the **top** slot. Raw ore goes in by 3.
4. Take the dust from the slot on the **right** and smelt it in a furnace. One dust makes one ingot.

## Make the chamber

The first two parts come from the <ItemLink id="mekanism:metallurgic_infuser" />, with redstone in its small slot on the left:

1. Copper ingots in the middle give <ItemLink id="mekanism:alloy_infused" />. You need 4.
2. Osmium ingots in the middle give <ItemLink id="mekanism:basic_control_circuit" />. You need 2.
3. Craft a <ItemLink id="mekanism:steel_casing" />: 4 steel, 4 glass, 1 osmium. The steel is the one of [Power several machines](cables.md).
4. Make <ItemLink id="arffornia:crusher_jaw" /> × 2 in the Assembler, a machine of several blocks. Not built yet? Start with its <ItemLink id="arffornia:assembler_controller" /> and see [Multiblocks](../multiblocks/index.md).
5. Put the parts together on the crafting table. `R` on the <ItemLink id="mekanism:enrichment_chamber" /> shows where each one goes.

The infuser refuses the redstone? It still holds charcoal from the steel. Click **DUMP** under the small slot to empty it.
