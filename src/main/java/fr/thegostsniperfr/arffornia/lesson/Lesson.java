package fr.thegostsniperfr.arffornia.lesson;

import com.google.gson.JsonElement;
import com.mojang.serialization.Codec;
import com.mojang.serialization.JsonOps;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.ExtraCodecs;
import net.minecraft.util.StringRepresentable;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.Property;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.stream.Stream;

/**
 * A page of the help told in steps beside a live scene, read from {@code assets/arffornia/lessons/<id>.json} with its
 * French and its English. Each step keeps the blocks of the steps before it.
 *
 * @param mods  the mods the page is about: without one of them it is not offered
 * @param words the other words a player may search it with
 */
public record Lesson(List<String> mods, Text title, Text words, Camera camera, List<Step> steps) {
    public static final String FOLDER = "lessons";

    public record Text(String en, String fr) {
        static final Codec<Text> CODEC = RecordCodecBuilder.create(text -> text.group(
                ExtraCodecs.NON_EMPTY_STRING.fieldOf("en").forGetter(Text::en), ExtraCodecs.NON_EMPTY_STRING.fieldOf("fr").forGetter(Text::fr)).apply(text, Text::new));

        public String in(String language) {
            return language.startsWith("fr") ? fr : en;
        }
    }

    /** @param at the point looked at, the middle of the scene when absent */
    public record Camera(float yaw, float pitch, float zoom, Optional<Vec3> at) {
        static final Codec<Camera> CODEC = RecordCodecBuilder.create(camera -> camera.group(
                Codec.FLOAT.fieldOf("yaw").forGetter(Camera::yaw), Codec.FLOAT.fieldOf("pitch").forGetter(Camera::pitch),
                Codec.FLOAT.optionalFieldOf("zoom", 1F).forGetter(Camera::zoom), Vec3.CODEC.optionalFieldOf("at").forGetter(Camera::at)).apply(camera, Camera::new));
    }

    /** @param to with it, a line of blocks from {@code at}, laid one after the other */
    public record Placed(ResourceLocation block, Map<String, String> state, BlockPos at, Optional<BlockPos> to) {
        static final Codec<Placed> CODEC = RecordCodecBuilder.create(placed -> placed.group(
                ResourceLocation.CODEC.fieldOf("block").forGetter(Placed::block),
                Codec.unboundedMap(Codec.STRING, Codec.STRING).optionalFieldOf("state", Map.of()).forGetter(Placed::state),
                BlockPos.CODEC.fieldOf("at").forGetter(Placed::at), BlockPos.CODEC.optionalFieldOf("to").forGetter(Placed::to)).apply(placed, Placed::new));

        public List<BlockPos> positions() {
            BlockPos end = to.orElse(at);
            BlockPos way = end.subtract(at);
            int length = Math.max(Math.abs(way.getX()), Math.max(Math.abs(way.getY()), Math.abs(way.getZ())));
            List<BlockPos> line = new ArrayList<>();
            for (int i = 0; i <= length; i++) {
                line.add(at.offset(Integer.signum(way.getX()) * i, Integer.signum(way.getY()) * i, Integer.signum(way.getZ()) * i));
            }
            return line;
        }

        /** Empty when this game has no such block or the block no such state. */
        public Optional<BlockState> blockState() {
            return BuiltInRegistries.BLOCK.getOptional(block).flatMap(known -> {
                Optional<BlockState> result = Optional.of(known.defaultBlockState());
                for (Map.Entry<String, String> value : state.entrySet()) {
                    Property<?> property = known.getStateDefinition().getProperty(value.getKey());
                    result = property == null ? Optional.empty() : result.flatMap(now -> with(now, property, value.getValue()));
                }
                return result;
            });
        }

        private static <T extends Comparable<T>> Optional<BlockState> with(BlockState state, Property<T> property, String value) {
            return property.getValue(value).map(known -> state.setValue(property, known));
        }
    }

    /** What the end of a pipe does, in the order the configurator goes through. */
    public enum End implements StringRepresentable {
        NORMAL, PUSH, PULL, NONE;

        static final Codec<End> CODEC = StringRepresentable.fromEnum(End::values);

        @Override
        public String getSerializedName() {
            return name().toLowerCase(Locale.ROOT);
        }
    }

    public record PipeEnd(BlockPos at, Direction side, End end) {
        static final Codec<PipeEnd> CODEC = RecordCodecBuilder.create(pipe -> pipe.group(BlockPos.CODEC.fieldOf("at").forGetter(PipeEnd::at),
                Direction.CODEC.fieldOf("side").forGetter(PipeEnd::side), End.CODEC.fieldOf("end").forGetter(PipeEnd::end)).apply(pipe, PipeEnd::new));
    }

