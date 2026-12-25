---
navigation:
  title: Alimenter plusieurs machines
  parent: getting-started/index.md
  position: 31
  icon: mekanism:basic_universal_cable
item_ids:
  - mekanism:basic_universal_cable
  - mekanism:metallurgic_infuser
  - mekanism:ingot_steel
  - mekanism:enriched_iron
---

# Alimenter plusieurs machines

Un câble porte l'électricité à **toutes les machines qui le touchent**.

<GameScene zoom="4">
  <Block id="mekanismgenerators:heat_generator" x="0" y="0" z="0" p:facing="east" />
  <Block id="mekanism:basic_universal_cable" x="1" y="0" z="0" />
  <Block id="mekanism:basic_universal_cable" x="2" y="0" z="0" />
  <Block id="mekanism:basic_universal_cable" x="3" y="0" z="0" />
  <Block id="mekanism:basic_universal_cable" x="4" y="0" z="0" />
  <Block id="mekanism:metallurgic_infuser" x="1" y="1" z="0" p:facing="north" />
  <Block id="mekanism:enrichment_chamber" x="2" y="1" z="0" p:facing="north" />
  <Block id="ae2:inscriber" x="3" y="1" z="0" p:facing="north" />
  <Block id="ae2:charger" x="4" y="1" z="0" p:facing="north" />
</GameScene>

1. Fais partir le câble de la **façade** du <ItemLink id="mekanismgenerators:heat_generator" />. La page [Première électricité](electricity.md) montre comment le poser sans danger.
2. Fais-le passer contre tes machines. Rien à régler : tous les côtés marchent, sauf la façade des machines d'AE2.
3. Une machine est lente ? Elles se partagent le courant. Ajoute un deuxième générateur sur le même câble.

## Fabriquer le câble

<ItemLink id="mekanism:ingot_steel" /> × 2, avec <ItemLink id="minecraft:redstone" /> × 1 au milieu : tu obtiens 8 câbles.

**Pas l'acier de la Fonderie.** L'acier au creuset ne marche pas ici. Celui-ci vient de l'<ItemLink id="mekanism:metallurgic_infuser" />, ta première machine. Elle n'a pas besoin de câble : mets-la juste devant le générateur.

1. Mets du <ItemLink id="minecraft:charcoal" /> dans sa petite case de gauche, et des lingots de fer au milieu. Tu obtiens du <ItemLink id="mekanism:enriched_iron" />.
2. Remets le fer enrichi au milieu. Tu obtiens de la <ItemLink id="mekanism:dust_steel" />.
3. Fais cuire la poussière dans un four.

Un charbon de bois suffit pour un lingot d'acier.
