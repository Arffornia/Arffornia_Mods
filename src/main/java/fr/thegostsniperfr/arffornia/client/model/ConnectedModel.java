package fr.thegostsniperfr.arffornia.client.model;

import com.google.gson.JsonArray;
import com.google.gson.JsonDeserializationContext;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParseException;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Transformation;
import fr.thegostsniperfr.arffornia.Arffornia;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.block.model.BakedQuad;
import net.minecraft.client.renderer.block.model.BlockModel;
import net.minecraft.client.renderer.block.model.ItemOverrides;
import net.minecraft.client.renderer.block.model.ItemTransforms;
import net.minecraft.client.renderer.texture.TextureAtlasSprite;
import net.minecraft.client.resources.model.BakedModel;
import net.minecraft.client.resources.model.Material;
import net.minecraft.client.resources.model.ModelBaker;
import net.minecraft.client.resources.model.ModelState;
import net.minecraft.client.resources.model.UnbakedModel;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.GsonHelper;
import net.minecraft.util.RandomSource;
import net.minecraft.world.item.ItemDisplayContext;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.BlockAndTintGetter;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.ModelEvent;
import net.neoforged.neoforge.client.model.BakedModelWrapper;
import net.neoforged.neoforge.client.model.data.ModelData;
import net.neoforged.neoforge.client.model.data.ModelProperty;
import net.neoforged.neoforge.client.model.geometry.IGeometryBakingContext;
import net.neoforged.neoforge.client.model.geometry.IGeometryLoader;
import net.neoforged.neoforge.client.model.geometry.IUnbakedGeometry;
import net.neoforged.neoforge.common.util.TriState;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.atomic.AtomicReferenceArray;
import java.util.function.Function;
import java.util.stream.Stream;

/**
 * Block model loader {@code arffornia:connected}: walls of the same block join into one surface, with real relief.
 * {@code tiles} holds the 5 tiles of {@link ConnectedFace} in order, each as 4 quarter models. Every quad must carry a
 * {@code cullface}, so a covered side costs nothing. Drawn as a block without its neighbours' data, as the ghosts of a
 * building plan are every frame, it is a plain cube of the {@code particle} texture. {@code particle} and {@code display} are read from the outer model;
 * its {@code transform}, {@code render_type}, {@code gui_light} and {@code ambientocclusion} are not supported, nor is
 * NeoForge's experimental light pipeline, which is off by default.
 */
@EventBusSubscriber(modid = Arffornia.MODID, bus = EventBusSubscriber.Bus.MOD, value = Dist.CLIENT)
public final class ConnectedModel implements IUnbakedGeometry<ConnectedModel> {
    private static final Direction[] FACES = Direction.values();

    private final BlockModel[] quarters;
    private final BlockModel flat;

    private ConnectedModel(BlockModel[] quarters, BlockModel flat) {
        this.quarters = quarters;
        this.flat = flat;
    }

    @SubscribeEvent
    public static void onRegisterLoaders(ModelEvent.RegisterGeometryLoaders event) {
        event.register(ResourceLocation.fromNamespaceAndPath(Arffornia.MODID, "connected"), (IGeometryLoader<ConnectedModel>) ConnectedModel::read);
    }

    static ConnectedModel read(JsonObject json, JsonDeserializationContext context) {
        JsonArray tiles = GsonHelper.getAsJsonArray(json, "tiles");
        if (tiles.size() != ConnectedFace.TILES) {
            throw new JsonParseException("a connected model needs " + ConnectedFace.TILES + " tiles, got " + tiles.size());
        }
        BlockModel[] quarters = new BlockModel[ConnectedFace.TILES * ConnectedFace.QUARTERS];
        for (int tile = 0; tile < ConnectedFace.TILES; tile++) {
            JsonArray models = tiles.get(tile).getAsJsonArray();
            if (models.size() != ConnectedFace.QUARTERS) {
                throw new JsonParseException("tile " + tile + " needs " + ConnectedFace.QUARTERS + " quarters, got " + models.size());
            }
            for (int quarter = 0; quarter < ConnectedFace.QUARTERS; quarter++) {
                quarters[tile * ConnectedFace.QUARTERS + quarter] = part(models.get(quarter), context);
            }
        }
        return new ConnectedModel(quarters, part(flat(GsonHelper.getAsJsonObject(json, "textures").get("particle")), context));
    }

    private static JsonObject flat(JsonElement texture) {
        JsonObject faces = new JsonObject();
        for (Direction side : FACES) {
            JsonObject face = new JsonObject();
            face.addProperty("texture", "#particle");
            face.addProperty("cullface", side.getSerializedName());
            faces.add(side.getSerializedName(), face);
        }
        JsonObject cube = new JsonObject();
        cube.add("from", corner(0));
        cube.add("to", corner(16));
        cube.add("faces", faces);
        JsonArray elements = new JsonArray();
        elements.add(cube);
        JsonObject textures = new JsonObject();
        textures.add("particle", texture);
        JsonObject model = new JsonObject();
        model.add("textures", textures);
        model.add("elements", elements);
        return model;
    }

    private static JsonArray corner(int at) {
        JsonArray corner = new JsonArray();
        for (int axis = 0; axis < 3; axis++) {
            corner.add(at);
        }
        return corner;
    }

    private static BlockModel part(JsonElement json, JsonDeserializationContext context) {
        if (!json.isJsonObject() || Stream.of("parent", "loader", "overrides").anyMatch(json.getAsJsonObject()::has)) {
            throw new JsonParseException("a part of a connected model must be a model with only textures and elements, got " + json);
        }
        return context.deserialize(json, BlockModel.class);
    }

