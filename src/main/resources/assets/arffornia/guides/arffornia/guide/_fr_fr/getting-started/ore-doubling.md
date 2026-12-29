---
navigation:
  title: Doubler ses minerais
  parent: getting-started/index.md
  position: 33
  icon: mekanism:enrichment_chamber
item_ids:
  - mekanism:enrichment_chamber
  - mekanism:alloy_infused
  - mekanism:basic_control_circuit
  - mekanism:steel_casing
---

# Doubler ses minerais

Un four fait un lingot avec un minerai. Passe d'abord le minerai dans une <ItemLink id="mekanism:enrichment_chamber" /> et tu en tires plus.

| Tu mets | Tu obtiens |
|---|---|
| Minerai brut × 3 | Poussière × 4, donc 4 lingots |
| Le bloc de minerai lui-même × 1 | Poussière × 2, donc 2 lingots |

Pour rapporter le bloc lui-même, mine-le avec une pioche **Toucher de soie**. Tu n'en as pas ? Mets du minerai brut, tu y gagnes quand même. Sauf pour le cuivre : un minerai donne 2 à 5 cuivres bruts, mine-le sans Toucher de soie.

<GameScene zoom="4">
  <Block id="mekanismgenerators:heat_generator" x="0" y="0" z="0" p:facing="east" />
  <Block id="mekanism:basic_universal_cable" x="1" y="0" z="0" />
  <Block id="mekanism:basic_universal_cable" x="2" y="0" z="0" />
  <Block id="mekanism:enrichment_chamber" x="2" y="1" z="0" p:facing="north" />
</GameScene>

1. Livre l'objectif **Doubler ses minerais** dans ton Ascenseur spatial : <ItemLink id="arffornia:drive_core" /> × 16, <ItemLink id="arffornia:osmium_lattice" /> × 16 et <ItemLink id="mekanism:ingot_osmium" /> × 64. Il débloque la chambre.
2. Fabrique la chambre, comme expliqué plus bas. Pose-la contre un câble électrique. Sur l'image, c'est le bloc posé sur le câble. Voir [Alimenter plusieurs machines](cables.md).
3. Clic droit dessus, et mets du minerai de fer, de cuivre, d'or ou d'osmium dans la case du **haut**. Le minerai brut entre par 3.
4. Prends la poussière dans la case de **droite** et fais-la cuire dans un four. Une poussière fait un lingot.

## Fabriquer la chambre

Les deux premières pièces viennent de l'<ItemLink id="mekanism:metallurgic_infuser" />, avec de la redstone dans sa petite case de gauche :

1. Des lingots de cuivre au milieu donnent de l'<ItemLink id="mekanism:alloy_infused" />. Il t'en faut 4.
2. Des lingots d'osmium au milieu donnent un <ItemLink id="mekanism:basic_control_circuit" />. Il t'en faut 2.
3. Fabrique un <ItemLink id="mekanism:steel_casing" /> : 4 aciers, 4 verres, 1 osmium. L'acier est celui de la page [Alimenter plusieurs machines](cables.md).
4. Fais <ItemLink id="arffornia:crusher_jaw" /> × 2 dans l'Assembleuse, une machine de plusieurs blocs. Pas encore bâtie ? Commence par son <ItemLink id="arffornia:assembler_controller" /> et vois [Multiblocs](../multiblocks/index.md).
5. Assemble les pièces sur l'établi. `R` sur la <ItemLink id="mekanism:enrichment_chamber" /> montre où va chacune.

L'infuseur refuse la redstone ? Il contient encore du charbon de bois, celui de l'acier. Clique sur **DUMP** sous la petite case pour le vider.
