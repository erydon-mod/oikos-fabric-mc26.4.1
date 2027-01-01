package com.oliver.oikos;

import net.fabricmc.fabric.api.gametest.v1.GameTest;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.world.level.block.HorizontalDirectionalBlock;

/** Exercise the production lookup on the server thread without forcing chunks or editing terrain. */
public final class BathTapGameTest {
    @GameTest
    public void unloadedEdge(GameTestHelper test) {
        var world = test.getLevel();
        var chunks = world.getChunkSource();
        var start = test.absolutePos(new BlockPos(1, 1, 1));
        int x = start.getX() >> 4;
        int z = start.getZ() >> 4;
        if (chunks.getChunkNow(x, z) == null) throw new AssertionError("Missing GameTest chunk");
        for (int i = 0; i < 256 && chunks.getChunkNow(x + 1, z) != null; i++) x++;
        if (chunks.getChunkNow(x + 1, z) != null) throw new AssertionError("No unloaded edge");
        var edge = new BlockPos(16 * x + 15, start.getY(), start.getZ());
        var state = Oikos.BATHROOMS.stream().filter(b -> b.fixture() == BathroomBlock.Fixture.BATH)
                .findFirst().orElseThrow().defaultBlockState().setValue(HorizontalDirectionalBlock.FACING, Direction.NORTH);
        long before = System.nanoTime();
        for (int i = 0; i < 256; i++) {
            if (BathroomBlock.BathTap.at(world, edge, state) != BathroomBlock.BathTap.CENTRE) {
                throw new AssertionError("Unexpected tap over a missing neighbour");
            }
        }
        long elapsed = System.nanoTime() - before;
        if (chunks.getChunkNow(x + 1, z) != null) throw new AssertionError("Tap loaded a neighbour");
        System.out.println("256 Oikos bath tap edge lookups took " + elapsed + " ns");
        if (elapsed > 2_000_000_000L) throw new AssertionError("Tap stalled the server thread");
        test.succeed();
    }
}
