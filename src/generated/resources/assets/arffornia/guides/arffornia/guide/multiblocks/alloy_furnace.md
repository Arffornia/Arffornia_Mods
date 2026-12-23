---
navigation:
  title: Alloy Furnace
  parent: multiblocks/index.md
  icon: arffornia:alloy_crucible
item_ids:
  - arffornia:alloy_crucible
---

# Alloy Furnace

Build the structure, then finish with the last step: right-click the <ItemLink id="arffornia:alloy_crucible" optional />, the Wrench in hand.

The Alloy Furnace is a crucible fed by two to four kilns. Run Molten Channels, all at the crucible's height and 16 at most, from the crucible to each kiln. A Smelter Controller stands in the middle of each kiln's front, against its channel. Leave the kilns unformed: use the Wrench on the crucible only.

A kiln is not laid out like a Smelter: follow the layers below. Its Energy Input Port may be a Firebox or, with Create, a Kinetic Input Port.

## Blocks needed

| Block | Count |
|---|---|
| <ItemLink id="minecraft:bricks" optional /> | 26 |
| <ItemLink id="arffornia:machine_casing" optional /> | 18 |
| <ItemLink id="arffornia:energy_input_port" optional /> | 2 |
| <ItemLink id="arffornia:item_input_port" optional /> | 2 |
| <ItemLink id="arffornia:item_output_port" optional /> | 2 |
| <ItemLink id="arffornia:molten_channel" optional /> | 2 |
| <ItemLink id="arffornia:smelter_controller" optional /> | 2 |
| <ItemLink id="minecraft:magma_block" optional /> | 2 |
| <ItemLink id="arffornia:alloy_crucible" optional /> | 1 |

## Whole structure

<GameScene zoom="3">
  <Block id="arffornia:machine_casing" x="0" y="0" z="0" />
  <Block id="arffornia:machine_casing" x="1" y="0" z="0" />
  <Block id="arffornia:machine_casing" x="2" y="0" z="0" />
  <Block id="arffornia:machine_casing" x="6" y="0" z="0" />
  <Block id="arffornia:machine_casing" x="7" y="0" z="0" />
  <Block id="arffornia:machine_casing" x="8" y="0" z="0" />
  <Block id="arffornia:machine_casing" x="0" y="0" z="1" />
  <Block id="arffornia:machine_casing" x="1" y="0" z="1" />
  <Block id="arffornia:machine_casing" x="2" y="0" z="1" />
  <Block id="arffornia:machine_casing" x="6" y="0" z="1" />
  <Block id="arffornia:machine_casing" x="7" y="0" z="1" />
  <Block id="arffornia:machine_casing" x="8" y="0" z="1" />
  <Block id="arffornia:machine_casing" x="0" y="0" z="2" />
  <Block id="arffornia:machine_casing" x="1" y="0" z="2" />
  <Block id="arffornia:machine_casing" x="2" y="0" z="2" />
  <Block id="arffornia:machine_casing" x="6" y="0" z="2" />
  <Block id="arffornia:machine_casing" x="7" y="0" z="2" />
  <Block id="arffornia:machine_casing" x="8" y="0" z="2" />
  <Block id="minecraft:bricks" x="0" y="1" z="0" />
  <Block id="arffornia:item_output_port" x="1" y="1" z="0" />
  <Block id="minecraft:bricks" x="2" y="1" z="0" />
  <Block id="minecraft:bricks" x="6" y="1" z="0" />
  <Block id="arffornia:item_input_port" x="7" y="1" z="0" />
  <Block id="minecraft:bricks" x="8" y="1" z="0" />
  <Block id="arffornia:energy_input_port" x="0" y="1" z="1" p:facing="west" />
  <Block id="minecraft:magma_block" x="1" y="1" z="1" />
  <Block id="arffornia:smelter_controller" x="2" y="1" z="1" p:facing="east" />
  <Block id="arffornia:molten_channel" x="3" y="1" z="1" />
  <Block id="arffornia:alloy_crucible" x="4" y="1" z="1" />
  <Block id="arffornia:molten_channel" x="5" y="1" z="1" />
  <Block id="arffornia:smelter_controller" x="6" y="1" z="1" p:facing="west" />
  <Block id="minecraft:magma_block" x="7" y="1" z="1" />
  <Block id="arffornia:energy_input_port" x="8" y="1" z="1" p:facing="east" />
  <Block id="minecraft:bricks" x="0" y="1" z="2" />
  <Block id="arffornia:item_input_port" x="1" y="1" z="2" p:facing="south" />
  <Block id="minecraft:bricks" x="2" y="1" z="2" />
  <Block id="minecraft:bricks" x="6" y="1" z="2" />
  <Block id="arffornia:item_output_port" x="7" y="1" z="2" p:facing="south" />
  <Block id="minecraft:bricks" x="8" y="1" z="2" />
  <Block id="minecraft:bricks" x="0" y="2" z="0" />
  <Block id="minecraft:bricks" x="1" y="2" z="0" />
  <Block id="minecraft:bricks" x="2" y="2" z="0" />
  <Block id="minecraft:bricks" x="6" y="2" z="0" />
  <Block id="minecraft:bricks" x="7" y="2" z="0" />
  <Block id="minecraft:bricks" x="8" y="2" z="0" />
  <Block id="minecraft:bricks" x="0" y="2" z="1" />
  <Block id="minecraft:bricks" x="1" y="2" z="1" />
  <Block id="minecraft:bricks" x="2" y="2" z="1" />
  <Block id="minecraft:bricks" x="6" y="2" z="1" />
  <Block id="minecraft:bricks" x="7" y="2" z="1" />
  <Block id="minecraft:bricks" x="8" y="2" z="1" />
  <Block id="minecraft:bricks" x="0" y="2" z="2" />
  <Block id="minecraft:bricks" x="1" y="2" z="2" />
  <Block id="minecraft:bricks" x="2" y="2" z="2" />
  <Block id="minecraft:bricks" x="6" y="2" z="2" />
  <Block id="minecraft:bricks" x="7" y="2" z="2" />
  <Block id="minecraft:bricks" x="8" y="2" z="2" />
