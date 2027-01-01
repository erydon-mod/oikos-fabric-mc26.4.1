package net.minecraft.client.resources.model.cuboid;

import net.minecraft.core.Direction;

/** Access the same package-private UV projection that vanilla uses for implicit faces. */
public final class TestFaceUV {
    private TestFaceUV() {}

    public static CuboidFace.UVs defaultUV(CuboidModelElement element, Direction side) {
        return FaceBakery.defaultFaceUV(element.from(), element.to(), side);
    }
}
