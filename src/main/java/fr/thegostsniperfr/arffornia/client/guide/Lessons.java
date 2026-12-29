package fr.thegostsniperfr.arffornia.client.guide;

import com.google.gson.Gson;
import com.google.gson.JsonElement;
import com.google.gson.JsonParseException;
import fr.thegostsniperfr.arffornia.Arffornia;
import fr.thegostsniperfr.arffornia.client.help.HelpSearch.Entry;
import fr.thegostsniperfr.arffornia.client.help.HelpSearch.Kind;
import fr.thegostsniperfr.arffornia.help.NextStep.Show;
import fr.thegostsniperfr.arffornia.lesson.Lesson;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.packs.resources.ResourceManager;
import net.minecraft.server.packs.resources.SimpleJsonResourceReloadListener;
import net.minecraft.util.profiling.ProfilerFiller;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.ModList;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.RegisterClientReloadListenersEvent;

import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.TreeMap;

/** The {@link Lesson}s of the loaded resources that this pack can show. */
public final class Lessons extends SimpleJsonResourceReloadListener {
    /** Before the id of a lesson, where the help names the page to open. */
    private static final String PAGE = Lesson.FOLDER + "/";
    private static Map<String, Lesson> shown = Map.of();

    private Lessons() {
        super(new Gson(), Lesson.FOLDER);
    }

    /** The lesson a page of the help names, or nothing: it is another page, or a mod it is about is not there. */
    static Optional<Lesson> of(String page) {
        return Optional.ofNullable(shown.get(page));
    }

    public static List<Entry> entries(String language) {
        return shown.entrySet().stream().map(lesson -> entry(lesson.getKey(), lesson.getValue(), language)).toList();
    }

    public static Entry entry(String page, Lesson lesson, String language) {
        return new Entry(Kind.TOPIC, lesson.title().in(language), lesson.words().in(language), "", Show.GUIDE, page);
    }

    @Override
    protected void apply(Map<ResourceLocation, JsonElement> files, ResourceManager resources, ProfilerFiller profiler) {
        Map<String, Lesson> lessons = new TreeMap<>();
        files.forEach((id, json) -> {
            if (!id.getNamespace().equals(Arffornia.MODID)) {
                return;
            }
            try {
                Lesson lesson = Lesson.parse(json);
                if (!isOffered(lesson)) {
                    return;
                }
                List<String> unknown = lesson.unknown();
                if (unknown.isEmpty()) {
                    lessons.put(PAGE + id.getPath(), lesson);
                } else {
                    Arffornia.LOGGER.error("Lesson {} is left out, this game does not have {}", id, unknown);
                }
            } catch (JsonParseException e) {
                Arffornia.LOGGER.error("Lesson {} is left out: {}", id, e.getMessage());
            }
        });
        shown = Map.copyOf(lessons);
    }

    /** GuideME brings the small world the scene stands in. */
    private static boolean isOffered(Lesson lesson) {
        return ModList.get().isLoaded("guideme") && lesson.mods().stream().allMatch(ModList.get()::isLoaded);
    }

    @EventBusSubscriber(modid = Arffornia.MODID, value = Dist.CLIENT, bus = EventBusSubscriber.Bus.MOD)
    static final class Registration {
        private Registration() {
        }

        @SubscribeEvent
        static void onRegisterReloadListeners(RegisterClientReloadListenersEvent event) {
            event.registerReloadListener(new Lessons());
        }
    }
}
