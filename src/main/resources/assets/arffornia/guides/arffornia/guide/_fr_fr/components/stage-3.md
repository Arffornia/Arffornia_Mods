---
navigation:
  title: Composants de l'étape 3
  parent: components/index.md
  position: 3
  icon: arffornia:matrix_core
item_ids:
  - arffornia:pressure_frame
  - arffornia:logic_module
  - arffornia:power_pack
  - arffornia:mob_matrix
  - arffornia:control_frame
  - arffornia:living_core
  - arffornia:matrix_core
---

# Composants de l'étape 3

Chaque ingrédient ci-dessous se fabrique pendant l'étape 3. Le composant phare, <ItemLink id="arffornia:matrix_core" />, est celui que le module Noyau de l'étape demande en grande quantité.

## Châssis pressurisé

Deux plaques de polymère tenues dans un cadre riveté de 3 lingots d'acier au creuset avec un raccord en bronze à canon, dans l'assembleuse (<ItemLink id="arffornia:assembler_controller" />). Avec PneumaticCraft, 2 lingots de fer comprimé et un lingot d'acier remplacent l'acier au creuset et le bronze.

**Fixe d'abord la recette.** L'assembleuse démarre dès qu'elle peut fabriquer quelque chose. Si l'acier et le bronze entrent avant les plaques, elle fait une mâchoire de concasseur et ton acier est perdu. Dans son écran, clique sur le bouton « Auto » sous les sorties et choisis le châssis pressurisé : elle attend alors toutes ses pièces.

## Module logique

Du silicium et un cristal de fluix d'AE2 sur une plaque d'or de Create, avec un noyau d'entraînement.

<RecipeFor id="arffornia:logic_module" />

## Bloc d'alimentation

Deux treillis énergétiques, une cellule d'énergie d'AE2, 4 fils cirés et 2 lingots d'acier au creuset pour le boîtier, dans l'assembleuse (<ItemLink id="arffornia:assembler_controller" />). Avec Oritech et Just Dire Things, une batterie avancée et un lingot de ferricore remplacent la cellule, le fil et l'acier.

## Matrice de créatures

2 os, 2 chairs putréfiées et 2 essences d'inferium liés à un lingot d'acier au creuset dans l'assembleuse (<ItemLink id="arffornia:assembler_controller" />). Avec Just Dire Things, un lingot de ferricore remplace l'acier ; avec 3 de chaque ingrédient organique, il en fait deux.

## Châssis de contrôle

Un châssis pressurisé avec un module logique.

<RecipeFor id="arffornia:control_frame" />

## Noyau vivant

Un bloc d'alimentation avec une matrice de créatures.

<RecipeFor id="arffornia:living_core" />

## Noyau matrice

Le composant phare de l'étape 3 : un châssis de contrôle, un noyau vivant et un <ItemLink id="mekanism:clump_osmium" />. Seule la <ItemLink id="mekanism:purification_chamber" /> de Mekanism le fabrique.

- **D'abord l'objectif.** La chambre reste verrouillée tant que ton équipe n'a pas livré l'objectif « Minerai triplé ». Sans lui, le module Noyau de l'étape est impossible à fabriquer : fais-le tôt.
- **Ensuite l'oxygène.** La chambre demande du courant et de l'oxygène. Un <ItemLink id="mekanism:electrolytic_separator" /> sépare l'eau en oxygène et en hydrogène. Aucun objectif ne le verrouille. Donne-lui de l'eau et du courant, puis amène l'oxygène à la chambre avec un <ItemLink id="mekanism:basic_pressurized_tube" />. Dans son écran, clique sur le petit carré « Idle » en bas à gauche, pour que l'hydrogène se vide : une cuve d'hydrogène pleine arrête le séparateur.
- **Du côté droit.** L'oxygène ne sort du séparateur que par un côté : le droit, quand tu regardes sa face avant. Pose la chambre ou le tuyau à cet endroit.
- **Combien de temps.** Un seul <ItemLink id="mekanismgenerators:heat_generator" /> avec de la lave sur quatre côtés fait tourner les deux machines, mais lentement : environ 24 minutes pour tout le module. Deux en mettent environ 12.
- **Combien.** Un osmium brut donne 2 amas et prend 200 mB d'oxygène. Les 32 noyaux du module prennent 16 osmiums bruts et 3 200 mB. Sans séparateur, du silex dans la case en plus de la chambre marche aussi, mais il en faut 20 par osmium brut.

<RecipeFor id="arffornia:matrix_core" />

## Les pièces des autres mods

Quelques objectifs demandent une pièce dont la recette ne dit pas tout.

- **Le laiton** a besoin d'un feu. Pose un brûleur à Blaze sous le bassin du mixeur et donne-lui du charbon.
- **L'essence de terre** se fait dans la chambre d'imprégnation. Les trois piédestaux doivent toucher la chambre, en coin aussi. Reprends leurs objets pour refaire des gemmes source : quand les piédestaux sont pleins, la chambre refuse le lapis.
- **Les éclats de starbuncle** viennent d'un starbuncle sauvage. Jette-lui une pépite d'or et attends quelques secondes.
