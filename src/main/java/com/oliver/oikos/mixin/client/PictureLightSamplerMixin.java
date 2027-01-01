package com.oliver.oikos.mixin.client;

import com.oliver.oikos.client.LightGridTexture;
import com.oliver.oikos.client.MirrorScene;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** All program paths share this builder. Ask for a unit only after Iris has
 * assigned the pack's own samplers and those from earlier compatibility hooks. */
@Pseudo
@Mixin(targets = "net.irisshaders.iris.samplers.ProgramSamplers", priority = 900, remap = false)
abstract class PictureLightSamplerMixin {
    @Inject(method = "finish", at = @At("HEAD"), require = 0, remap = false)
    private void oikos$lightGrid(CallbackInfo cir) {
        if (!com.oliver.oikos.client.IrisTexture.supportedBackend()) return;
        LightGridTexture.addSampler(this);
        MirrorScene.addSampler(this);
    }
}
