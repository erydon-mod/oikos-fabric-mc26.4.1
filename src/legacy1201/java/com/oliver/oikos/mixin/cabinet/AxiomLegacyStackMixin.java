package com.oliver.oikos.mixin.cabinet;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.llamalad7.mixinextras.sugar.Local;
import com.llamalad7.mixinextras.sugar.Share;
import com.llamalad7.mixinextras.sugar.ref.LocalRef;
import com.oliver.oikos.SynapheiaColumns;
import net.minecraft.block.BlockState;
import net.minecraft.world.chunk.ChunkSection;
import net.minecraft.world.chunk.WorldChunk;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import java.util.IdentityHashMap;
import java.util.Map;

/** Axiom 5 processes all the chunks in one call, sometimes interleaving sections. */
@Pseudo
@Mixin(targets = "com.moulberry.axiom.packets.AxiomServerboundSetBuffer", remap = false)
abstract class AxiomLegacyStackMixin {
    @WrapOperation(method = "applyBlockBufferServer", require = 0, at = @At(value = "INVOKE", remap = true,
            target = "Lnet/minecraft/world/chunk/ChunkSection;setBlockState(IIILnet/minecraft/block/BlockState;Z)Lnet/minecraft/block/BlockState;"))
    private static BlockState oikos$record(ChunkSection section, int x, int y, int z, BlockState state, boolean lock,
                                           Operation<BlockState> original, @Local WorldChunk chunk,
                                           @Share("columns") LocalRef<Map<WorldChunk, SynapheiaColumns>> edits) {
        var old = original.call(section, x, y, z, state, lock);
        if (old != state && (SynapheiaColumns.tracked(old) || SynapheiaColumns.tracked(state)
                || SynapheiaColumns.supportsRailing(chunk, section, x, y, z))) {
            if (edits.get() == null) edits.set(new IdentityHashMap<>());
            edits.get().computeIfAbsent(chunk, c -> new SynapheiaColumns(c.getBottomY(), c.getHeight()))
                    .mark(chunk, section, x, y, z, old, state);
        }
        return old;
    }

    @Inject(method = "applyBlockBufferServer", at = @At("RETURN"), require = 0)
    private static void oikos$regroup(CallbackInfo ci, @Share("columns") LocalRef<Map<WorldChunk, SynapheiaColumns>> edits) {
        if (edits.get() != null) edits.get().forEach((chunk, columns) -> columns.finish(chunk));
    }
}
