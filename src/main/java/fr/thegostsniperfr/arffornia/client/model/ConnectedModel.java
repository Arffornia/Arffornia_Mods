package fr.thegostsniperfr.arffornia.client.model;

import com.google.gson.JsonArray;
import com.google.gson.JsonDeserializationContext;
import com.google.gson.JsonObject;
import com.google.gson.JsonParseException;
import com.mojang.blaze3d.vertex.PoseStack;
import fr.thegostsniperfr.arffornia.Arffornia;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.block.model.BakedQuad;
import net.minecraft.client.renderer.block.model.BlockModel;
import net.minecraft.client.renderer.block.model.ItemOverrides;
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
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.atomic.AtomicReferenceArray;
import java.util.function.Function;

/**
 * Block model loader {@code arffornia:connected}: walls of the same block join into one surface, with real relief.
 * {@code tiles} holds the 5 tiles of {@link ConnectedFace} in order, each as 4 quarter models whose quads all carry a
 * {@code cullface}, so a covered side costs nothing.
 */
@EventBusSubscriber(modid = Arffornia.MODID, bus = EventBusSubscriber.Bus.MOD, value = Dist.CLIENT)
public final class ConnectedModel implements IUnbakedGeometry<ConnectedModel> {
    private static final Direction[] FACES = Direction.values();

    private final BlockModel[] quarters;

    private ConnectedModel(BlockModel[] quarters) {
        this.quarters = quarters;
    }

    @SubscribeEvent
    public static void onRegisterLoaders(ModelEvent.RegisterGeometryLoaders event) {
        event.register(ResourceLocation.fromNamespaceAndPath(Arffornia.MODID, "connected"), (IGeometryLoader<ConnectedModel>) ConnectedModel::read);
    }

    private static ConnectedModel read(JsonObject json, JsonDeserializationContext context) {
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
                quarters[tile * ConnectedFace.QUARTERS + quarter] = context.deserialize(models.get(quarter), BlockModel.class);
            }
        }
        return new ConnectedModel(quarters);
    }

    @Override
    public void resolveParents(Function<ResourceLocation, UnbakedModel> modelGetter, IGeometryBakingContext context) {
        for (BlockModel quarter : quarters) {
            quarter.resolveParents(modelGetter);
        }
    }

    @Override
    public BakedModel bake(IGeometryBakingContext context, ModelBaker baker, Function<Material, TextureAtlasSprite> spriteGetter,
                           ModelState modelState, ItemOverrides overrides) {
        BakedModel[] baked = new BakedModel[quarters.length];
        for (int i = 0; i < quarters.length; i++) {
            baked[i] = quarters[i].bake(baker, quarters[i], spriteGetter, modelState, true);
        }
        return new Baked(baked, context);
    }

    private static final class Baked extends BakedModelWrapper<BakedModel> {
        private static final ModelProperty<short[]> KEYS = new ModelProperty<>();

        private final BakedModel[] quarters;
        private final IGeometryBakingContext context;
        private final AtomicReferenceArray<List<BakedQuad>> faces = new AtomicReferenceArray<>(FACES.length * ConnectedFace.KEYS);

        private Baked(BakedModel[] quarters, IGeometryBakingContext context) {
            super(quarters[0]);
            this.quarters = quarters;
            this.context = context;
        }

        @Override
        public ModelData getModelData(BlockAndTintGetter level, BlockPos pos, BlockState state, ModelData modelData) {
            short[] keys = new short[FACES.length];
            for (Direction face : FACES) {
                BlockPos front = pos.relative(face);
                if (level.getBlockState(front).isSolidRender(level, front)) {
                    continue;
                }
                keys[face.ordinal()] = (short) ConnectedFace.key(face, offset -> {
                    BlockPos beside = pos.offset(offset);
                    BlockPos above = beside.relative(face);
                    return level.getBlockState(beside).is(state.getBlock()) && !level.getBlockState(above).isSolidRender(level, above);
                });
            }
            return modelData.derive().with(KEYS, keys).build();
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

        @Override
        public BakedModel applyTransform(ItemDisplayContext display, PoseStack pose,
                                         boolean leftHand) {
            context.getTransforms().getTransform(display).apply(leftHand, pose);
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