</GameScene>

## Layer by layer

### Layer 1 of 3

<GameScene zoom="4">
  <Block id="arffornia:machine_casing" x="0" y="0" z="0" />
  <Block id="arffornia:machine_casing" x="1" y="0" z="0" />
  <Block id="arffornia:machine_casing" x="2" y="0" z="0" />
  <Block id="arffornia:machine_casing" x="6" y="0" z="0" />
  <Block id="arffornia:machine_casing" x="7" y="0" z="0" />
  <Block id="arffornia:machine_casing" x="8" y="0" z="0" />
  <Block id="arffornia:machine_casing" x="0" y="0" z="1" />
  <Block id="arffornia:machine_casing" x="1" y="0" z="1" />
  <Block id="arffornia:machine_casing" x="2" y="0" z="1" />
  <Block id="arffornia:machine_casing" x="6" y="0" z="1" />
  <Block id="arffornia:machine_casing" x="7" y="0" z="1" />
  <Block id="arffornia:machine_casing" x="8" y="0" z="1" />
  <Block id="arffornia:machine_casing" x="0" y="0" z="2" />
  <Block id="arffornia:machine_casing" x="1" y="0" z="2" />
  <Block id="arffornia:machine_casing" x="2" y="0" z="2" />
  <Block id="arffornia:machine_casing" x="6" y="0" z="2" />
  <Block id="arffornia:machine_casing" x="7" y="0" z="2" />
  <Block id="arffornia:machine_casing" x="8" y="0" z="2" />
</GameScene>

### Layer 2 of 3

<GameScene zoom="4">
  <Block id="minecraft:bricks" x="0" y="0" z="0" />
  <Block id="arffornia:item_output_port" x="1" y="0" z="0" />
  <Block id="minecraft:bricks" x="2" y="0" z="0" />
  <Block id="minecraft:bricks" x="6" y="0" z="0" />
  <Block id="arffornia:item_input_port" x="7" y="0" z="0" />
  <Block id="minecraft:bricks" x="8" y="0" z="0" />
  <Block id="arffornia:energy_input_port" x="0" y="0" z="1" p:facing="west" />
  <Block id="minecraft:magma_block" x="1" y="0" z="1" />
  <Block id="arffornia:smelter_controller" x="2" y="0" z="1" p:facing="east" />
  <Block id="arffornia:molten_channel" x="3" y="0" z="1" />
  <Block id="arffornia:alloy_crucible" x="4" y="0" z="1" />
  <Block id="arffornia:molten_channel" x="5" y="0" z="1" />
  <Block id="arffornia:smelter_controller" x="6" y="0" z="1" p:facing="west" />
  <Block id="minecraft:magma_block" x="7" y="0" z="1" />
  <Block id="arffornia:energy_input_port" x="8" y="0" z="1" p:facing="east" />
  <Block id="minecraft:bricks" x="0" y="0" z="2" />
  <Block id="arffornia:item_input_port" x="1" y="0" z="2" p:facing="south" />
  <Block id="minecraft:bricks" x="2" y="0" z="2" />
  <Block id="minecraft:bricks" x="6" y="0" z="2" />
  <Block id="arffornia:item_output_port" x="7" y="0" z="2" p:facing="south" />
  <Block id="minecraft:bricks" x="8" y="0" z="2" />
</GameScene>

### Layer 3 of 3

<GameScene zoom="4">
  <Block id="minecraft:bricks" x="0" y="0" z="0" />
  <Block id="minecraft:bricks" x="1" y="0" z="0" />
  <Block id="minecraft:bricks" x="2" y="0" z="0" />
  <Block id="minecraft:bricks" x="6" y="0" z="0" />
  <Block id="minecraft:bricks" x="7" y="0" z="0" />
  <Block id="minecraft:bricks" x="8" y="0" z="0" />
  <Block id="minecraft:bricks" x="0" y="0" z="1" />
  <Block id="minecraft:bricks" x="1" y="0" z="1" />
  <Block id="minecraft:bricks" x="2" y="0" z="1" />
  <Block id="minecraft:bricks" x="6" y="0" z="1" />
  <Block id="minecraft:bricks" x="7" y="0" z="1" />
  <Block id="minecraft:bricks" x="8" y="0" z="1" />
  <Block id="minecraft:bricks" x="0" y="0" z="2" />
  <Block id="minecraft:bricks" x="1" y="0" z="2" />
  <Block id="minecraft:bricks" x="2" y="0" z="2" />
  <Block id="minecraft:bricks" x="6" y="0" z="2" />
  <Block id="minecraft:bricks" x="7" y="0" z="2" />
  <Block id="minecraft:bricks" x="8" y="0" z="2" />
</GameScene>

### Last step

Hold the <ItemLink id="arffornia:wrench" optional /> and right-click the <ItemLink id="arffornia:alloy_crucible" optional />. The blocks become the machine.
