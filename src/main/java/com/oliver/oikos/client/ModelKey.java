package com.oliver.oikos.client;

import net.minecraft.core.Direction;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.Identifier;
import net.minecraft.world.level.block.state.BlockState;

import java.util.stream.Collectors;

/** Preserve every state property for the per-variant furniture caches. */
record ModelKey(Identifier id, String variant) {
    static ModelKey of(BlockState state) {
        return new ModelKey(BuiltInRegistries.BLOCK.getKey(state.getBlock()),
                state.getProperties().stream().map(p -> p.getName() + "=" + value(state, p))
                        .collect(Collectors.joining(",")));
    }

    private static <T extends Comparable<T>> String value(BlockState state,
            net.minecraft.world.level.block.state.properties.Property<T> property) {
        return property.getName(state.getValue(property));
    }

    static final int NULL_FACE_ID = 6;
    static int toFaceIndex(Direction face) { return face == null ? NULL_FACE_ID : face.get3DDataValue(); }
    static Direction faceFromIndex(int i) { return i == NULL_FACE_ID ? null : Direction.from3DDataValue(i); }
}
