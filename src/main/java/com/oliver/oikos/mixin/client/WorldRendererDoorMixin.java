package com.oliver.oikos.mixin.client;

import com.llamalad7.mixinextras.injector.ModifyExpressionValue;
import com.llamalad7.mixinextras.sugar.Local;
import com.oliver.oikos.HingeMotion;
import net.minecraft.client.PrioritizeChunkUpdates;
import net.minecraft.client.renderer.LevelRenderer;
import net.minecraft.core.SectionPos;
import net.minecraft.client.renderer.state.level.SectionUpdateRenderState;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

/** Vanilla's default NONE otherwise ignores the immediate redraw flag. */
@Mixin(LevelRenderer.class)
abstract class WorldRendererDoorMixin {
    // Only the second mode check, for sections already scheduled to rebuild.
    // Replacement terrain renderers such as Sodium can omit this vanilla path.
    @ModifyExpressionValue(method = "compileSections", require = 0, at = @At(value = "FIELD",
            target = "Lnet/minecraft/client/renderer/state/OptionsRenderState;prioritizeChunkUpdates:Lnet/minecraft/client/PrioritizeChunkUpdates;", ordinal = 1))
    private PrioritizeChunkUpdates oikos$prioritiseDoorSection(PrioritizeChunkUpdates mode, @Local SectionUpdateRenderState section) {
        return mode == PrioritizeChunkUpdates.NONE && HingeMotion.needsRedraw(SectionPos.of(section.sectionNode()))
                ? PrioritizeChunkUpdates.PLAYER_AFFECTED : mode;
    }
}
