package fr.thegostsniperfr.arffornia.paths;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import fr.thegostsniperfr.arffornia.achievement.AchievementDef;
import fr.thegostsniperfr.arffornia.achievement.Criteria;
import fr.thegostsniperfr.arffornia.achievement.Goal;
import fr.thegostsniperfr.arffornia.achievement.Tier;
import org.jetbrains.annotations.Nullable;

import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.regex.Pattern;

/** One published quest of a path (spec 027), as the website serves it. It counts once per player. */
public record QuestDef(String id, String path, String band, int xp, int arffs, Map<String, String> name, Map<String, String> description,
                       JsonObject criteria, long target) implements Goal {
    private static final Pattern KEY = Pattern.compile("arffornia:[a-z]+/[a-z0-9_]+");
    private static final int MAX_KEY = 128;
    /** The one level of a quest, in the achievements' terms. */
    public static final int DONE = 1;

    /** The same for quests that differ only by how many are asked, or by when they open. */
    JsonObject whatToDo() {
        JsonObject what = criteria.deepCopy();
        what.remove("conditions");
        return what;
    }

    /** Throws with the reason when this mod cannot read the quest. */
    public static QuestDef parse(JsonObject json) {
        String key = json.get("key").getAsString();
        if (key.length() > MAX_KEY || !KEY.matcher(key).matches()) {
            throw new IllegalArgumentException("not a quest key");
        }
        String path = json.get("path").getAsString();
        if (PlayerPath.of(path).isEmpty()) {
            throw new IllegalArgumentException("unknown path '" + path + "'");
        }
        long target = json.get("target").getAsLong();
        if (target < 1) {
            throw new IllegalArgumentException("a target is at least 1");
        }
        JsonObject criteria = json.getAsJsonObject("criteria");
        Optional<String> unreadable = Criteria.unreadable(criteria, target);
        if (unreadable.isPresent()) {
            throw new IllegalArgumentException(unreadable.get());
        }
        return new QuestDef(key, path, json.has("band") ? json.get("band").getAsString() : "", json.get("xp").getAsInt(), json.get("arffs").getAsInt(),
                texts(json.getAsJsonObject("name")), json.has("description") ? texts(json.getAsJsonObject("description")) : Map.of(), criteria, target);
    }

    private static Map<String, String> texts(JsonObject json) {
        Map<String, String> texts = new HashMap<>();
        for (Map.Entry<String, JsonElement> entry : json.entrySet()) {
            texts.put(entry.getKey(), entry.getValue().getAsString());
        }
        return Map.copyOf(texts);
    }

    @Override
    public List<AchievementDef.Level> levels() {
        return List.of(new AchievementDef.Level(DONE, Tier.BRONZE, target, "none"));
    }

    public String nameIn(@Nullable String language) {
        return AchievementDef.text(name, language);
    }

    public String descriptionIn(@Nullable String language) {
        return AchievementDef.text(description, language);
    }
}
