---
navigation:
  title: Faire tourner les machines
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

# Faire tourner les machines

Les machines de Create n'utilisent pas d'électricité. Quelque chose tourne, et les pièces qui se touchent se passent le mouvement.

## Première machine : la presse

<GameScene zoom="4">
  <Block id="create:water_wheel" x="2" y="2" z="4" p:facing="south" />
  <Block id="create:shaft" x="2" y="2" z="3" p:axis="z" />
  <Block id="create:large_cogwheel" x="2" y="2" z="2" p:axis="z" />
  <Block id="create:mechanical_press" x="2" y="2" z="1" p:facing="south" />
  <Block id="create:depot" x="2" y="0" z="1" />
</GameScene>

1. Pose la <ItemLink id="create:water_wheel" />. Verse un seau d'eau à côté, un bloc plus haut, pour que l'eau coule sur la roue.
2. Ajoute un <ItemLink id="create:shaft" /> sur son côté, dans l'axe de son centre, puis une <ItemLink id="create:large_cogwheel" />.
3. Mets la <ItemLink id="create:mechanical_press" /> au bout de la ligne.
4. Mets un <ItemLink id="create:depot" /> sous la presse, avec **un bloc vide** entre les deux.
5. Clic droit sur le dépôt avec des lingots de fer. Chacun devient une <ItemLink id="create:iron_sheet" />. Reprends-les la main vide.

## Deuxième machine : le mixeur

Le <ItemLink id="create:mechanical_mixer" /> veut 32 tours par minute et la roue en donne 8. Une grande roue dentée qui en entraîne une petite double la vitesse. Fais-le deux fois.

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

1. Pose une petite <ItemLink id="create:cogwheel" /> en diagonale contre la grande : 16.
2. Monte avec un <ItemLink id="create:shaft" />, une <ItemLink id="create:gearbox" /> pour tourner l'angle, et un deuxième rotor.
3. Finis par une deuxième <ItemLink id="create:large_cogwheel" />, à plat, en diagonale contre le mixeur : 32.
4. Mets un <ItemLink id="create:basin" /> sous le mixeur, avec **un bloc vide** entre les deux. Jette les objets dedans : un clic droit ne fait rien.

Une seule roue à eau fait tourner les deux machines.

## Le voir bouger

Pointe un objet de Create dans ton inventaire et garde `W` enfoncé : une petite scène animée montre comment le poser.
