package com.oliver.oikos.client;

import net.fabricmc.fabric.api.client.renderer.v1.mesh.Mesh;
import net.fabricmc.fabric.api.client.renderer.v1.mesh.MutableMesh;
import net.fabricmc.fabric.api.client.renderer.v1.mesh.MutableQuadView;
import net.fabricmc.fabric.api.client.renderer.v1.mesh.QuadEmitter;
import net.fabricmc.fabric.api.util.TriState;
import net.minecraft.client.renderer.chunk.ChunkSectionLayer;
import net.minecraft.client.renderer.texture.TextureAtlasSprite;
import net.minecraft.client.resources.model.sprite.Material;
import net.minecraft.core.Direction;

/** Furniture meshes predate per-quad render properties. Keep the finish
 * independent of UV projection and allow the active renderer to own the mesh. */
record SurfaceMaterial(ChunkSectionLayer layer, boolean emissive, boolean flat, TriState ao) {
    static Finder finder() { return new Finder(); }

    static final class Finder {
        private ChunkSectionLayer layer;
        private boolean emissive, flat;
        private TriState ao = TriState.DEFAULT;
        Finder blendMode(ChunkSectionLayer layer) { this.layer = layer; return this; }
        Finder emissive(boolean value) { emissive = value; return this; }
        Finder disableDiffuse(boolean value) { flat = value; return this; }
        Finder ambientOcclusion(TriState value) { ao = value; return this; }
        SurfaceMaterial find() { return new SurfaceMaterial(layer, emissive, flat, ao); }
    }

    QuadEmitter apply(QuadEmitter out) {
        if (layer != null) out.chunkLayer(layer);
        if (flat) out.shadeDirectionOverride(Direction.UP);
        return out.emissive(emissive).ambientOcclusion(ao);
    }

    QuadEmitter load(QuadEmitter out, GeometryQuad quad, Direction cull) {
        return apply(quad.load(out, cull));
    }

    // Fabric's materialBake chooses a new terrain layer from the sampled texels.
    // A sprite change on an existing piece must keep its authored glass or solid pass.
    static void retile(MutableQuadView quad, TextureAtlasSprite sprite, int flags) {
        var layer = quad.chunkLayer();
        quad.materialBake(new Material.Baked(sprite, false), flags);
        quad.chunkLayer(layer);
    }

    static Mesh finish(MutableMesh builder) {
        Mesh mesh = builder.immutableCopy();
        builder.clear();
        return mesh;
    }
}
