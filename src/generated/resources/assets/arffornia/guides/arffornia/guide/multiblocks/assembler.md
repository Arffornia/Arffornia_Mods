---
navigation:
  title: Assembler
  parent: multiblocks/index.md
  icon: arffornia:assembler_controller
item_ids:
  - arffornia:assembler_controller
---

# Assembler

Build the structure, then finish with the last step: right-click the <ItemLink id="arffornia:assembler_controller" optional />, the Wrench in hand.

The Assembler joins up to four items and one fluid into one part, one part at a time. Put the items into the Item Input Port, at the top of the left end, and wood tar into the Fluid Input Port, behind the right end, with a bucket or a pipe. The parts go down the line and come out of the Item Output Port, at the bottom right of the front.

The drive block, at the bottom of the left end, powers it. Pick one: the Energy Input Port (any mod's electricity, 2,000 FE a part), a Firebox (furnace fuel, one coal for eight parts) or, with Create, a Kinetic Input Port turned by a shaft at 32 RPM or more. All three work at the same speed. Without fuel, power or rotation the Assembler waits.

## What it makes

| Put in | Get |
|---|---|
| 4 <ItemLink id="minecraft:oak_planks" optional />, 100 mB <ItemLink id="arffornia:wood_tar_bucket" optional /> | 4 <ItemLink id="arffornia:tarred_plank" optional /> |
| 1 <ItemLink id="minecraft:copper_ingot" optional />, 1 <ItemLink id="minecraft:string" optional />, 1 <ItemLink id="minecraft:honeycomb" optional /> | 4 <ItemLink id="arffornia:waxed_wire" optional /> |
| 2 <ItemLink id="arffornia:waxed_wire" optional />, 1 <ItemLink id="minecraft:iron_ingot" optional />, 1 <ItemLink id="arffornia:gunmetal_ingot" optional /> | 1 <ItemLink id="arffornia:thermopile" optional /> |
| 2 <ItemLink id="arffornia:crucible_steel_ingot" optional />, 1 <ItemLink id="arffornia:gunmetal_ingot" optional /> | 1 <ItemLink id="arffornia:crusher_jaw" optional /> |
| 1 <ItemLink id="arffornia:galena_crystal" optional />, 1 <ItemLink id="arffornia:waxed_wire" optional />, 1 <ItemLink id="arffornia:gunmetal_ingot" optional /> | 1 <ItemLink id="arffornia:crystal_detector" optional /> |
| 3 <ItemLink id="minecraft:paper" optional />, 100 mB <ItemLink id="arffornia:wood_tar_bucket" optional /> | 1 <ItemLink id="arffornia:polymer_plate" optional /> |
| 6 <ItemLink id="minecraft:bone_meal" optional />, 2 <ItemLink id="minecraft:wheat" optional />, 1 <ItemLink id="arffornia:charged_lens" optional /> | 1 <ItemLink id="arffornia:growth_matrix" optional /> |
| 2 <ItemLink id="arffornia:polymer_plate" optional />, 3 <ItemLink id="arffornia:crucible_steel_ingot" optional />, 1 <ItemLink id="arffornia:gunmetal_ingot" optional /> | 1 <ItemLink id="arffornia:pressure_frame" optional /> |

JEI shows every recipe: press its uses key (U by default) on the controller.

## Blocks needed

| Block | Count |
|---|---|
| <ItemLink id="arffornia:machine_casing" optional /> | 25 |
| <ItemLink id="arffornia:assembler_controller" optional /> | 1 |
| <ItemLink id="arffornia:energy_input_port" optional /> | 1 |
| <ItemLink id="arffornia:fluid_input_port" optional /> | 1 |
| <ItemLink id="arffornia:item_input_port" optional /> | 1 |
| <ItemLink id="arffornia:item_output_port" optional /> | 1 |

## Whole structure

<GameScene zoom="3">
  <Block id="arffornia:item_output_port" x="0" y="0" z="0" />
  <Block id="arffornia:machine_casing" x="1" y="0" z="0" />
  <Block id="arffornia:assembler_controller" x="2" y="0" z="0" />
  <Block id="arffornia:machine_casing" x="3" y="0" z="0" />
  <Block id="arffornia:machine_casing" x="4" y="0" z="0" />
  <Block id="arffornia:fluid_input_port" x="0" y="0" z="1" p:facing="south" />
  <Block id="arffornia:machine_casing" x="1" y="0" z="1" />
  <Block id="arffornia:machine_casing" x="2" y="0" z="1" />
  <Block id="arffornia:machine_casing" x="3" y="0" z="1" />
  <Block id="arffornia:energy_input_port" x="4" y="0" z="1" p:facing="east" />
  <Block id="arffornia:machine_casing" x="0" y="1" z="0" />
  <Block id="arffornia:machine_casing" x="1" y="1" z="0" />
  <Block id="arffornia:machine_casing" x="2" y="1" z="0" />
  <Block id="arffornia:machine_casing" x="3" y="1" z="0" />
  <Block id="arffornia:machine_casing" x="4" y="1" z="0" />
  <Block id="arffornia:machine_casing" x="0" y="1" z="1" />
  <Block id="arffornia:machine_casing" x="1" y="1" z="1" />
  <Block id="arffornia:machine_casing" x="2" y="1" z="1" />
  <Block id="arffornia:machine_casing" x="3" y="1" z="1" />
  <Block id="arffornia:machine_casing" x="4" y="1" z="1" />
  <Block id="arffornia:machine_casing" x="0" y="2" z="0" />
  <Block id="arffornia:machine_casing" x="1" y="2" z="0" />
  <Block id="arffornia:machine_casing" x="2" y="2" z="0" />
  <Block id="arffornia:machine_casing" x="3" y="2" z="0" />
  <Block id="arffornia:item_input_port" x="4" y="2" z="0" />
  <Block id="arffornia:machine_casing" x="0" y="2" z="1" />
  <Block id="arffornia:machine_casing" x="1" y="2" z="1" />
  <Block id="arffornia:machine_casing" x="2" y="2" z="1" />
  <Block id="arffornia:machine_casing" x="3" y="2" z="1" />
  <Block id="arffornia:machine_casing" x="4" y="2" z="1" />
</GameScene>

## Layer by layer

### Layer 1 of 3

<GameScene zoom="4">
  <Block id="arffornia:item_output_port" x="0" y="0" z="0" />
  <Block id="arffornia:machine_casing" x="1" y="0" z="0" />
  <Block id="arffornia:assembler_controller" x="2" y="0" z="0" />
  <Block id="arffornia:machine_casing" x="3" y="0" z="0" />
  <Block id="arffornia:machine_casing" x="4" y="0" z="0" />
  <Block id="arffornia:fluid_input_port" x="0" y="0" z="1" p:facing="south" />
  <Block id="arffornia:machine_casing" x="1" y="0" z="1" />
  <Block id="arffornia:machine_casing" x="2" y="0" z="1" />
  <Block id="arffornia:machine_casing" x="3" y="0" z="1" />
  <Block id="arffornia:energy_input_port" x="4" y="0" z="1" p:facing="east" />
</GameScene>

### Layer 2 of 3

<GameScene zoom="4">
  <Block id="arffornia:machine_casing" x="0" y="0" z="0" />
  <Block id="arffornia:machine_casing" x="1" y="0" z="0" />
  <Block id="arffornia:machine_casing" x="2" y="0" z="0" />
  <Block id="arffornia:machine_casing" x="3" y="0" z="0" />
  <Block id="arffornia:machine_casing" x="4" y="0" z="0" />
  <Block id="arffornia:machine_casing" x="0" y="0" z="1" />
  <Block id="arffornia:machine_casing" x="1" y="0" z="1" />
  <Block id="arffornia:machine_casing" x="2" y="0" z="1" />
  <Block id="arffornia:machine_casing" x="3" y="0" z="1" />
  <Block id="arffornia:machine_casing" x="4" y="0" z="1" />
</GameScene>

### Layer 3 of 3

<GameScene zoom="4">
  <Block id="arffornia:machine_casing" x="0" y="0" z="0" />
  <Block id="arffornia:machine_casing" x="1" y="0" z="0" />
  <Block id="arffornia:machine_casing" x="2" y="0" z="0" />
  <Block id="arffornia:machine_casing" x="3" y="0" z="0" />
  <Block id="arffornia:item_input_port" x="4" y="0" z="0" />
  <Block id="arffornia:machine_casing" x="0" y="0" z="1" />
  <Block id="arffornia:machine_casing" x="1" y="0" z="1" />
  <Block id="arffornia:machine_casing" x="2" y="0" z="1" />
  <Block id="arffornia:machine_casing" x="3" y="0" z="1" />
  <Block id="arffornia:machine_casing" x="4" y="0" z="1" />
</GameScene>

### Last step

Hold the <ItemLink id="arffornia:wrench" optional /> and right-click the <ItemLink id="arffornia:assembler_controller" optional />. The blocks become the machine.
