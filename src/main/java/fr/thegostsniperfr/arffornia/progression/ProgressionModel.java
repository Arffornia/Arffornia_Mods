package fr.thegostsniperfr.arffornia.progression;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import fr.thegostsniperfr.arffornia.api.dto.ArfforniaApiDtos;

import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.stream.Collectors;
import java.util.stream.Stream;

/**
 * The part of the published snapshot the game needs to tell whether a milestone is available (spec 017 rule 3):
 * its stage and the milestones it requires, by key.
 */
public record ProgressionModel(int version, String etag, Map<String, Rule> milestones) {
    public static final ProgressionModel NONE = new ProgressionModel(0, "", Map.of());

    /**
     * @param title display name by language ({@code en}, {@code fr})
     * @param icon  item id shown for the milestone, empty when it has none
     * @param deliver how many of each item id complete it
     * @param unlocks ids of the items it unlocks, without tags
     */
    public record Rule(int stage, List<String> requires, Map<String, String> title, String icon, Map<String, Integer> deliver, List<String> unlocks) {
        static final Codec<Rule> CODEC = RecordCodecBuilder.create(instance -> instance.group(
                Codec.INT.fieldOf("stage").forGetter(Rule::stage),
                Codec.STRING.listOf().fieldOf("requires").forGetter(Rule::requires),
                Codec.unboundedMap(Codec.STRING, Codec.STRING).optionalFieldOf("title", Map.of()).forGetter(Rule::title),
                Codec.STRING.optionalFieldOf("icon", "").forGetter(Rule::icon),
                Codec.unboundedMap(Codec.STRING, Codec.INT).optionalFieldOf("deliver", Map.of()).forGetter(Rule::deliver),
                Codec.STRING.listOf().optionalFieldOf("unlocks", List.of()).forGetter(Rule::unlocks)
        ).apply(instance, Rule::new));

        public Rule {
            requires = List.copyOf(requires);
            title = Map.copyOf(title);
            deliver = Map.copyOf(deliver);
            unlocks = List.copyOf(unlocks);
        }
    }

    public static final Codec<ProgressionModel> CODEC = RecordCodecBuilder.create(instance -> instance.group(
            Codec.INT.fieldOf("version").forGetter(ProgressionModel::version),
            Codec.STRING.fieldOf("etag").forGetter(ProgressionModel::etag),
            Codec.unboundedMap(Codec.STRING, Rule.CODEC).fieldOf("milestones").forGetter(ProgressionModel::milestones)
    ).apply(instance, ProgressionModel::new));

    public ProgressionModel {
        milestones = Map.copyOf(milestones);
    }

    public static ProgressionModel of(ArfforniaApiDtos.ModelDocument document, String etag) {
        Map<String, Rule> rules = new HashMap<>();
        if (document.milestones() != null) {
            for (ArfforniaApiDtos.ModelMilestone milestone : document.milestones()) {
                if (milestone.key() != null) {
                    rules.put(milestone.key(), new Rule(milestone.stage(), milestone.requires() == null ? List.of() : milestone.requires(),
                            milestone.title() == null ? Map.of() : milestone.title(), iconOf(milestone), deliveriesOf(milestone), unlocksOf(milestone)));
                }
            }
        }
        return new ProgressionModel(document.version(), etag == null ? "" : etag, rules);
    }

    private static Map<String, Integer> deliveriesOf(ArfforniaApiDtos.ModelMilestone milestone) {
        Map<String, Integer> deliver = new HashMap<>();
        if (milestone.validation() != null && milestone.validation().items() != null) {
            milestone.validation().items().stream().filter(item -> item.item() != null).forEach(item -> deliver.merge(item.item(), item.count(), Integer::sum));
        }
        return deliver;
    }

    private static List<String> unlocksOf(ArfforniaApiDtos.ModelMilestone milestone) {
        return milestone.unlocks() == null ? List.of()
                : milestone.unlocks().stream().map(ArfforniaApiDtos.ModelItem::item).filter(item -> item != null && !item.startsWith("#")).distinct().toList();
    }

