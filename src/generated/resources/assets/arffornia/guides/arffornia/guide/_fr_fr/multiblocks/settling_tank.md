---
navigation:
  title: Bassin de décantation
  parent: multiblocks/index.md
  icon: arffornia:settling_tank_controller
item_ids:
  - arffornia:settling_tank_controller
---

# Bassin de décantation

Construis la structure, puis termine par la dernière étape : un clic droit sur <ItemLink id="arffornia:settling_tank_controller" optional />, la Clé à molette en main.

N'importe quelle boîte creuse de Carcasse de bassin de décantation, de 3x3x3 à 9x9x9, convient. Le verre peut remplacer la carcasse au milieu d'une face, jamais sur une arête. Il faut un ou deux Ports d'entrée de fluide, un ou deux Ports de sortie de fluide et un Port de sortie d'objets pour les scories.

Chaque bloc d'air à l'intérieur contient 16 seaux : un bassin de 3x3x3 contient 16 seaux, un bassin de 9x9x9 en contient 5 488. La lave laissée dans le bassin dépose des scories toutes les 10 secondes, jusqu'à 4 à la fois.

## Blocs nécessaires

| Bloc | Quantité |
|---|---|
| <ItemLink id="arffornia:settling_tank_casing" optional /> | 21 |
| <ItemLink id="arffornia:fluid_input_port" optional /> | 1 |
| <ItemLink id="arffornia:fluid_output_port" optional /> | 1 |
| <ItemLink id="arffornia:item_output_port" optional /> | 1 |
| <ItemLink id="arffornia:settling_tank_controller" optional /> | 1 |
| <ItemLink id="minecraft:glass" optional /> | 1 |

## Structure complète

<GameScene zoom="3">
  <Block id="arffornia:settling_tank_casing" x="0" y="0" z="0" />
  <Block id="arffornia:settling_tank_casing" x="1" y="0" z="0" />
  <Block id="arffornia:settling_tank_casing" x="2" y="0" z="0" />
  <Block id="arffornia:settling_tank_casing" x="0" y="0" z="1" />
  <Block id="arffornia:settling_tank_casing" x="1" y="0" z="1" />
  <Block id="arffornia:settling_tank_casing" x="2" y="0" z="1" />
  <Block id="arffornia:settling_tank_casing" x="0" y="0" z="2" />
  <Block id="arffornia:settling_tank_casing" x="1" y="0" z="2" />
  <Block id="arffornia:settling_tank_casing" x="2" y="0" z="2" />
  <Block id="arffornia:settling_tank_casing" x="0" y="1" z="0" />
  <Block id="arffornia:settling_tank_controller" x="1" y="1" z="0" />
  <Block id="arffornia:settling_tank_casing" x="2" y="1" z="0" />
  <Block id="arffornia:fluid_input_port" x="0" y="1" z="1" p:facing="west" />
  <Block id="arffornia:item_output_port" x="2" y="1" z="1" p:facing="east" />
  <Block id="arffornia:settling_tank_casing" x="0" y="1" z="2" />
  <Block id="arffornia:fluid_output_port" x="1" y="1" z="2" p:facing="south" />
  <Block id="arffornia:settling_tank_casing" x="2" y="1" z="2" />
  <Block id="arffornia:settling_tank_casing" x="0" y="2" z="0" />
  <Block id="arffornia:settling_tank_casing" x="1" y="2" z="0" />
  <Block id="arffornia:settling_tank_casing" x="2" y="2" z="0" />
  <Block id="arffornia:settling_tank_casing" x="0" y="2" z="1" />
  <Block id="minecraft:glass" x="1" y="2" z="1" />
  <Block id="arffornia:settling_tank_casing" x="2" y="2" z="1" />
  <Block id="arffornia:settling_tank_casing" x="0" y="2" z="2" />
  <Block id="arffornia:settling_tank_casing" x="1" y="2" z="2" />
  <Block id="arffornia:settling_tank_casing" x="2" y="2" z="2" />
</GameScene>

## Couche par couche

### Couche 1 sur 3

<GameScene zoom="4">
  <Block id="arffornia:settling_tank_casing" x="0" y="0" z="0" />
  <Block id="arffornia:settling_tank_casing" x="1" y="0" z="0" />
  <Block id="arffornia:settling_tank_casing" x="2" y="0" z="0" />
  <Block id="arffornia:settling_tank_casing" x="0" y="0" z="1" />
  <Block id="arffornia:settling_tank_casing" x="1" y="0" z="1" />
  <Block id="arffornia:settling_tank_casing" x="2" y="0" z="1" />
  <Block id="arffornia:settling_tank_casing" x="0" y="0" z="2" />
  <Block id="arffornia:settling_tank_casing" x="1" y="0" z="2" />
  <Block id="arffornia:settling_tank_casing" x="2" y="0" z="2" />
</GameScene>

### Couche 2 sur 3

<GameScene zoom="4">
  <Block id="arffornia:settling_tank_casing" x="0" y="0" z="0" />
  <Block id="arffornia:settling_tank_controller" x="1" y="0" z="0" />
  <Block id="arffornia:settling_tank_casing" x="2" y="0" z="0" />
  <Block id="arffornia:fluid_input_port" x="0" y="0" z="1" p:facing="west" />
  <Block id="arffornia:item_output_port" x="2" y="0" z="1" p:facing="east" />
  <Block id="arffornia:settling_tank_casing" x="0" y="0" z="2" />
  <Block id="arffornia:fluid_output_port" x="1" y="0" z="2" p:facing="south" />
  <Block id="arffornia:settling_tank_casing" x="2" y="0" z="2" />
</GameScene>

### Couche 3 sur 3

<GameScene zoom="4">
  <Block id="arffornia:settling_tank_casing" x="0" y="0" z="0" />
  <Block id="arffornia:settling_tank_casing" x="1" y="0" z="0" />
  <Block id="arffornia:settling_tank_casing" x="2" y="0" z="0" />
  <Block id="arffornia:settling_tank_casing" x="0" y="0" z="1" />
  <Block id="minecraft:glass" x="1" y="0" z="1" />
  <Block id="arffornia:settling_tank_casing" x="2" y="0" z="1" />
  <Block id="arffornia:settling_tank_casing" x="0" y="0" z="2" />
  <Block id="arffornia:settling_tank_casing" x="1" y="0" z="2" />
  <Block id="arffornia:settling_tank_casing" x="2" y="0" z="2" />
</GameScene>

### Dernière étape

Prends la <ItemLink id="arffornia:wrench" optional /> en main et fais un clic droit sur <ItemLink id="arffornia:settling_tank_controller" optional />. Les blocs deviennent la machine.
