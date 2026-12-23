---
navigation:
  title: Smelter
  parent: multiblocks/index.md
  icon: arffornia:smelter_controller
item_ids:
  - arffornia:smelter_controller
---

# Smelter

Build the structure, then finish with the last step: right-click the <ItemLink id="arffornia:smelter_controller" optional />, the Wrench in hand.

The Smelter burns coal or any furnace fuel: put it in the Firebox, the hatch under the fire window, by hand or with a hopper. The ingredients go in through the Item Input Port in the middle of the top, under the crown's hopper: a hopper set on top feeds it. The result comes out of the Item Output Port, low on the tap side. It takes no electricity. With Create, a Kinetic Input Port turned at 32 RPM or more may take the Firebox's place.

One brick of the middle layer may be a Fluid Output Port. The Smelter needs it to keep wood tar: empty it with a bucket or a pipe.

## What it makes

| Put in | Get |
|---|---|
| 4 <ItemLink id="minecraft:oak_log" optional /> | 1 <ItemLink id="minecraft:charcoal" optional />, 250 mB <ItemLink id="arffornia:wood_tar_bucket" optional /> |
| 2 <ItemLink id="minecraft:iron_ingot" optional />, 1 <ItemLink id="minecraft:charcoal" optional /> | 2 <ItemLink id="arffornia:blister_steel_ingot" optional /> |
| 2 <ItemLink id="arffornia:blister_steel_ingot" optional />, 1 <ItemLink id="minecraft:clay_ball" optional /> | 2 <ItemLink id="arffornia:crucible_steel_ingot" optional /> |

JEI shows every recipe: press its uses key (U by default) on the controller.

## Blocks needed

| Block | Count |
|---|---|
| <ItemLink id="minecraft:bricks" optional /> | 15 |
| <ItemLink id="arffornia:machine_casing" optional /> | 7 |
| <ItemLink id="arffornia:firebox" optional /> | 1 |
| <ItemLink id="arffornia:item_input_port" optional /> | 1 |
| <ItemLink id="arffornia:item_output_port" optional /> | 1 |
| <ItemLink id="arffornia:smelter_controller" optional /> | 1 |
| <ItemLink id="minecraft:magma_block" optional /> | 1 |

## Whole structure

<GameScene zoom="3">
  <Block id="arffornia:machine_casing" x="0" y="0" z="0" />
  <Block id="arffornia:firebox" x="1" y="0" z="0" />
  <Block id="arffornia:machine_casing" x="2" y="0" z="0" />
  <Block id="arffornia:item_output_port" x="0" y="0" z="1" p:facing="west" />
  <Block id="arffornia:machine_casing" x="1" y="0" z="1" />
  <Block id="arffornia:machine_casing" x="2" y="0" z="1" />
  <Block id="arffornia:machine_casing" x="0" y="0" z="2" />
  <Block id="arffornia:machine_casing" x="1" y="0" z="2" />
  <Block id="arffornia:machine_casing" x="2" y="0" z="2" />
  <Block id="minecraft:bricks" x="0" y="1" z="0" />
  <Block id="arffornia:smelter_controller" x="1" y="1" z="0" />
  <Block id="minecraft:bricks" x="2" y="1" z="0" />
  <Block id="minecraft:bricks" x="0" y="1" z="1" />
  <Block id="minecraft:magma_block" x="1" y="1" z="1" />
  <Block id="minecraft:bricks" x="2" y="1" z="1" />
  <Block id="minecraft:bricks" x="0" y="1" z="2" />
  <Block id="minecraft:bricks" x="1" y="1" z="2" />
  <Block id="minecraft:bricks" x="2" y="1" z="2" />
  <Block id="minecraft:bricks" x="0" y="2" z="0" />
  <Block id="minecraft:bricks" x="1" y="2" z="0" />
  <Block id="minecraft:bricks" x="2" y="2" z="0" />
  <Block id="minecraft:bricks" x="0" y="2" z="1" />
  <Block id="arffornia:item_input_port" x="1" y="2" z="1" p:facing="up" />
  <Block id="minecraft:bricks" x="2" y="2" z="1" />
  <Block id="minecraft:bricks" x="0" y="2" z="2" />
  <Block id="minecraft:bricks" x="1" y="2" z="2" />
  <Block id="minecraft:bricks" x="2" y="2" z="2" />
</GameScene>

## Layer by layer

### Layer 1 of 3

<GameScene zoom="4">
  <Block id="arffornia:machine_casing" x="0" y="0" z="0" />
  <Block id="arffornia:firebox" x="1" y="0" z="0" />
  <Block id="arffornia:machine_casing" x="2" y="0" z="0" />
  <Block id="arffornia:item_output_port" x="0" y="0" z="1" p:facing="west" />
  <Block id="arffornia:machine_casing" x="1" y="0" z="1" />
  <Block id="arffornia:machine_casing" x="2" y="0" z="1" />
  <Block id="arffornia:machine_casing" x="0" y="0" z="2" />
  <Block id="arffornia:machine_casing" x="1" y="0" z="2" />
  <Block id="arffornia:machine_casing" x="2" y="0" z="2" />
</GameScene>

### Layer 2 of 3

<GameScene zoom="4">
  <Block id="minecraft:bricks" x="0" y="0" z="0" />
  <Block id="arffornia:smelter_controller" x="1" y="0" z="0" />
  <Block id="minecraft:bricks" x="2" y="0" z="0" />
  <Block id="minecraft:bricks" x="0" y="0" z="1" />
  <Block id="minecraft:magma_block" x="1" y="0" z="1" />
  <Block id="minecraft:bricks" x="2" y="0" z="1" />
  <Block id="minecraft:bricks" x="0" y="0" z="2" />
  <Block id="minecraft:bricks" x="1" y="0" z="2" />
  <Block id="minecraft:bricks" x="2" y="0" z="2" />
</GameScene>

### Layer 3 of 3

<GameScene zoom="4">
  <Block id="minecraft:bricks" x="0" y="0" z="0" />
  <Block id="minecraft:bricks" x="1" y="0" z="0" />
  <Block id="minecraft:bricks" x="2" y="0" z="0" />
  <Block id="minecraft:bricks" x="0" y="0" z="1" />
  <Block id="arffornia:item_input_port" x="1" y="0" z="1" p:facing="up" />
  <Block id="minecraft:bricks" x="2" y="0" z="1" />
  <Block id="minecraft:bricks" x="0" y="0" z="2" />
  <Block id="minecraft:bricks" x="1" y="0" z="2" />
  <Block id="minecraft:bricks" x="2" y="0" z="2" />
</GameScene>

### Last step

Hold the <ItemLink id="arffornia:wrench" optional /> and right-click the <ItemLink id="arffornia:smelter_controller" optional />. The blocks become the machine.
