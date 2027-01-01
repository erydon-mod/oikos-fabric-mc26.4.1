package com.oliver.oikos.client;

import net.fabricmc.fabric.api.client.renderer.v1.mesh.QuadEmitter;
import net.fabricmc.fabric.api.client.renderer.v1.model.FabricBlockStateModel;
import net.minecraft.client.renderer.block.BlockAndTintGetter;
import net.minecraft.client.renderer.block.dispatch.BlockStateModel;
import net.minecraft.client.renderer.block.dispatch.BlockStateModelPart;
import net.minecraft.client.renderer.block.dispatch.SingleVariant;
import net.minecraft.client.renderer.texture.TextureAtlasSprite;
import net.minecraft.client.resources.model.cuboid.ItemTransforms;
import net.minecraft.client.resources.model.geometry.BakedQuad;
import net.minecraft.client.resources.model.sprite.Material;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.util.RandomSource;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.state.BlockState;
import java.util.*;
import java.util.function.*;

public interface OikosModel extends BlockStateModel, FabricBlockStateModel {
    Direction[] FACES = Direction.values();

    static OikosModel forState(BlockState state) {
        return of(net.minecraft.client.Minecraft.getInstance().getModelManager().getBlockStateModelSet().get(state));
    }

    static OikosModel of(BlockStateModel model) {
        return model instanceof OikosModel own ? own : new Native(model);
    }

    List<GeometryQuad> getQuads(BlockState state, Direction face, RandomSource random);
    TextureAtlasSprite getParticleIcon();
    default boolean useAmbientOcclusion() { return true; }
    default boolean isGui3d() { return true; }
    default boolean usesBlockLight() { return true; }
    default boolean isCustomRenderer() { return false; }
    default boolean isVanillaAdapter() { return true; }
    default ItemOverrides getOverrides() { return ItemOverrides.EMPTY; }
    default ItemTransforms getTransform() { return ItemTransforms.NO_TRANSFORMS; }
    @Override default Material.Baked particleMaterial() { return new Material.Baked(getParticleIcon(), false); }
    @Override default int materialFlags() { return BakedQuad.FLAG_TRANSLUCENT | BakedQuad.FLAG_ANIMATED; }
    @Override default void collectParts(RandomSource random, List<BlockStateModelPart> output) {
        output.add(new BlockStateModelPart() {
            public List<BakedQuad> getQuads(Direction side) {
                return OikosModel.this.getQuads(null, side, random).stream().map(GeometryQuad::baked).toList();
            }
            public Material.Baked particleMaterial() { return OikosModel.this.particleMaterial(); }
            public int materialFlags() { return OikosModel.this.materialFlags(); }
            public boolean useAmbientOcclusion() { return OikosModel.this.useAmbientOcclusion(); }
        });
    }
    @Override default void emitQuads(QuadEmitter emitter, BlockAndTintGetter view, BlockPos pos, BlockState state,
                                    RandomSource random, Predicate<Direction> cull) {
        var context = new RenderContext.BlockEmission(emitter, view, pos, state, random, cull);
        emitBlockQuads(view, state, pos, context, context);
    }
    default void emitBlockQuads(BlockAndTintGetter view, BlockState state, BlockPos pos,
                                Supplier<RandomSource> random, RenderContext context) {
        emitGeometry(state, random, context);
    }
    default void emitItemQuads(ItemStack stack, Supplier<RandomSource> random, RenderContext context) {
        emitGeometry(null, random, context);
    }
    default void emitGeometry(BlockState state, Supplier<RandomSource> random, RenderContext context) {
        var emitter = context.getEmitter();
        for (int i = 0; i <= FACES.length; i++) {
            Direction side = i == FACES.length ? null : FACES[i];
            if (side != null && context.isFaceCulled(side)) continue;
            for (var quad : getQuads(state, side, random.get())) quad.load(emitter, side).emit();
        }
    }

    final class Native implements OikosModel {
        private final BlockStateModel model;
        // Only vanilla SingleVariant has one fixed part and consumes no randomness.
        // Keep the conversion on this wrapper, so a reload discards the sprite references.
        private volatile List<List<GeometryQuad>> fixedFaces;

        Native(BlockStateModel model) { this.model = model; }
        @Override public void collectParts(RandomSource random, List<BlockStateModelPart> output) { model.collectParts(random, output); }
        @Override public int materialFlags() { return model.materialFlags(); }
        @Override public Material.Baked particleMaterial() { return model.particleMaterial(); }
        @Override public TextureAtlasSprite getParticleIcon() { return particleMaterial().sprite(); }
        @Override public List<GeometryQuad> getQuads(BlockState state, Direction face, RandomSource random) {
            if (model.getClass() == SingleVariant.class) {
                var faces = fixedFaces;
                if (faces == null) faces = convertFixedFaces(random);
                return faces.get(face == null ? FACES.length : face.ordinal());
            }
            var parts = new ArrayList<BlockStateModelPart>();
            model.collectParts(random, parts);
            var result = new ArrayList<GeometryQuad>();
            for (var part : parts) for (var quad : part.getQuads(face)) result.add(new GeometryQuad(quad));
            return result;
        }
        private synchronized List<List<GeometryQuad>> convertFixedFaces(RandomSource random) {
            if (fixedFaces != null) return fixedFaces;
            var parts = new ArrayList<BlockStateModelPart>(1);
            model.collectParts(random, parts);
            var part = parts.getFirst();
            var faces = new ArrayList<List<GeometryQuad>>(FACES.length + 1);
            for (int i = 0; i <= FACES.length; i++) {
                var quads = part.getQuads(i == FACES.length ? null : FACES[i]);
                faces.add(quads.isEmpty() ? List.of() : quads.stream().map(GeometryQuad::new).toList());
            }
            fixedFaces = List.copyOf(faces);
            return fixedFaces;
        }

        @Override public void emitBlockQuads(BlockAndTintGetter view, BlockState state, BlockPos pos,
                                             Supplier<RandomSource> random, RenderContext context) {
            ((FabricBlockStateModel) model).emitQuads(context.getEmitter(), view, pos, state, random.get(), context::isFaceCulled);
        }
    }
}