    @Override
    public void resolveParents(Function<ResourceLocation, UnbakedModel> modelGetter, IGeometryBakingContext context) {
        for (BlockModel quarter : quarters) {
            quarter.resolveParents(modelGetter);
        }
        flat.resolveParents(modelGetter);
    }

    @Override
    public BakedModel bake(IGeometryBakingContext context, ModelBaker baker, Function<Material, TextureAtlasSprite> spriteGetter,
                           ModelState modelState, ItemOverrides overrides) {
        if (!modelState.getRotation().equals(Transformation.identity())) {
            throw new IllegalArgumentException("a connected model cannot be rotated by its blockstate: " + context.getModelName());
        }
        BakedModel[] baked = new BakedModel[quarters.length];
        for (int i = 0; i < quarters.length; i++) {
            baked[i] = quarters[i].bake(baker, quarters[i], spriteGetter, modelState, true);
            if (!baked[i].getQuads(null, null, RandomSource.create(), ModelData.EMPTY, null).isEmpty()) {
                throw new IllegalArgumentException("a connected model has a face without a cullface: " + context.getModelName());
            }
        }
        return new Baked(baked, flat.bake(baker, flat, spriteGetter, modelState, true), context, spriteGetter.apply(context.getMaterial("particle")), overrides);
    }

    private static final class Baked extends BakedModelWrapper<BakedModel> {
        private static final ModelProperty<short[]> KEYS = new ModelProperty<>();

        private final BakedModel[] quarters;
        private final BakedModel flat;
        private final ItemTransforms transforms;
        private final TextureAtlasSprite particle;
        private final ItemOverrides overrides;
        private final AtomicReferenceArray<List<BakedQuad>> faces = new AtomicReferenceArray<>(FACES.length * ConnectedFace.KEYS);

        private Baked(BakedModel[] quarters, BakedModel flat, IGeometryBakingContext context, TextureAtlasSprite particle, ItemOverrides overrides) {
            super(quarters[0]);
            this.quarters = quarters;
            this.flat = flat;
            this.transforms = context.getTransforms();
            this.particle = particle;
            this.overrides = overrides;
        }

        @Override
        public ModelData getModelData(BlockAndTintGetter level, BlockPos pos, BlockState state, ModelData modelData) {
            short[] keys = new short[FACES.length];
            for (Direction face : FACES) {
                keys[face.ordinal()] = (short) ConnectedFace.key(face, offset -> level.getBlockState(pos.offset(offset)).is(state.getBlock()),
                        offset -> isCovered(level, pos.offset(offset), face));
            }
            return modelData.derive().with(KEYS, keys).build();
        }

        private static boolean isCovered(BlockAndTintGetter level, BlockPos pos, Direction face) {
            return !Block.shouldRenderFace(level.getBlockState(pos), level, pos, face, pos.relative(face));
        }

        @Override
        public List<BakedQuad> getQuads(@Nullable BlockState state, @Nullable Direction side, RandomSource random) {
            return getQuads(state, side, random, ModelData.EMPTY, null);
        }

        @Override
        public List<BakedQuad> getQuads(@Nullable BlockState state, @Nullable Direction side, RandomSource random, ModelData data,
                                        @Nullable RenderType renderType) {
            if (side == null) {
                return List.of();
            }
            short[] keys = data.get(KEYS);
            if (keys == null && state != null) {
                return flat.getQuads(null, side, random, ModelData.EMPTY, null);
            }
            int key = keys == null ? 0 : keys[side.ordinal()];
            int slot = side.ordinal() * ConnectedFace.KEYS + key;
            List<BakedQuad> quads = faces.get(slot);
            if (quads == null) {
                quads = assemble(side, key, random);
                faces.set(slot, quads);
            }
            return quads;
        }

        private List<BakedQuad> assemble(Direction side, int key, RandomSource random) {
            List<BakedQuad> quads = new ArrayList<>();
            for (int quarter = 0; quarter < ConnectedFace.QUARTERS; quarter++) {
                BakedModel model = quarters[ConnectedFace.tileOf(key, quarter) * ConnectedFace.QUARTERS + quarter];
                quads.addAll(model.getQuads(null, side, random, ModelData.EMPTY, null));
            }
            return List.copyOf(quads);
        }

        /**
         * Smooth lighting reads the light inside the neighbour for the walls of a relief, and turns them black. Flat
         * lighting takes it from the block in front of the side a quad is culled with.
         */
        @Override
        public boolean useAmbientOcclusion() {
            return false;
        }

        @Override
        public TriState useAmbientOcclusion(BlockState state, ModelData data, RenderType renderType) {
            return TriState.FALSE;
        }

        @Override
        public TextureAtlasSprite getParticleIcon() {
            return particle;
        }

        @Override
        public TextureAtlasSprite getParticleIcon(ModelData data) {
            return particle;
        }

        @Override
        public ItemOverrides getOverrides() {
            return overrides;
        }

        @Override
        public ItemTransforms getTransforms() {
            return transforms;
        }

        @Override
        public BakedModel applyTransform(ItemDisplayContext display, PoseStack pose,
                                         boolean leftHand) {
            transforms.getTransform(display).apply(leftHand, pose);
            return this;
        }

        @Override
        public List<BakedModel> getRenderPasses(ItemStack stack, boolean fabulous) {
            return List.of(this);
        }

        @Override
        public boolean isGui3d() {
            return true;
        }

        @Override
        public boolean usesBlockLight() {
            return true;
        }
    }
}
