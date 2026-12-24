---
navigation:
  title: Assembleuse
  parent: multiblocks/index.md
  icon: arffornia:assembler_controller
item_ids:
  - arffornia:assembler_controller
---

# Assembleuse

Construis la structure, puis termine par la dernière étape : un clic droit sur <ItemLink id="arffornia:assembler_controller" optional />, la Clé à molette en main.

L'Assembleuse réunit jusqu'à quatre objets et un fluide en une pièce, une pièce à la fois. Mets les objets dans le Port d'entrée d'objets, en haut à gauche, et le goudron de bois dans le Port d'entrée de fluide, derrière l'extrémité droite, avec un seau ou un tuyau. Les pièces avancent sur la ligne et sortent par le Port de sortie d'objets, en bas à droite de la façade.

Le bloc moteur, en bas de l'extrémité gauche, l'alimente. Choisis-en un : le Port d'entrée d'énergie (l'électricité de n'importe quel mod, 2 000 FE par pièce), un Foyer (du combustible de four, un charbon pour huit pièces) ou, avec Create, un Port d'entrée cinétique tourné par un axe à 32 tr/min ou plus. Les trois vont à la même vitesse. Sans combustible, énergie ni rotation, l'Assembleuse attend.

## Ce qu'elle fabrique

| Mets | Reçois |
|---|---|
| 4 <ItemLink id="minecraft:oak_planks" optional />, 100 mB <ItemLink id="arffornia:wood_tar_bucket" optional /> | 4 <ItemLink id="arffornia:tarred_plank" optional /> |
| 1 <ItemLink id="minecraft:copper_ingot" optional />, 1 <ItemLink id="minecraft:string" optional />, 1 <ItemLink id="minecraft:honeycomb" optional /> | 4 <ItemLink id="arffornia:waxed_wire" optional /> |
| 2 <ItemLink id="arffornia:waxed_wire" optional />, 1 <ItemLink id="minecraft:iron_ingot" optional />, 1 <ItemLink id="arffornia:gunmetal_ingot" optional /> | 1 <ItemLink id="arffornia:thermopile" optional /> |
| 2 <ItemLink id="arffornia:crucible_steel_ingot" optional />, 1 <ItemLink id="arffornia:gunmetal_ingot" optional /> | 1 <ItemLink id="arffornia:crusher_jaw" optional /> |
| 1 <ItemLink id="arffornia:galena_crystal" optional />, 1 <ItemLink id="arffornia:waxed_wire" optional />, 1 <ItemLink id="arffornia:gunmetal_ingot" optional /> | 1 <ItemLink id="arffornia:crystal_detector" optional /> |
| 3 <ItemLink id="minecraft:paper" optional />, 100 mB <ItemLink id="arffornia:wood_tar_bucket" optional /> | 1 <ItemLink id="arffornia:polymer_plate" optional /> |
| 6 <ItemLink id="minecraft:bone_meal" optional />, 2 <ItemLink id="minecraft:wheat" optional />, 1 <ItemLink id="arffornia:charged_lens" optional /> | 1 <ItemLink id="arffornia:growth_matrix" optional /> |
| 2 <ItemLink id="arffornia:polymer_plate" optional />, 3 <ItemLink id="arffornia:crucible_steel_ingot" optional />, 1 <ItemLink id="arffornia:gunmetal_ingot" optional /> | 1 <ItemLink id="arffornia:pressure_frame" optional /> |

JEI montre toutes les recettes : appuie sur sa touche des utilisations (U par défaut) sur le contrôleur.

## Blocs nécessaires

| Bloc | Quantité |
|---|---|
| <ItemLink id="arffornia:machine_casing" optional /> | 25 |
| <ItemLink id="arffornia:assembler_controller" optional /> | 1 |
| <ItemLink id="arffornia:energy_input_port" optional /> | 1 |
| <ItemLink id="arffornia:fluid_input_port" optional /> | 1 |
| <ItemLink id="arffornia:item_input_port" optional /> | 1 |
| <ItemLink id="arffornia:item_output_port" optional /> | 1 |

## Structure complète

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

## Couche par couche

### Couche 1 sur 3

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

### Couche 2 sur 3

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

### Couche 3 sur 3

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

### Dernière étape

Prends la <ItemLink id="arffornia:wrench" optional /> en main et fais un clic droit sur <ItemLink id="arffornia:assembler_controller" optional />. Les blocs deviennent la machine.
