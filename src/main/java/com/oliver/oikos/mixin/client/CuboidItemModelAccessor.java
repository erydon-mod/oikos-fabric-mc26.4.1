package com.oliver.oikos.mixin.client;

import net.minecraft.client.color.item.ItemTintSource;
import net.minecraft.client.renderer.item.CuboidItemModelWrapper;
import net.minecraft.client.renderer.item.ModelRenderProperties;
import net.minecraft.client.resources.model.geometry.ItemQuads;
import net.minecraft.client.resources.model.geometry.QuadCollection;
import org.joml.Matrix4fc;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;
import org.spongepowered.asm.mixin.gen.Invoker;

import java.util.List;

/** Keep vanilla's display transforms, tints and render layers when supplying procedural geometry. */
@Mixin(CuboidItemModelWrapper.class)
public interface CuboidItemModelAccessor {
    @Accessor("itemQuads") ItemQuads oikos$quads();
    @Accessor("tints") List<ItemTintSource> oikos$tints();
    @Accessor("properties") ModelRenderProperties oikos$properties();
    @Accessor("transformation") Matrix4fc oikos$transformation();

    @Invoker("<init>")
    static CuboidItemModelWrapper oikos$create(List<ItemTintSource> tints, QuadCollection quads,
                                               ModelRenderProperties properties, Matrix4fc transformation) {
        throw new AssertionError();
    }
}
