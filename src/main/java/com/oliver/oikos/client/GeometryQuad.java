package com.oliver.oikos.client;

import net.fabricmc.fabric.api.client.renderer.v1.mesh.QuadEmitter;
import net.fabricmc.fabric.api.client.renderer.v1.mesh.QuadView;
import net.minecraft.client.model.geom.builders.UVPair;
import net.minecraft.client.renderer.texture.TextureAtlasSprite;
import net.minecraft.client.resources.model.geometry.BakedQuad;
import net.minecraft.client.resources.model.sprite.Material;
import net.minecraft.core.Direction;
import org.joml.Vector3f;

// The authored transforms work on four interleaved vertices. Convert once per baked
// quad, retaining Minecraft's material metadata when no transform was needed.
public final class GeometryQuad {
    private final int[] vertices;
    private volatile BakedQuad baked;
    private final TextureAtlasSprite sprite;
    private final Direction face;
    private final int tint;
    private final boolean shade;

    public GeometryQuad(int[] data, int tint, Direction face, TextureAtlasSprite sprite, boolean shade) {
        this.vertices = data;
        this.shade = shade;
        this.sprite = sprite;
        this.face = face;
        this.tint = tint;
    }

    GeometryQuad(BakedQuad source) {
        this(source, new int[32]);
    }

    private GeometryQuad(BakedQuad source, int[] target) {
        this(target, source.materialInfo().tintIndex(), source.direction(), source.materialInfo().sprite(),
                source.materialInfo().shadeDirectionOverride() == null);
        baked = source;
        for (int i = 0; i < 4; i++) {
            var pos = source.position(i);
            int at = i * 8;
            vertices[at] = Float.floatToRawIntBits(pos.x());
            vertices[at + 1] = Float.floatToRawIntBits(pos.y());
            vertices[at + 2] = Float.floatToRawIntBits(pos.z());
            vertices[at + 3] = -1;
            vertices[at + 4] = Float.floatToRawIntBits(UVPair.unpackU(source.packedUV(i)));
            vertices[at + 5] = Float.floatToRawIntBits(UVPair.unpackV(source.packedUV(i)));
        }
    }

    /** Vanilla baked quads omit the per-vertex data used by mesh previews and transforms. */
    GeometryQuad(QuadView source, TextureAtlasSprite sprite) {
        this(source, sprite, new int[32]);
    }

    GeometryQuad(QuadView source, TextureAtlasSprite sprite, int[] target) {
        this(source.toBakedQuad(sprite), target);
        for (int i = 0; i < 4; i++) {
            int at = i * 8;
            vertices[at + 3] = source.color(i);
            vertices[at + 6] = source.lightmap(i);
            vertices[at + 7] = 0;
            if (source.hasNormal(i)) {
                vertices[at + 7] = normalByte(source.normalX(i))
                        | normalByte(source.normalY(i)) << 8 | normalByte(source.normalZ(i)) << 16;
            }
        }
    }

    private static int normalByte(float component) {
        return Math.round(component * 127.0F) & 0xff;
    }

    private Vector3f position(int i) {
        int at = i * 8;
        return new Vector3f(value(at), value(at + 1), value(at + 2));
    }

    private float value(int at) { return Float.intBitsToFloat(vertices[at]); }
    private long uv(int i) { return UVPair.pack(value(i * 8 + 4), value(i * 8 + 5)); }
    public int[] getVertices() { return vertices; }
    public boolean isTinted() { return tint >= 0; }
    public int getTintIndex() { return tint; }
    public TextureAtlasSprite getSprite() { return sprite; }
    public Direction direction() { return face; }
    public boolean isShade() { return shade; }

    // Intermediate geometry used for clipping and collision checks never needs a GPU material.
    public BakedQuad baked() {
        BakedQuad result = baked;
        if (result == null) {
            var info = BakedQuad.MaterialInfo.of(new Material.Baked(sprite, false), sprite.transparency(),
                    tint, shade ? null : face, 0);
            result = new BakedQuad(position(0), position(1), position(2), position(3),
                    uv(0), uv(1), uv(2), uv(3), face, info);
            baked = result;
        }
        return result;
    }

    // Vanilla's baked quad carries positions, UVs and material, but omits
    // authored per-vertex normals, colour and light. Restore them for Fabric.
    QuadEmitter load(QuadEmitter out, Direction cull) {
        out.fromBakedQuad(baked()).cullFace(cull);
        for (int i = 0; i < 4; i++) {
            int at = i * 8;
            int normal = vertices[at + 7];
            if (normal != 0) {
                out.normal(i, (byte) normal / 127f, (byte) (normal >>> 8) / 127f, (byte) (normal >>> 16) / 127f);
            }
            if (vertices[at + 3] != -1) out.color(i, vertices[at + 3]);
            if (vertices[at + 6] != 0) out.lightmap(i, vertices[at + 6]);
        }
        return out;
    }

    GeometryQuad withProjectedUVs(BakedQuad projected) {
        if (projected == baked) return this;
        // Preserve all authored normals, colors and light values in the CPU representation.
        int[] data = vertices.clone();
        for (int i = 0; i < 4; i++) {
            data[i * 8 + 4] = Float.floatToRawIntBits(UVPair.unpackU(projected.packedUV(i)));
            data[i * 8 + 5] = Float.floatToRawIntBits(UVPair.unpackV(projected.packedUV(i)));
        }
        var result = new GeometryQuad(data, tint, face, sprite, shade);
        result.baked = projected;
        return result;
    }
}
