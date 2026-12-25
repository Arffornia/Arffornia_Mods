---
navigation:
  title: Make machines turn
  parent: getting-started/index.md
  position: 25
  icon: create:water_wheel
item_ids:
  - create:water_wheel
  - create:shaft
  - create:cogwheel
  - create:large_cogwheel
  - create:gearbox
  - create:mechanical_press
  - create:depot
  - create:mechanical_mixer
  - create:basin
---

# Make machines turn

Create's machines use no electricity. Something turns, and parts that touch pass the turn on.

## First machine: the press

<GameScene zoom="4">
  <Block id="create:water_wheel" x="2" y="2" z="4" p:facing="south" />
  <Block id="create:shaft" x="2" y="2" z="3" p:axis="z" />
  <Block id="create:large_cogwheel" x="2" y="2" z="2" p:axis="z" />
  <Block id="create:mechanical_press" x="2" y="2" z="1" p:facing="south" />
  <Block id="create:depot" x="2" y="0" z="1" />
</GameScene>

1. Place the <ItemLink id="create:water_wheel" />. Pour a bucket of water beside it, one block higher, so that the water runs over the wheel.
2. Add a <ItemLink id="create:shaft" /> on its side, in line with its centre, then a <ItemLink id="create:large_cogwheel" />.
3. Put the <ItemLink id="create:mechanical_press" /> at the end of the line.
4. Put a <ItemLink id="create:depot" /> under the press, with **one empty block** between them.
5. Right-click the depot with iron ingots. Each one becomes an <ItemLink id="create:iron_sheet" />. Take them back with an empty hand.

## Second machine: the mixer

The <ItemLink id="create:mechanical_mixer" /> wants 32 turns a minute and the wheel gives 8. A large cogwheel that drives a small one doubles the speed. Do it twice.

<GameScene zoom="3">
  <Block id="create:water_wheel" x="2" y="2" z="4" p:facing="south" />
  <Block id="create:shaft" x="2" y="2" z="3" p:axis="z" />
  <Block id="create:large_cogwheel" x="2" y="2" z="2" p:axis="z" />
  <Block id="create:mechanical_press" x="2" y="2" z="1" p:facing="south" />
  <Block id="create:depot" x="2" y="0" z="1" />
  <Block id="create:cogwheel" x="1" y="3" z="2" p:axis="z" />
  <Block id="create:shaft" x="1" y="3" z="1" p:axis="z" />
  <Block id="create:gearbox" x="1" y="3" z="0" p:axis="x" />
  <Block id="create:shaft" x="1" y="4" z="0" p:axis="y" />
  <Block id="create:large_cogwheel" x="1" y="5" z="0" p:axis="y" />
  <Block id="create:mechanical_mixer" x="0" y="5" z="1" />
  <Block id="create:basin" x="0" y="3" z="1" />
</GameScene>

1. Set a small <ItemLink id="create:cogwheel" /> diagonally against the large one: 16.
2. Go up with a <ItemLink id="create:shaft" />, a <ItemLink id="create:gearbox" /> to turn the corner, and a second shaft.
3. End with a second <ItemLink id="create:large_cogwheel" />, lying flat, diagonally against the mixer: 32.
4. Put a <ItemLink id="create:basin" /> under the mixer, with **one empty block** between them. Throw the items in: a right-click does nothing.

One water wheel runs both machines.

## See it move

Point at a Create item in your inventory and hold `W`: a short animated scene shows how to place it.
