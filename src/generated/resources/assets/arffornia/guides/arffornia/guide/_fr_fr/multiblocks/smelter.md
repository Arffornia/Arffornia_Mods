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

La Fonderie brûle du charbon ou n'importe quel combustible de four : mets-le dans le Foyer, la trappe sous la fenêtre du feu, à la main ou avec un entonnoir. Le minerai entre par le Port d'entrée d'objets au milieu du sommet, sous la trémie : un entonnoir posé dessus l'alimente. Les lingots sortent par le Port de sortie d'objets, en bas du côté du bec de coulée. Elle n'utilise pas d'électricité. Avec Create, un Port d'entrée cinétique tourné à 32 tr/min ou plus peut prendre la place du Foyer.

Une brique de la couche du milieu peut être un Port de sortie de fluide. La Fonderie en a besoin pour garder le goudron de bois : vide-le avec un seau ou un tuyau.

## Blocs nécessaires

| Bloc | Quantité |
|---|---|
| <ItemLink id="minecraft:bricks" optional /> | 15 |
| <ItemLink id="arffornia:machine_casing" optional /> | 7 |
| <ItemLink id="arffornia:firebox" optional /> | 1 |
| <ItemLink id="arffornia:item_input_port" optional /> | 1 |
| <ItemLink id="arffornia:item_output_port" optional /> | 1 |
| <ItemLink id="arffornia:smelter_controller" optional /> | 1 |
| <ItemLink id="minecraft:magma_block" optional /> | 1 |

## Structure complète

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

## Couche par couche

### Couche 1 sur 3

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

### Couche 2 sur 3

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

### Couche 3 sur 3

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
