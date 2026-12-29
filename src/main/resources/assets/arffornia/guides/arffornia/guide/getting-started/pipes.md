---
navigation:
  title: Move items with pipes
  parent: getting-started/index.md
  position: 34
  icon: mekanism:basic_logistical_transporter
item_ids:
  - mekanism:basic_logistical_transporter
  - mekanism:basic_mechanical_pipe
  - mekanism:configurator
---

# Move items with pipes

A pipe empties one chest into another, or into a machine. By itself it moves nothing: you choose the end that takes.

![A pipe from the chest on the left to the chest on the right](pipe_direction.png)

1. Join the two chests with <ItemLink id="mekanism:basic_logistical_transporter" />. The pieces connect by themselves.
2. Take a <ItemLink id="mekanism:configurator" />. Hold Shift and aim at the green stripes, right beside the chest you want to **empty**.
3. Still holding Shift, right-click **twice**. The message says **Pull**, and that end becomes thicker, like the left end in the picture.
4. Leave the other end alone. The items leave.

You clicked too much? Keep going: Push, Pull, None, Normal, then Push again.

## Into a machine and out of it

Take the <ItemLink id="mekanism:enrichment_chamber" /> of [Double your ores](ore-doubling.md). Its front is the side that faced you when you placed it. Stand facing that side: items go in on **your left** and come out on **your right**.

- To fill it, bring the pipe to the side on your left. Set Pull at the chest.
- To empty it, start a second pipe at the side on your right. Set Pull at the machine.

## Water and other liquids

Same gesture with a <ItemLink id="mekanism:basic_mechanical_pipe" />: set Pull at the tank you want to empty. This pipe carries no items, and the other one no liquids.

## Make them

- <ItemLink id="mekanism:basic_logistical_transporter" /> × 8: 2 steel and 1 <ItemLink id="mekanism:basic_control_circuit" />.
- <ItemLink id="mekanism:basic_mechanical_pipe" /> × 8: 2 steel and 1 bucket.
- <ItemLink id="mekanism:configurator" />: 2 iron, 1 osmium, 1 steel.

The steel is the one of [Power several machines](cables.md).
