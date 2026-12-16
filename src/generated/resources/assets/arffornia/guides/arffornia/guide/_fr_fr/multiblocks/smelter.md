---
navigation:
  title: Fonderie
  parent: multiblocks/index.md
  icon: arffornia:smelter_controller
item_ids:
  - arffornia:smelter_controller
---

# Fonderie

Construis la structure, puis utilise la clé sur <ItemLink id="arffornia:smelter_controller" optional /> pour la former.

Un Foyer peut remplacer le Port d'entrée d'énergie : il brûle du combustible de four pendant que la Fonderie travaille, sans électricité. Mets le combustible à la main ou avec un entonnoir. Avec Create, un Port d'entrée cinétique tourné à 32 tr/min ou plus marche aussi.

Une brique de la couche du milieu peut être un Port de sortie de fluide. La Fonderie en a besoin pour garder le goudron de bois : vide-le avec un seau ou un tuyau.

## Blocs nécessaires

| Bloc | Quantité |
|---|---|
| <ItemLink id="minecraft:bricks" optional /> | 13 |
| <ItemLink id="arffornia:machine_casing" optional /> | 9 |
| <ItemLink id="arffornia:energy_input_port" optional /> | 1 |
| <ItemLink id="arffornia:item_input_port" optional /> | 1 |
| <ItemLink id="arffornia:item_output_port" optional /> | 1 |
| <ItemLink id="arffornia:smelter_controller" optional /> | 1 |
| <ItemLink id="minecraft:magma_block" optional /> | 1 |

## Structure complète

<GameScene zoom="3">
  <Block id="arffornia:machine_casing" x="0" y="0" z="0" />
  <Block id="arffornia:machine_casing" x="1" y="0" z="0" />
  <Block id="arffornia:machine_casing" x="2" y="0" z="0" />
  <Block id="arffornia:machine_casing" x="0" y="0" z="1" />
  <Block id="arffornia:machine_casing" x="1" y="0" z="1" />
  <Block id="arffornia:machine_casing" x="2" y="0" z="1" />
  <Block id="arffornia:machine_casing" x="0" y="0" z="2" />
  <Block id="arffornia:machine_casing" x="1" y="0" z="2" />
  <Block id="arffornia:machine_casing" x="2" y="0" z="2" />
  <Block id="minecraft:bricks" x="0" y="1" z="0" />
  <Block id="arffornia:smelter_controller" x="1" y="1" z="0" />
  <Block id="minecraft:bricks" x="2" y="1" z="0" />
  <Block id="arffornia:item_output_port" x="0" y="1" z="1" />
  <Block id="minecraft:magma_block" x="1" y="1" z="1" />
  <Block id="arffornia:item_input_port" x="2" y="1" z="1" />
  <Block id="minecraft:bricks" x="0" y="1" z="2" />
  <Block id="arffornia:energy_input_port" x="1" y="1" z="2" />
  <Block id="minecraft:bricks" x="2" y="1" z="2" />
  <Block id="minecraft:bricks" x="0" y="2" z="0" />
  <Block id="minecraft:bricks" x="1" y="2" z="0" />
  <Block id="minecraft:bricks" x="2" y="2" z="0" />
  <Block id="minecraft:bricks" x="0" y="2" z="1" />
  <Block id="minecraft:bricks" x="1" y="2" z="1" />
  <Block id="minecraft:bricks" x="2" y="2" z="1" />
  <Block id="minecraft:bricks" x="0" y="2" z="2" />
  <Block id="minecraft:bricks" x="1" y="2" z="2" />
  <Block id="minecraft:bricks" x="2" y="2" z="2" />
</GameScene>

## Couche par couche

### Couche 1 sur 3

<GameScene zoom="4">
  <Block id="arffornia:machine_casing" x="0" y="0" z="0" />
  <Block id="arffornia:machine_casing" x="1" y="0" z="0" />
  <Block id="arffornia:machine_casing" x="2" y="0" z="0" />
  <Block id="arffornia:machine_casing" x="0" y="0" z="1" />
  <Block id="arffornia:machine_casing" x="1" y="0" z="1" />
  <Block id="arffornia:machine_casing" x="2" y="0" z="1" />
  <Block id="arffornia:machine_casing" x="0" y="0" z="2" />
  <Block id="arffornia:machine_casing" x="1" y="0" z="2" />
  <Block id="arffornia:machine_casing" x="2" y="0" z="2" />
</GameScene>

### Couche 2 sur 3

<GameScene zoom="4">
  <Block id="minecraft:bricks" x="0" y="0" z="0" />
  <Block id="arffornia:smelter_controller" x="1" y="0" z="0" />
  <Block id="minecraft:bricks" x="2" y="0" z="0" />
  <Block id="arffornia:item_output_port" x="0" y="0" z="1" />
  <Block id="minecraft:magma_block" x="1" y="0" z="1" />
  <Block id="arffornia:item_input_port" x="2" y="0" z="1" />
  <Block id="minecraft:bricks" x="0" y="0" z="2" />
  <Block id="arffornia:energy_input_port" x="1" y="0" z="2" />
  <Block id="minecraft:bricks" x="2" y="0" z="2" />
</GameScene>

### Couche 3 sur 3

<GameScene zoom="4">
  <Block id="minecraft:bricks" x="0" y="0" z="0" />
  <Block id="minecraft:bricks" x="1" y="0" z="0" />
  <Block id="minecraft:bricks" x="2" y="0" z="0" />
  <Block id="minecraft:bricks" x="0" y="0" z="1" />
  <Block id="minecraft:bricks" x="1" y="0" z="1" />
  <Block id="minecraft:bricks" x="2" y="0" z="1" />
  <Block id="minecraft:bricks" x="0" y="0" z="2" />
  <Block id="minecraft:bricks" x="1" y="0" z="2" />
  <Block id="minecraft:bricks" x="2" y="0" z="2" />
</GameScene>
