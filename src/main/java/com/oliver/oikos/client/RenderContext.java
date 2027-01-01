package com.oliver.oikos.client;

import net.fabricmc.fabric.api.client.renderer.v1.mesh.QuadEmitter;
import net.minecraft.client.renderer.block.BlockAndTintGetter;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.block.state.BlockState;
import java.util.function.Predicate;
import java.util.function.Supplier;

public interface RenderContext {
    interface QuadTransform extends net.fabricmc.fabric.api.client.renderer.v1.mesh.QuadTransform {}
    interface BakedModelConsumer {
        void accept(OikosModel model);
        void accept(OikosModel model, BlockState explicit);
    }

    QuadEmitter getEmitter();
    boolean isFaceCulled(Direction face);
    BakedModelConsumer bakedModelConsumer();
    default BakedModelConsumer fallbackConsumer() { return bakedModelConsumer(); }
    default void pushTransform(QuadTransform transform) { getEmitter().pushTransform(transform); }
    default void popTransform() { getEmitter().popTransform(); }
    default boolean hasTransform() { return true; }

    record BlockEmission(QuadEmitter getEmitter, BlockAndTintGetter view, BlockPos pos,
                         BlockState state, RandomSource get, Predicate<Direction> cull)
            implements RenderContext, BakedModelConsumer, Supplier<RandomSource> {
        @Override public boolean isFaceCulled(Direction face) { return face != null && cull.test(face); }
        @Override public BakedModelConsumer bakedModelConsumer() { return this; }
        @Override public void accept(OikosModel model) { accept(model, state); }
        @Override public void accept(OikosModel model, BlockState explicit) {
            model.emitGeometry(explicit, this, this);
        }
    }
}
