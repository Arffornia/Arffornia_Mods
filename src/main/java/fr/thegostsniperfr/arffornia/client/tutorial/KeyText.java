package fr.thegostsniperfr.arffornia.client.tutorial;

import com.mojang.blaze3d.platform.InputConstants;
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

import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.List;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Tutorial texts name keys and items through placeholders (spec 023 Localisation): {@code %key:<mapping>%} becomes the
 * player's current binding, {@code %item:<id>%} the item's name from the game's own lang files, so a French client
 * shows the French name and a rebound key shows the new key.
 */
public final class KeyText {
    /** Mapping names are not lower case only: JEI's are {@code key.jei.showRecipe}. */
    static final Pattern PLACEHOLDER = Pattern.compile("%(key|item):([A-Za-z0-9_.:/-]+)%");

    private KeyText() {
    }

    @Nullable
    private static String raw(Component text) {
        if (text.getContents() instanceof TranslatableContents translatable && translatable.getArgs().length == 0) {
            return Language.getInstance().getOrDefault(translatable.getKey(), translatable.getFallback() == null ? translatable.getKey() : translatable.getFallback());
        }
        if (text.getContents() instanceof PlainTextContents && text.getSiblings().isEmpty()) {
            return text.getString();
        }
        return null;
    }

    /** The items a text names with {@code %item:<id>%}, in order, once each: the tracker shows their icons. */
    public static List<ItemStack> items(Component text) {
        String raw = raw(text);
        List<ItemStack> items = new ArrayList<>();
        if (raw == null) {
            return items;
        }
        Matcher matcher = PLACEHOLDER.matcher(raw);
        while (matcher.find()) {
            ResourceLocation location = ResourceLocation.tryParse(matcher.group(2));
            if ("item".equals(matcher.group(1)) && location != null && BuiltInRegistries.ITEM.containsKey(location)
                    && items.stream().noneMatch(stack -> stack.is(BuiltInRegistries.ITEM.get(location)))) {
                items.add(new ItemStack(BuiltInRegistries.ITEM.get(location)));
            }
        }
        return items;
    }

    public static Component expand(Component text) {
        String raw = raw(text);
        if (raw == null) {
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

    /** The binding of a key mapping as {@code [Ctrl + U]}, in the tutorial orange; a key the player never set says which one. */
    public static Component key(String mapping) {
        for (KeyMapping key : Minecraft.getInstance().options.keyMappings) {
            if (key.getName().equals(mapping)) {
                if (key.isUnbound()) {
                    return bracket(Component.translatable("gui.arffornia.tutorial.key_unset", Component.translatable(mapping)));
                }
                boolean rightClick = key.getKey().equals(InputConstants.Type.MOUSE.getOrCreate(InputConstants.MOUSE_BUTTON_RIGHT));
                return bracket(rightClick ? Component.translatable("gui.arffornia.tutorial.right_click") : key.getTranslatedKeyMessage());
            }
        }
        return bracket(Language.getInstance().has(mapping) ? Component.translatable(mapping) : Component.literal(humanize(mapping)));
    }

    /**
     * A readable name for a mapping no mod registered (JEI absent): the last part of its name in words, so the line
     * still says something, {@code key.jei.showRecipe} becomes {@code Show Recipe}.
     */
    static String humanize(String mapping) {
        String last = mapping.substring(mapping.lastIndexOf('.') + 1);
        String spaced = last.replaceAll("([a-z0-9])([A-Z])", "$1 $2").replace('_', ' ').trim();
        StringBuilder out = new StringBuilder();
        for (String word : spaced.split(" +")) {
            if (!word.isEmpty()) {
                out.append(out.isEmpty() ? "" : " ").append(Character.toUpperCase(word.charAt(0))).append(word.substring(1));
            }
        }
        return out.toString();
    }

    public static Component bracket(Component key) {
        return Component.translatable("gui.arffornia.tutorial.key", key).withStyle(style -> style.withColor(0xFFB36B));
    }

    private static Component item(String id) {
        ResourceLocation location = ResourceLocation.tryParse(id);
        if (location == null || !BuiltInRegistries.ITEM.containsKey(location)) {
            return Component.translatable("gui.arffornia.tutorial.unknown_item", humanize(id.substring(Math.max(id.indexOf(':'), id.lastIndexOf('/')) + 1)));
        }
        return new ItemStack(BuiltInRegistries.ITEM.get(location)).getHoverName().copy().withStyle(ChatFormatting.WHITE);
    }
}