    /** Same pick as the website's graph: the first unlocked item, else the first item to deliver. Tags have no icon. */
    private static String iconOf(ArfforniaApiDtos.ModelMilestone milestone) {
        List<ArfforniaApiDtos.ModelItem> unlocks = milestone.unlocks() == null ? List.of() : milestone.unlocks();
        List<ArfforniaApiDtos.ModelItem> delivered = milestone.validation() == null || milestone.validation().items() == null
                ? List.of() : milestone.validation().items();
        return Stream.concat(unlocks.stream(), delivered.stream()).map(ArfforniaApiDtos.ModelItem::item)
                .filter(item -> item != null && !item.startsWith("#")).findFirst().orElse("");
    }

    /**
     * At most {@code limit} milestones the team can target now, the likeliest next goals first: those the last goal
     * opened, then the lowest stage, then those that open the most. One per graph before a second of the same graph,
     * so the team sees different routes.
     */
    public List<String> nextGoals(ProgressionSnapshot progression, int limit) {
        if (progression.retired() || !progression.isKeyedStateKnown()) {
            return List.of();
        }
        Map<String, Long> opens = milestones.values().stream().flatMap(rule -> rule.requires().stream())
                .collect(Collectors.groupingBy(key -> key, Collectors.counting()));
        List<String> available = milestones.keySet().stream()
                .filter(key -> !progression.isCompleted(key) && isAvailable(key, progression))
                .sorted(Comparator.comparing((String key) -> !milestones.get(key).requires().contains(progression.targetKey() == null ? "" : progression.targetKey()))
                        .thenComparing(key -> milestones.get(key).stage())
                        .thenComparing(key -> -opens.getOrDefault(key, 0L))
                        .thenComparing(Comparator.naturalOrder()))
                .toList();
        Set<String> graphs = new HashSet<>();
        List<String> onePerGraph = available.stream().filter(key -> graphs.add(key.split("/")[0])).toList();
        return Stream.concat(onePerGraph.stream(), available.stream()).distinct().limit(limit).toList();
    }

    /** How many milestones of {@code stage} the team can target now: the others of the stage wait for one of them, or for one of an earlier stage. */
    public int countOpen(int stage, ProgressionSnapshot progression) {
        return (int) milestones.entrySet().stream().filter(goal -> goal.getValue().stage() == stage)
                .filter(goal -> !progression.isCompleted(goal.getKey()) && isAvailable(goal.getKey(), progression)).count();
    }

    /** The milestone that unlocks {@code item}, if one does. */
    public Optional<String> unlockerOf(String item) {
        return milestones.entrySet().stream().filter(goal -> goal.getValue().unlocks().contains(item)).map(Map.Entry::getKey).sorted().findFirst();
    }

    /** Rule 3: its stage is open and every milestone it requires is done. A milestone the model does not know is never available. */
    public boolean isAvailable(String milestoneKey, ProgressionSnapshot progression) {
        Rule rule = milestones.get(milestoneKey);
        return rule != null && progression.isStageOpen(rule.stage()) && progression.completedKeys().containsAll(rule.requires());
    }

    /** The milestones {@code milestoneKey} requires that {@code progression} has not done, in model order. */
    public List<String> missingRequirements(String milestoneKey, ProgressionSnapshot progression) {
        Rule rule = milestones.get(milestoneKey);
        return rule == null ? List.of() : rule.requires().stream().filter(key -> !progression.isCompleted(key)).toList();
    }

    /** The milestone's title in {@code language} (a Minecraft locale such as {@code fr_fr}), else English, else its key. */
    public String titleOf(String milestoneKey, String language) {
        return titleIn(milestoneKey, language).orElse(milestoneKey);
    }

    /** The milestone's title in {@code language}, else English; empty when the model has neither. */
    public Optional<String> titleIn(String milestoneKey, String language) {
        Rule rule = milestones.get(milestoneKey);
        if (rule == null) {
            return Optional.empty();
        }
        String shortLanguage = language.length() >= 2 ? language.substring(0, 2) : language;
        return Optional.ofNullable(rule.title().getOrDefault(shortLanguage, rule.title().get("en")));
    }
}