    /** An item that floats in the scene, turned to the player. */
    public record Shown(ResourceLocation item, Vec3 at, float size) {
        static final Codec<Shown> CODEC = RecordCodecBuilder.create(shown -> shown.group(ResourceLocation.CODEC.fieldOf("item").forGetter(Shown::item),
                Vec3.CODEC.fieldOf("at").forGetter(Shown::at), Codec.FLOAT.optionalFieldOf("size", 1F).forGetter(Shown::size)).apply(shown, Shown::new));
    }

    /** Items that follow one another along a path. */
    public record Moving(ResourceLocation item, List<Vec3> path) {
        static final Codec<Moving> CODEC = RecordCodecBuilder.create(moving -> moving.group(ResourceLocation.CODEC.fieldOf("item").forGetter(Moving::item),
                Vec3.CODEC.listOf(2, 16).fieldOf("path").forGetter(Moving::path)).apply(moving, Moving::new));
    }

    /**
     * A name with a line to the point it names.
     *
     * @param box     outlined in orange
     * @param isBelow whether the name stands under the scene rather than over it
     */
    public record Note(Text text, Vec3 at, Optional<AABB> box, boolean isBelow) {
        private static final Codec<AABB> BOX = Vec3.CODEC.listOf(2, 2).xmap(corners -> new AABB(corners.getFirst(), corners.getLast()),
                box -> List.of(box.getMinPosition(), box.getMaxPosition()));
        static final Codec<Note> CODEC = RecordCodecBuilder.create(note -> note.group(Text.CODEC.fieldOf("text").forGetter(Note::text),
                Vec3.CODEC.fieldOf("at").forGetter(Note::at), BOX.optionalFieldOf("box").forGetter(Note::box),
                Codec.BOOL.optionalFieldOf("below", false).forGetter(Note::isBelow)).apply(note, Note::new));
    }

    /**
     * @param text  what to do; it may hold the placeholders of the tutorial texts, {@code %item:<id>%} or {@code %key:<mapping>%}
     * @param keys  the keys to press, on a line of their own
     * @param after what the player sees when it worked
     */
    public record Step(Text title, Text text, Optional<String> keys, Optional<Text> after, Optional<Camera> camera, List<Placed> place, List<PipeEnd> pipeEnds,
                       List<Shown> show, List<Moving> move, List<Note> notes) {
        static final Codec<Step> CODEC = RecordCodecBuilder.create(step -> step.group(
                Text.CODEC.fieldOf("title").forGetter(Step::title), Text.CODEC.fieldOf("text").forGetter(Step::text),
                Codec.STRING.optionalFieldOf("keys").forGetter(Step::keys), Text.CODEC.optionalFieldOf("after").forGetter(Step::after),
                Camera.CODEC.optionalFieldOf("camera").forGetter(Step::camera),
                Placed.CODEC.listOf().optionalFieldOf("place", List.of()).forGetter(Step::place),
                PipeEnd.CODEC.listOf().optionalFieldOf("pipe_ends", List.of()).forGetter(Step::pipeEnds),
                Shown.CODEC.listOf().optionalFieldOf("show", List.of()).forGetter(Step::show),
                Moving.CODEC.listOf().optionalFieldOf("move", List.of()).forGetter(Step::move),
                Note.CODEC.listOf().optionalFieldOf("notes", List.of()).forGetter(Step::notes)).apply(step, Step::new));
    }

    static final Codec<Lesson> CODEC = RecordCodecBuilder.create(lesson -> lesson.group(
            Codec.STRING.listOf().optionalFieldOf("mods", List.of()).forGetter(Lesson::mods), Text.CODEC.fieldOf("title").forGetter(Lesson::title),
            Text.CODEC.fieldOf("words").forGetter(Lesson::words), Camera.CODEC.fieldOf("camera").forGetter(Lesson::camera),
            Step.CODEC.listOf(1, 6).fieldOf("steps").forGetter(Lesson::steps)).apply(lesson, Lesson::new));

    /** @throws com.google.gson.JsonParseException when the file is not a lesson */
    public static Lesson parse(JsonElement json) {
        return CODEC.parse(JsonOps.INSTANCE, json).getOrThrow(com.google.gson.JsonParseException::new);
    }

    /** The blocks and items this game does not have: a scene must not show a hole where a renamed block was. */
    public List<String> unknown() {
        Stream<String> blocks = steps.stream().flatMap(step -> step.place().stream()).filter(placed -> placed.blockState().isEmpty()).map(placed -> placed.block() + " " + placed.state());
        Stream<ResourceLocation> items = steps.stream().flatMap(step -> Stream.concat(step.show().stream().map(Shown::item), step.move().stream().map(Moving::item)));
        return Stream.concat(blocks, items.filter(item -> !BuiltInRegistries.ITEM.containsKey(item)).map(ResourceLocation::toString)).distinct().toList();
    }

    /** The space the blocks of every step take. */
    public AABB bounds() {
        return steps.stream().flatMap(step -> step.place().stream()).flatMap(placed -> placed.positions().stream()).map(AABB::new).reduce(AABB::minmax)
                .orElse(new AABB(BlockPos.ZERO));
    }
}
