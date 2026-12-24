package fr.thegostsniperfr.arffornia.paths;

import fr.thegostsniperfr.arffornia.Arffornia;
import fr.thegostsniperfr.arffornia.progression.ModAttachments;
import fr.thegostsniperfr.arffornia.util.ServerLang;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.network.chat.contents.TranslatableContents;
import net.minecraft.server.level.ServerPlayer;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.entity.player.PlayerEvent;
import org.jetbrains.annotations.Nullable;

import java.util.Map;
import java.util.Optional;

/**
 * The name of a player's level beside theirs, in the player list; the client takes it from there for the name over their
 * head. Chat, death messages and commands keep the bare name.
 */
@EventBusSubscriber(modid = Arffornia.MODID)
public final class PathTitles {
    private static final String TITLED = "name.arffornia.titled";
    /** The gold of the screens: grey fades on the plate over the head. */
    private static final int TITLE_COLOUR = 0xFFCF7A;

    private PathTitles() {
    }

    /** A website text every reader sees in their own language: the lang files pick one of the two. */
    public static MutableComponent text(Map<String, String> languages) {
        String english = languages.getOrDefault("en", "");
        return ServerLang.translatable("arffornia.text.pick", english, languages.getOrDefault("fr", english));
    }

    static Optional<Component> of(ServerPlayer player) {
        PathState paths = player.getData(ModAttachments.PATHS);
        return paths.active().map(paths.standings()::get).map(PathState.Standing::levelName).filter(name -> !name.isEmpty()).map(PathTitles::text);
    }

    @SubscribeEvent
    public static void onTabListName(PlayerEvent.TabListNameFormat event) {
        if (event.getEntity() instanceof ServerPlayer player) {
            of(player).ifPresent(title -> {
                Component name = event.getDisplayName() == null ? player.getDisplayName() : event.getDisplayName();
                event.setDisplayName(titled(name, title));
            });
        }
    }

    private static Component titled(Component name, Component title) {
        return ServerLang.translatable(TITLED, name, title.copy().withColor(TITLE_COLOUR));
    }

    /** {@code name} with the title a player list entry carries, if it carries one of ours. */
    public static Optional<Component> withTitleOf(@Nullable Component listed, Component name) {
        return listed != null && listed.getContents() instanceof TranslatableContents contents && TITLED.equals(contents.getKey())
                && contents.getArgs().length == 2 && contents.getArgs()[1] instanceof Component title ? Optional.of(titled(name, title)) : Optional.empty();
    }
}
