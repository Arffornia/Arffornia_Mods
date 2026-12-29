package fr.thegostsniperfr.arffornia.client.tutorial;

import com.mojang.blaze3d.platform.InputConstants;
import net.minecraft.ChatFormatting;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.locale.Language;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.network.chat.contents.KeybindContents;
import net.minecraft.network.chat.contents.PlainTextContents;
import net.minecraft.network.chat.contents.TranslatableContents;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.ItemStack;
import net.neoforged.neoforge.client.settings.KeyModifier;

import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Tutorial texts name keys and items through placeholders (spec 023 Localisation): {@code %key:<mapping>%} becomes the
 * player's current binding, {@code %item:<id>%} the item's name from the game's own lang files, so a French client
 * shows the French name and a rebound key shows the new key. {@code %cap:C%} is a key no mapping holds and
 * {@code %mouse:right%} a mouse button.
 */
public final class KeyText {
    /** Mapping names are not lower case only: JEI's are {@code key.jei.showRecipe}. */
    static final Pattern PLACEHOLDER = Pattern.compile("%(key|item|cap|mouse):([\\p{L}0-9_.:/-]+)%");
    private static final Pattern PLACEHOLDER_OR_ARGUMENT = Pattern.compile(PLACEHOLDER.pattern() + "|%(?:(\\d+)\\$)?s");
    /** Marks, on the text of a key or in the room of a mouse, that say what to draw there. */
    static final String CAP = "arffornia:cap";
    static final String MOUSE_LEFT = "arffornia:mouse_left";
    static final String MOUSE_RIGHT = "arffornia:mouse_right";
    private static final String SIDE = "\u00A0";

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

    /** {@code text} with its keys as caps, mouse buttons as icons and items by name; key bindings given as arguments too. */
    public static Component expand(Component text) {
        if (text.getContents() instanceof KeybindContents binding) {
            return key(binding.getName());
        }
        boolean isTranslated = text.getContents() instanceof TranslatableContents;
        String raw = isTranslated ? template((TranslatableContents) text.getContents()) : text.getContents() instanceof PlainTextContents plain ? plain.text() : null;
        Object[] args = isTranslated ? ((TranslatableContents) text.getContents()).getArgs() : new Object[0];
        boolean isNamed = raw != null && PLACEHOLDER.matcher(raw).find();
        if (!isNamed && Arrays.stream(args).noneMatch(KeyText::namesKey) && text.getSiblings().stream().noneMatch(KeyText::namesKey)) {
            return text;
        }
        MutableComponent out = isNamed ? filled(raw, args) : isTranslated
                ? Component.translatable(((TranslatableContents) text.getContents()).getKey(), Arrays.stream(args).map(arg -> arg instanceof Component part ? expand(part) : arg).toArray())
                : text.plainCopy();
        out.withStyle(text.getStyle());
        text.getSiblings().forEach(part -> out.append(expand(part)));
        return out;
    }

    private static boolean namesKey(Object part) {
        return part instanceof Component text && (text.getContents() instanceof KeybindContents || expand(text) != text);
    }

    private static String template(TranslatableContents text) {
        return Language.getInstance().getOrDefault(text.getKey(), text.getFallback() == null ? text.getKey() : text.getFallback());
    }

    /** A placeholder is no format the game knows, so a line that holds one takes its arguments here. */
    private static MutableComponent filled(String raw, Object[] args) {
        MutableComponent out = Component.empty();
        Matcher matcher = args.length == 0 ? PLACEHOLDER.matcher(raw) : PLACEHOLDER_OR_ARGUMENT.matcher(raw);
        int at = 0;
        int next = 0;
        while (matcher.find()) {
            out.append(Component.literal(raw.substring(at, matcher.start())));
            at = matcher.end();
            if (matcher.group(1) != null) {
                out.append(switch (matcher.group(1)) {
                    case "key" -> key(matcher.group(2));
                    case "cap" -> cap(Component.literal(matcher.group(2)));
                    case "mouse" -> mouse("left".equals(matcher.group(2)));
                    default -> item(matcher.group(2));
                });
            } else {
                Object arg = args[matcher.group(3) == null ? next++ : Integer.parseInt(matcher.group(3)) - 1];
                out.append(arg instanceof Component part ? expand(part) : Component.literal(String.valueOf(arg)));
            }
        }
        return out.append(Component.literal(raw.substring(at)));
    }

    /** The binding of a key mapping as a key cap or, on a mouse button, a mouse; a key the player never set says which one. */
    public static Component key(String mapping) {
        for (KeyMapping key : Minecraft.getInstance().options.keyMappings) {
            if (key.getName().equals(mapping)) {
                if (key.isUnbound()) {
                    return cap(Component.translatable("gui.arffornia.tutorial.key_unset", Component.translatable(mapping)));
                }
                boolean isLeft = key.getKey().equals(InputConstants.Type.MOUSE.getOrCreate(InputConstants.MOUSE_BUTTON_LEFT));
                boolean isPlain = key.getKeyModifier() == KeyModifier.NONE;
                return isPlain && (isLeft || key.getKey().equals(InputConstants.Type.MOUSE.getOrCreate(InputConstants.MOUSE_BUTTON_RIGHT))) ? mouse(isLeft) : cap(key.getTranslatedKeyMessage());
            }
        }
        return cap(Language.getInstance().has(mapping) ? Component.translatable(mapping) : Component.literal(humanize(mapping)));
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

    /** A key's name that {@link TutorialPaint} draws on a cap; it never breaks across two lines. */
    public static Component cap(Component key) {
        return Component.literal(SIDE + key.getString().replace(" ", SIDE) + SIDE).withStyle(style -> style.withColor(0xFFB36B).withInsertion(CAP));
    }

    /** The room of a mouse with one lit button, drawn by {@link TutorialPaint}. */
    public static Component mouse(boolean isLeft) {
        return Component.literal(SIDE.repeat(4)).withStyle(style -> style.withInsertion(isLeft ? MOUSE_LEFT : MOUSE_RIGHT));
    }

    private static Component item(String id) {
        ResourceLocation location = ResourceLocation.tryParse(id);
        if (location == null || !BuiltInRegistries.ITEM.containsKey(location)) {
            return Component.translatable("gui.arffornia.tutorial.unknown_item", humanize(id.substring(Math.max(id.indexOf(':'), id.lastIndexOf('/')) + 1)));
        }
        return new ItemStack(BuiltInRegistries.ITEM.get(location)).getHoverName().copy().withStyle(ChatFormatting.WHITE);
    }
}
