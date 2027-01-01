package com.oliver.oikos.mixin.client;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.oliver.oikos.client.BreakParticles;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.client.particle.TerrainParticle;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.core.BlockPos;
import net.minecraft.world.phys.shapes.VoxelShape;
import net.minecraft.world.phys.shapes.Shapes;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

@Mixin(ClientLevel.class)
abstract class BlockBreakParticlesMixin {

    // Keep vanilla's break-effect checks, sprite and tint. Mining hits use a separate method.
    @WrapOperation(method = "addDestroyBlockEffect", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/world/phys/shapes/VoxelShape;forAllBoxes(Lnet/minecraft/world/phys/shapes/Shapes$DoubleLineConsumer;)V"))
    private void oikos$breakFurniture(VoxelShape outline, Shapes.DoubleLineConsumer boxes,
                                      Operation<Void> original, BlockPos pos, BlockState state) {
        if (!BreakParticles.handles(state)) {
            original.call(outline, boxes);
            return;
        }
        var world = (ClientLevel) (Object) this;
        var particles = Minecraft.getInstance().particleEngine;
        BreakParticles.emit(state, outline, (x, y, z, vx, vy, vz) ->
                particles.add(new TerrainParticle(world, pos.getX() + x, pos.getY() + y, pos.getZ() + z,
                        vx, vy, vz, state, pos)));
    }
}
