package com.oliver.oikos.client;

import com.mojang.math.Quadrant;
import net.minecraft.client.renderer.block.dispatch.SingleVariant;
import net.minecraft.client.renderer.block.dispatch.Variant;
import net.minecraft.client.resources.model.ModelBaker;
import net.minecraft.resources.Identifier;

/** Auxiliary pieces use the same model and texture resolver as the requesting state. */
@FunctionalInterface
interface FurnitureBaker {
    OikosModel bake(Identifier id, Quadrant rotation);

    static FurnitureBaker of(ModelBaker baker) {
        return (id, rotation) -> OikosModel.of(new SingleVariant(new Variant(id).withYRot(rotation).bake(baker)));
    }
}
