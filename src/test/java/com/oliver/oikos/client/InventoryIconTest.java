package com.oliver.oikos.client;

import net.minecraft.client.resources.model.cuboid.ItemTransforms;
import net.minecraft.client.resources.model.cuboid.ItemTransform;
import org.joml.Vector3f;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

class InventoryIconTest {
    @Test void onlyTheGuiSlotUsesTheCentredPose() {
        var stock = new ItemTransform(new Vector3f(30, 225, 0), new Vector3f(), new Vector3f(.625f));
        var model = new ItemTransforms(stock, stock, stock, stock, stock, stock, stock, stock, stock);
        var layer = InventoryIcon.fit("oak_polished_layer", model);
        var step = InventoryIcon.fit("oak_polished_stairs_shallow_bottom", model);
        assertEquals(3.79f / 16, layer.gui().translation().y());
        assertEquals(4f / 16, step.gui().translation().y());
        assertEquals(.58f, step.gui().scale().x());
        assertSame(stock, step.firstPersonRightHand());
        assertSame(stock, layer.thirdPersonLeftHand());
        assertSame(stock, layer.ground());
        assertSame(stock, layer.fixed());
        assertEquals(0f, stock.translation().y());
        assertSame(model, InventoryIcon.fit("unmapped", model));
        assertSame(ItemTransforms.NO_TRANSFORMS, InventoryIcon.fit("oak_polished_layer", ItemTransforms.NO_TRANSFORMS));
        assertSame(layer, InventoryIcon.fit("oak_polished_layer", layer));
    }
}
