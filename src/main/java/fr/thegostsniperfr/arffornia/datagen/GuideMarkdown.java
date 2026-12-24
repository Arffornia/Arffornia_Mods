package fr.thegostsniperfr.arffornia.datagen;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * Writes a multiblock page of the GuideME guide from its layer pattern. The page uses only tags the website wiki also
 * renders (spec 021): ItemLink, Block inside GameScene, and plain Markdown.
 */
public final class GuideMarkdown {
    public enum Language {
        EN("Blocks needed", "Block", "Count", "Whole structure", "Layer by layer", "Layer %d of %d",
                "Build the structure, then finish with the last step: right-click the %s, the Wrench in hand.",
                "Last step", "Hold the %s and right-click the %s. The blocks become the machine."),
        FR("Blocs nécessaires", "Bloc", "Quantité", "Structure complète", "Couche par couche", "Couche %d sur %d",
                "Construis la structure, puis termine par la dernière étape : un clic droit sur %s, la Clé à molette en main.",
                "Dernière étape", "Prends la %s en main et fais un clic droit sur %s. Les blocs deviennent la machine.");

        final String blocks;
        final String blockColumn;
        final String countColumn;
        final String whole;
        final String byLayer;
        final String layerTitle;
        final String howToForm;
        final String lastStep;
        final String lastStepText;

        Language(String blocks, String blockColumn, String countColumn, String whole, String byLayer, String layerTitle, String howToForm,
                 String lastStep, String lastStepText) {
            this.blocks = blocks;
            this.blockColumn = blockColumn;
            this.countColumn = countColumn;
            this.whole = whole;
            this.byLayer = byLayer;
            this.layerTitle = layerTitle;
            this.howToForm = howToForm;
            this.lastStep = lastStep;
            this.lastStepText = lastStepText;
        }
    }

    private GuideMarkdown() {
    }

    /**
     * @param layers  bottom to top; rows from the front to the back, characters from west to east, space is empty
     * @param blockIds registry id of each pattern character
     * @param notes    paragraphs after the forming line, for a structure whose size varies; empty for none
     */
    public static String multiblockPage(Language language, String title, String triggerId, List<String[]> layers, Map<Character, String> blockIds,
                                        String notes) {
        return multiblockPage(language, title, triggerId, List.of(), layers, blockIds, Map.of(), notes);
    }

    /**
     * @param made    what the machine makes that no other page is about: GuideME prints an error in place of a link to an
     *                item of ours without a page
     * @param facings the facing of the pattern characters that do not face north
     */
    public static String multiblockPage(Language language, String title, String triggerId, List<String> made, List<String[]> layers, Map<Character, String> blockIds,
                                        Map<Character, String> facings, String notes) {
        StringBuilder page = new StringBuilder();
        page.append("---\nnavigation:\n  title: ").append(title).append("\n  parent: multiblocks/index.md\n  icon: ").append(triggerId)
                .append("\nitem_ids:\n  - ").append(triggerId).append("\n");
        made.forEach(id -> page.append("  - ").append(id).append("\n"));
        page.append("---\n\n# ").append(title).append("\n\n")
                .append(language.howToForm.formatted(itemLink(triggerId))).append("\n\n");
        if (!notes.isEmpty()) {
            page.append(notes).append("\n\n");
        }

        page.append("## ").append(language.blocks).append("\n\n| ").append(language.blockColumn).append(" | ").append(language.countColumn)
                .append(" |\n|---|---|\n");
        counts(layers, blockIds).forEach((id, count) -> page.append("| <ItemLink id=\"").append(id).append("\" /> | ").append(count).append(" |\n"));

        page.append("\n## ").append(language.whole).append("\n\n");
        scene(page, layers, 0, layers.size(), blockIds, facings, true);

        page.append("\n## ").append(language.byLayer).append("\n");
        for (int y = 0; y < layers.size(); y++) {
            page.append("\n### ").append(language.layerTitle.formatted(y + 1, layers.size())).append("\n\n");
            scene(page, layers, y, y + 1, blockIds, facings, false);
        }
        page.append("\n### ").append(language.lastStep).append("\n\n")
                .append(language.lastStepText.formatted(itemLink("arffornia:wrench"), itemLink(triggerId))).append("\n");
        return page.toString();
    }

    static String itemLink(String id) {
        return "<ItemLink id=\"" + id + "\" />";
    }

    /** What a machine takes and makes, one row per recipe. */
    static String recipeTable(Language language, List<String> rows) {
        boolean english = language == Language.EN;
        return "\n\n## " + (english ? "What it makes" : "Ce qu'elle fabrique") + "\n\n| " + (english ? "Put in | Get" : "Mets | Reçois") + " |\n|---|---|\n"
                + String.join("", rows) + "\n" + (english ? "JEI shows every recipe: press its uses key (U by default) on the controller."
                : "JEI montre toutes les recettes : appuie sur sa touche des utilisations (U par défaut) sur le contrôleur.");
    }

    static Map<String, Integer> counts(List<String[]> layers, Map<Character, String> blockIds) {
        Map<String, Integer> counts = new LinkedHashMap<>();
        for (String[] layer : layers) {
            for (String row : layer) {
                for (char key : row.toCharArray()) {
                    if (key != ' ') {
                        counts.merge(blockIds.get(key), 1, Integer::sum);
                    }
                }
            }
        }
        return counts.entrySet().stream()
                .sorted(Map.Entry.<String, Integer>comparingByValue().reversed().thenComparing(Map.Entry.comparingByKey()))
                .collect(LinkedHashMap::new, (map, entry) -> map.put(entry.getKey(), entry.getValue()), Map::putAll);
    }

    private static void scene(StringBuilder page, List<String[]> layers, int from, int to, Map<Character, String> blockIds,
                              Map<Character, String> facings, boolean zoomOut) {
        page.append("<GameScene zoom=\"").append(zoomOut ? 3 : 4).append("\">\n");
        for (int y = from; y < to; y++) {
            String[] layer = layers.get(y);
            for (int z = 0; z < layer.length; z++) {
                for (int x = 0; x < layer[z].length(); x++) {
                    char key = layer[z].charAt(x);
                    if (key != ' ') {
                        page.append("  <Block id=\"").append(blockIds.get(key)).append("\" x=\"").append(x).append("\" y=\"").append(y - from)
                                .append("\" z=\"").append(z).append("\"")
                                .append(facings.containsKey(key) ? " p:facing=\"" + facings.get(key) + "\"" : "").append(" />\n");
                    }
                }
            }
        }
        page.append("</GameScene>\n");
    }
}
