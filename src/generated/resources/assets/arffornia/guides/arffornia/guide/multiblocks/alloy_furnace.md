---
navigation:
  title: Alloy Furnace
  parent: multiblocks/index.md
  icon: arffornia:alloy_crucible
item_ids:
  - arffornia:alloy_crucible
  - arffornia:gunmetal_ingot
---

# Alloy Furnace

Build the structure, then finish with the last step: right-click the <ItemLink id="arffornia:alloy_crucible" />, the Wrench in hand.

The Alloy Furnace is a crucible fed by two to four kilns. Run Molten Channels, all at the crucible's height and 16 at most, from the crucible to each kiln. A Smelter Controller stands in the middle of each kiln's front, against its channel. Leave the kilns unformed: use the Wrench on the crucible only.

Each kiln melts one metal. The Gunmetal Ingot takes three: copper, tin and zinc. Build three kilns, as drawn below. With two, the screen says the machine is too small.

A kiln is not laid out like a Smelter: follow the layers below. Its Energy Input Port may be a Firebox or, with Create, a Kinetic Input Port.

## Blocks needed

| Block | Count |
|---|---|
| <ItemLink id="minecraft:bricks" /> | 39 |
| <ItemLink id="arffornia:machine_casing" /> | 27 |
| <ItemLink id="arffornia:energy_input_port" /> | 3 |
| <ItemLink id="arffornia:item_input_port" /> | 3 |
| <ItemLink id="arffornia:item_output_port" /> | 3 |
| <ItemLink id="arffornia:molten_channel" /> | 3 |
| <ItemLink id="arffornia:smelter_controller" /> | 3 |
| <ItemLink id="minecraft:magma_block" /> | 3 |
| <ItemLink id="arffornia:alloy_crucible" /> | 1 |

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
  <Block id="arffornia:machine_casing" x="3" y="0" z="3" />
  <Block id="arffornia:machine_casing" x="4" y="0" z="3" />
  <Block id="arffornia:machine_casing" x="5" y="0" z="3" />
  <Block id="arffornia:machine_casing" x="3" y="0" z="4" />
  <Block id="arffornia:machine_casing" x="4" y="0" z="4" />
  <Block id="arffornia:machine_casing" x="5" y="0" z="4" />
  <Block id="arffornia:machine_casing" x="3" y="0" z="5" />
  <Block id="arffornia:machine_casing" x="4" y="0" z="5" />
  <Block id="arffornia:machine_casing" x="5" y="0" z="5" />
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
  <Block id="arffornia:molten_channel" x="4" y="1" z="2" />
  <Block id="minecraft:bricks" x="6" y="1" z="2" />
  <Block id="arffornia:item_output_port" x="7" y="1" z="2" p:facing="south" />
  <Block id="minecraft:bricks" x="8" y="1" z="2" />
  <Block id="minecraft:bricks" x="3" y="1" z="3" />
  <Block id="arffornia:smelter_controller" x="4" y="1" z="3" />
  <Block id="minecraft:bricks" x="5" y="1" z="3" />
  <Block id="arffornia:item_output_port" x="3" y="1" z="4" p:facing="west" />
  <Block id="minecraft:magma_block" x="4" y="1" z="4" />
  <Block id="arffornia:item_input_port" x="5" y="1" z="4" p:facing="east" />
  <Block id="minecraft:bricks" x="3" y="1" z="5" />
  <Block id="arffornia:energy_input_port" x="4" y="1" z="5" p:facing="south" />
  <Block id="minecraft:bricks" x="5" y="1" z="5" />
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
  <Block id="minecraft:bricks" x="3" y="2" z="3" />
  <Block id="minecraft:bricks" x="4" y="2" z="3" />
  <Block id="minecraft:bricks" x="5" y="2" z="3" />
  <Block id="minecraft:bricks" x="3" y="2" z="4" />
  <Block id="minecraft:bricks" x="4" y="2" z="4" />
  <Block id="minecraft:bricks" x="5" y="2" z="4" />
  <Block id="minecraft:bricks" x="3" y="2" z="5" />
  <Block id="minecraft:bricks" x="4" y="2" z="5" />
  <Block id="minecraft:bricks" x="5" y="2" z="5" />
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
  <Block id="arffornia:machine_casing" x="3" y="0" z="3" />
  <Block id="arffornia:machine_casing" x="4" y="0" z="3" />
  <Block id="arffornia:machine_casing" x="5" y="0" z="3" />
  <Block id="arffornia:machine_casing" x="3" y="0" z="4" />
  <Block id="arffornia:machine_casing" x="4" y="0" z="4" />
  <Block id="arffornia:machine_casing" x="5" y="0" z="4" />
  <Block id="arffornia:machine_casing" x="3" y="0" z="5" />
  <Block id="arffornia:machine_casing" x="4" y="0" z="5" />
  <Block id="arffornia:machine_casing" x="5" y="0" z="5" />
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
  <Block id="arffornia:molten_channel" x="4" y="0" z="2" />
  <Block id="minecraft:bricks" x="6" y="0" z="2" />
  <Block id="arffornia:item_output_port" x="7" y="0" z="2" p:facing="south" />
  <Block id="minecraft:bricks" x="8" y="0" z="2" />
  <Block id="minecraft:bricks" x="3" y="0" z="3" />
  <Block id="arffornia:smelter_controller" x="4" y="0" z="3" />
  <Block id="minecraft:bricks" x="5" y="0" z="3" />
  <Block id="arffornia:item_output_port" x="3" y="0" z="4" p:facing="west" />
  <Block id="minecraft:magma_block" x="4" y="0" z="4" />
  <Block id="arffornia:item_input_port" x="5" y="0" z="4" p:facing="east" />
  <Block id="minecraft:bricks" x="3" y="0" z="5" />
  <Block id="arffornia:energy_input_port" x="4" y="0" z="5" p:facing="south" />
  <Block id="minecraft:bricks" x="5" y="0" z="5" />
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
  <Block id="minecraft:bricks" x="3" y="0" z="3" />
  <Block id="minecraft:bricks" x="4" y="0" z="3" />
  <Block id="minecraft:bricks" x="5" y="0" z="3" />
  <Block id="minecraft:bricks" x="3" y="0" z="4" />
  <Block id="minecraft:bricks" x="4" y="0" z="4" />
  <Block id="minecraft:bricks" x="5" y="0" z="4" />
  <Block id="minecraft:bricks" x="3" y="0" z="5" />
  <Block id="minecraft:bricks" x="4" y="0" z="5" />
  <Block id="minecraft:bricks" x="5" y="0" z="5" />
</GameScene>

### Last step

Hold the <ItemLink id="arffornia:wrench" /> and right-click the <ItemLink id="arffornia:alloy_crucible" />. The blocks become the machine.
