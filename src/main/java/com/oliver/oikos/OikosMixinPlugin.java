package com.oliver.oikos;

import net.fabricmc.loader.api.FabricLoader;
import org.objectweb.asm.tree.ClassNode;
import org.spongepowered.asm.mixin.extensibility.IMixinConfigPlugin;
import org.spongepowered.asm.mixin.extensibility.IMixinInfo;

import java.util.ArrayList;
import java.util.List;
import java.util.Set;

/** Load only the compatibility hooks for the installed mods and distribution. */
public final class OikosMixinPlugin implements IMixinConfigPlugin {
    private boolean common;

    @Override
    public void onLoad(String mixinPackage) {
        common = mixinPackage.equals("com.oliver.oikos.mixin.cabinet");
    }

    // Both the target and descriptor are private to the installed Lithium build.
    static boolean supportsSweeper(String version) {
        return "0.27.1+mc26.4".equals(version);
    }

    @Override
    public List<String> getMixins() {
        var loader = FabricLoader.getInstance();
        var hooks = new ArrayList<String>();
        if (common) {
            if (loader.getModContainer("lithium").filter(mod -> supportsSweeper(
                    mod.getMetadata().getVersion().getFriendlyString()) && mod.findPath(
                    "net/caffeinemc/mods/lithium/common/entity/movement/ChunkAwareBlockCollisionSweeper.class").isPresent()).isPresent()) {
                hooks.add("SpiralStairCollisionSweeperMixin");
            }
            if (loader.getModContainer("erydon").flatMap(mod -> mod.findPath(
                    "com/oliver/erydon/command/ErydonSwapFamilyDatabase$AvailabilityIndex.class")).isPresent()) {
                hooks.add("ErydonSwapMixin");
            }
            var axiom = loader.getModContainer("axiom");
            if (axiom.isEmpty()) return hooks;
            String packet = "com/moulberry/axiom/packets/AxiomServerboundSetBuffer";
            if (axiom.get().findPath(packet + "$SetBlockBufferChunkProcessHandler.class").isPresent()) {
                hooks.add("AxiomStackMixin");
            }
            return hooks;
        }
        if (loader.getModContainer("lithotheca").filter(mod ->
                Set.of("1.0.1", "1.0.2", "1.0.3").contains(mod.getMetadata().getVersion().getFriendlyString())).isPresent()) {
            hooks.add("LithothecaProfileMixin");
        }
        if (loader.getModContainer("erydon").flatMap(mod ->
                mod.findPath("com/oliver/erydon/client/pom/MetallicLookupTexture.class")).isPresent()) {
            hooks.add("ErydonBronzeMixin");
        }
        if (loader.getModContainer("axiom").flatMap(mod ->
                mod.findPath("com/moulberry/axiom/render/BlockRenderCache.class")).isPresent()) {
            hooks.add("AxiomInventoryIconMixin");
        }
        // Only instrument the known Iris uniform and in-memory program APIs.
        if (supportsPictureLights()) {
            hooks.addAll(List.of("PictureLightWorldMixin", "PictureLightProgramMixin",
                    "PictureLightUniformMixin", "PictureLightSamplerMixin"));
            hooks.add("MirrorProgramMixin");
        }
        hooks.addAll(terrainHooks(version(loader, "sodium"), version(loader, "indium"), version(loader, "iris"),
                loader.getModContainer("daedalon").flatMap(mod -> mod.findPath(
                        "com/oliver/daedalon/mixin/client/iris/XHFPTerrainVertexMixin.class")).isPresent()));
        return hooks;
    }

    private static String version(FabricLoader loader, String mod) {
        // Modern Sodium provides the "indium" alias. Only a standalone Indium
        // installation requires the old renderer exclusion.
        return loader.getModContainer(mod).map(container -> container.getMetadata())
                .filter(metadata -> mod.equals(metadata.getId()))
                .map(metadata -> metadata.getVersion().getFriendlyString()).orElse(null);
    }

    static List<String> terrainHooks(String sodium, String indium, String iris, boolean daedalonWater) {
        if (!"0.9.4+mc26.4".equals(sodium) || indium != null || !supportsIris(iris)) return List.of();
        // These Sodium builds emit Fabric quads directly. Daedalon supplies
        // the shared water bridge only when its terrain hook is present.
        var hooks = new ArrayList<>(List.of("IrisSofaNormalsMixin"));
        if (!daedalonWater) hooks.addAll(List.of("IrisWaterIdsMixin", "IrisWaterVertexMixin", "IrisWaterProgramMixin"));
        return hooks;
    }

    static boolean supportsIris(String version) {
        return "1.12.5+mc26.4.1".equals(version);
    }

    /** Gate both the Iris hooks and the client chunk index on the same API version. */
    public static boolean supportsPictureLights() {
        return supportsIris(version(FabricLoader.getInstance(), "iris"));
    }

    @Override public boolean shouldApplyMixin(String target, String mixin) { return true; }
    @Override public String getRefMapperConfig() { return null; }
    @Override public void acceptTargets(Set<String> ours, Set<String> others) {}
    @Override public void preApply(String target, ClassNode node, String mixin, IMixinInfo info) {}
    @Override public void postApply(String target, ClassNode node, String mixin, IMixinInfo info) {}
}
