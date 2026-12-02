---
navigation:
  title: Champ d'héliostats
  parent: multiblocks/index.md
  icon: arffornia:heliostat_receiver
item_ids:
  - arffornia:heliostat_receiver
  - arffornia:heliostat_mirror
  - arffornia:steam_turbine
---

# Champ d'héliostats

Des miroirs posés au sol renvoient la lumière du soleil vers un <ItemLink id="arffornia:heliostat_receiver" optional /> en haut d'une tour.
Le récepteur fait bouillir l'eau en vapeur, et une <ItemLink id="arffornia:steam_turbine" optional /> transforme la vapeur en FE.

<GameScene zoom="3">
  <Block id="arffornia:machine_casing" x="3" y="0" z="3" />
  <Block id="arffornia:machine_casing" x="3" y="1" z="3" />
  <Block id="arffornia:machine_casing" x="3" y="2" z="3" />
  <Block id="arffornia:machine_casing" x="3" y="3" z="3" />
  <Block id="arffornia:heliostat_receiver" x="3" y="4" z="3" />
  <Block id="arffornia:steam_turbine" x="4" y="0" z="3" />
  <Block id="arffornia:heliostat_mirror" x="0" y="0" z="0" />
  <Block id="arffornia:heliostat_mirror" x="3" y="0" z="0" />
  <Block id="arffornia:heliostat_mirror" x="6" y="0" z="0" />
  <Block id="arffornia:heliostat_mirror" x="0" y="0" z="6" />
  <Block id="arffornia:heliostat_mirror" x="3" y="0" z="6" />
  <Block id="arffornia:heliostat_mirror" x="6" y="0" z="6" />
  <Block id="arffornia:heliostat_mirror" x="0" y="0" z="3" />
  <Block id="arffornia:heliostat_mirror" x="6" y="0" z="1" />
</GameScene>

## Le construire

1. Pose le récepteur en haut d'une tour et amène-lui de l'eau par un tuyau.
2. Pose des miroirs (<ItemLink id="arffornia:heliostat_mirror" optional />) autour de la tour, à 16 blocs du récepteur au plus.
3. Utilise la <ItemLink id="arffornia:wrench" optional /> sur un miroir, puis sur le récepteur, pour les relier. Un miroir sert un seul récepteur.
4. Envoie la vapeur du récepteur vers une turbine à vapeur. Le récepteur pousse aussi la vapeur dans une turbine qui le touche.

Fais un clic droit sur le récepteur pour voir combien de miroirs sont au soleil, sa chaleur et ses réservoirs.

## Ce qu'il faut à un miroir

- Le ciel dégagé au-dessus de lui.
- Une ligne libre jusqu'au récepteur. Le verre et les feuilles laissent passer la lumière, les blocs pleins non.
- Son chunk chargé. Un miroir dans un chunk déchargé compte à nouveau une fois chargé et vérifié.

Le récepteur vérifie un miroir par seconde, chacun son tour. Un miroir cassé ne compte plus tout de suite.

## Soleil, météo et plafonds

- Les miroirs donnent toute leur chaleur à midi, moins le matin et le soir, et rien la nuit.
- La pluie réduit la chaleur à 40 %, l'orage à 10 %.
- Un récepteur prend **48 miroirs** au plus. Sa chaleur ne dépasse jamais son plafond : chaque miroir ajoute moins que le précédent.
  Pour plus d'énergie, construis un autre champ.
- Une turbine à vapeur fait au plus 200 FE par tick, avec 20 mB de vapeur.

La vapeur est `arffornia:steam`, dans le tag `c:steam` : les machines d'autres mods qui utilisent ce tag l'acceptent.
