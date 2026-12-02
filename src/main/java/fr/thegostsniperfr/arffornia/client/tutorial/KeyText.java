package fr.thegostsniperfr.arffornia.client.tutorial;

import net.minecraft.ChatFormatting;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.locale.Language;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.network.chat.contents.PlainTextContents;
import net.minecraft.network.chat.contents.TranslatableContents;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.ItemStack;

import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Tutorial texts name keys and items through placeholders (spec 023 Localisation): {@code %key:<mapping>%} becomes the
 * player's current binding, {@code %item:<id>%} the item's name from the game's own lang files, so a French client
 * shows the French name and a rebound key shows the new key.
 */
public final class KeyText {
    private static final Pattern PLACEHOLDER = Pattern.compile("%(key|item):([a-z0-9_.:/-]+)%");

    private KeyText() {
    }

    public static Component expand(Component text) {
        String raw;
        if (text.getContents() instanceof TranslatableContents translatable && translatable.getArgs().length == 0) {
            raw = Language.getInstance().getOrDefault(translatable.getKey(), translatable.getFallback() == null ? translatable.getKey() : translatable.getFallback());
        } else if (text.getContents() instanceof PlainTextContents && text.getSiblings().isEmpty()) {
            raw = text.getString();
        } else {
            return text;
        }
        Matcher matcher = PLACEHOLDER.matcher(raw);
        if (!matcher.find()) {
            return text;
        }
        MutableComponent out = Component.empty().withStyle(text.getStyle());
        int at = 0;
        do {
            if (matcher.start() > at) {
                out.append(Component.literal(raw.substring(at, matcher.start())));
            }
            out.append("key".equals(matcher.group(1)) ? key(matcher.group(2)) : item(matcher.group(2)));
            at = matcher.end();
        } while (matcher.find());
        if (at < raw.length()) {
            out.append(Component.literal(raw.substring(at)));
        }
        return out;
    }

    /** The binding of a key mapping as {@code [Ctrl + U]}, in the tutorial orange. */
    public static Component key(String mapping) {
        for (KeyMapping key : Minecraft.getInstance().options.keyMappings) {
            if (key.getName().equals(mapping)) {
                return bracket(key.getTranslatedKeyMessage());
            }
        }
        return bracket(Component.translatable(mapping));
    }

    public static Component bracket(Component key) {
        return Component.translatable("gui.arffornia.tutorial.key", key).withStyle(style -> style.withColor(0xFFB36B));
    }

    private static Component item(String id) {
        ResourceLocation location = ResourceLocation.tryParse(id);
        if (location == null || !BuiltInRegistries.ITEM.containsKey(location)) {
            return Component.translatable("gui.arffornia.tutorial.unknown_item", id);
        }
        return new ItemStack(BuiltInRegistries.ITEM.get(location)).getHoverName().copy().withStyle(ChatFormatting.WHITE);
    }
}
