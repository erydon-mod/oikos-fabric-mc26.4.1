package com.oliver.oikos;

import net.minecraft.client.renderer.block.dispatch.BlockStateModelPart;
import net.minecraft.client.renderer.texture.TextureAtlasSprite;
import net.minecraft.client.resources.model.ModelBaker;
import net.minecraft.client.resources.model.ModelDebugName;
import net.minecraft.client.resources.model.ResolvedModel;
import net.minecraft.client.resources.model.UnbakedModel;
import net.minecraft.client.resources.model.cuboid.CuboidModel;
import net.minecraft.client.resources.model.cuboid.CuboidModelElement;
import net.minecraft.client.resources.model.cuboid.UnbakedCuboidGeometry;
import net.minecraft.client.resources.model.geometry.BakedQuad;
import net.minecraft.client.resources.model.sprite.Material;
import net.minecraft.client.resources.model.sprite.MaterialBaker;
import net.minecraft.resources.Identifier;
import org.joml.Vector3fc;

import java.io.IOException;
import java.io.InputStreamReader;
import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.function.Function;

/** CPU-only baker using the game's cuboid parser, inherited geometry and texture bindings. */
public final class TestModelBaker implements ModelBaker, ModelBaker.Interner {
    public record Resolved(String debugName, UnbakedModel wrapped, ResolvedModel parent) implements ResolvedModel {
        List<CuboidModelElement> getElements() {
            return ((UnbakedCuboidGeometry) getTopGeometry()).elements();
        }

        List<Identifier> getModelDependencies() {
            var parent = wrapped.parent();
            return parent == null ? List.of() : List.of(parent);
        }

        Material resolveSprite(String key) {
            return getTopTextureSlots().getMaterial(key);
        }
    }

    private final Map<Identifier, Resolved> cache = new HashMap<>();
    private final Function<Material, TextureAtlasSprite> sprites;
    private MaterialBaker materials;

    public TestModelBaker(Function<Material, TextureAtlasSprite> sprites) {
        this.sprites = sprites;
    }

    @Override public Resolved getModel(Identifier id) {
        var cached = cache.get(id);
        if (cached != null) return cached;
        String path = "/assets/" + id.getNamespace() + "/models/" + id.getPath() + ".json";
        var stream = TestModelBaker.class.getResourceAsStream(path);
        if (stream == null) throw new AssertionError("Missing " + path);
        try (var input = new InputStreamReader(stream, StandardCharsets.UTF_8)) {
            var model = CuboidModel.fromStream(input);
            var parent = model.parent() == null ? null : getModel(model.parent());
            var resolved = new Resolved(id.toString(), model, parent);
            cache.put(id, resolved);
            return resolved;
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }

    @Override public BlockStateModelPart missingBlockModelPart() { throw new AssertionError("Unexpected missing model"); }
    @Override public MaterialBaker materials() {
        if (materials != null) return materials;
        var empty = new net.minecraft.client.renderer.texture.SpriteLoader.Preparations(
                16, 16, 0, null, Map.of(), java.util.concurrent.CompletableFuture.completedFuture(null));
        materials = new MaterialBaker(empty, empty) {
            @Override public Material.Baked get(Material material, ModelDebugName owner) {
                return new Material.Baked(sprites.apply(material), false);
            }
        };
        return materials;
    }
    @Override public ModelBaker.Interner interner() { return this; }
    @Override public Vector3fc vector(Vector3fc vector) { return vector; }
    @Override public BakedQuad.MaterialInfo materialInfo(BakedQuad.MaterialInfo material) { return material; }
    @Override public <T> T compute(SharedOperationKey<T> key) { return key.compute(this); }
}
