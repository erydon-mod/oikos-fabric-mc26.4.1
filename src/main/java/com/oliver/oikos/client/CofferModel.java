package com.oliver.oikos.client;

import com.oliver.oikos.CofferedCeilingBlock;
import com.oliver.oikos.CofferedCeilingBlock.Mount;
import com.oliver.oikos.Oikos;
import net.fabricmc.fabric.api.client.renderer.v1.Renderer;
import net.minecraft.world.level.block.state.BlockState;
import com.mojang.math.Quadrant;
import net.minecraft.client.renderer.texture.TextureAtlasSprite;
import net.minecraft.resources.Identifier;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.util.RandomSource;
import net.minecraft.client.renderer.block.BlockAndTintGetter;

import java.util.ArrayList;
import java.util.EnumMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.concurrent.atomic.AtomicReferenceArray;
import java.util.function.Supplier;

/** Keep the carving and the mounting hardware independent, sharing the same Synapheia tile. */
final class CofferModel extends ForwardingModel {
    private final EnumMap<Mount, List<Group>> parts = new EnumMap<>(Mount.class);
    private final SurfaceMaterial material;
    private final TextureAtlasSprite[] main, inlay;

    static Identifier part(CofferedCeilingBlock coffer, Mount mount) {
        return Identifier.fromNamespaceAndPath(Oikos.MOD_ID, "block/" + coffer.path() + mount.suffix);
    }

    CofferModel(OikosModel base, CofferedCeilingBlock coffer, FurnitureBaker baker, Renderer renderer,
                TextureAtlasSprite[] main, TextureAtlasSprite[] inlay) {
        wrapped = base;
        this.main = main;
        this.inlay = inlay;
        material = SurfaceMaterial.finder().find();
        for (var mount : Mount.values()) {
            var model = mount == Mount.NONE ? base : baker.bake(part(coffer, mount), Quadrant.R0);
            var groups = new ArrayList<Group>();
            if (model != null) {
                collect(model, null, groups);
                for (var side : Direction.values()) collect(model, side, groups);
            }
            parts.put(mount, groups);
        }
    }

    private void collect(OikosModel model, Direction side, List<Group> groups) {
        var faces = new LinkedHashMap<Direction, List<GeometryQuad>>();
        for (var quad : model.getQuads(null, side, RandomSource.create(0))) {
            faces.computeIfAbsent(quad.direction(), d -> new ArrayList<>()).add(quad);
        }
        faces.forEach((normal, quads) -> groups.add(new Group(normal, side, quads)));
    }

    private final class Group {
        final Direction normal, cull;
        final AtomicReferenceArray<List<GeometryQuad>> tiles = new AtomicReferenceArray<>(8 * Synapheia.TILES);

        Group(Direction normal, Direction cull, List<GeometryQuad> base) {
            this.normal = normal;
            this.cull = cull;
            tiles.set(0, base);
        }

        List<GeometryQuad> at(BlockPos pos, int layers, boolean mount) {
            int tile = pos == null ? 0 : Synapheia.repeatTileIndex(pos.getX(), pos.getY(), pos.getZ(), normal);
            int index = (8 - layers) * Synapheia.TILES + tile;
            var result = tiles.get(index);
            if (result == null) {
                result = tiles.get(0).stream().map(q -> fit(q, tile, layers, mount)).toList();
                if (!tiles.compareAndSet(index, null, result)) return tiles.get(index);
            }
            return result;
        }
    }

    // Keep the UVs of mitred mouldings, dentils and rotated inlay instead of projecting a flat face.
    private GeometryQuad fit(GeometryQuad quad, int tile, int layers, boolean mount) {
        TextureAtlasSprite old = quad.getSprite();
        TextureAtlasSprite next;
        if (old == main[0]) next = main[tile];
        else if (old == inlay[0]) next = inlay[tile];
        else next = old;
        int[] data = quad.getVertices().clone();
        float u = (next.getU1()-next.getU0()) / (old.getU1()-old.getU0());
        float v = (next.getV1()-next.getV0()) / (old.getV1()-old.getV0());
        for (int i = 0; i < data.length; i += data.length / 4) {
            float du = Float.intBitsToFloat(data[i+4]) - old.getU0();
            float dv = Float.intBitsToFloat(data[i+5]) - old.getV0();
            if (layers < 8) {
                float y = Float.intBitsToFloat(data[i+1]);
                // The outer board reaches the fixed ceiling. An external
                // fitting stays put, so lengthen only its timber shaft.
                float target = mount
                        ? y < 1/16f ? y : y + (float)(CofferedCeilingBlock.deck(layers) - CofferedCeilingBlock.RECESS)
                        : y == 1 ? 1 : (float)CofferedCeilingBlock.rim(layers) + (layers == 1 ? y/3 : y);
                data[i+1] = Float.floatToRawIntBits(target);
                if (quad.direction().getAxis().isHorizontal()) dv += (y - target) * (old.getV1() - old.getV0());
            }
            data[i+4] = Float.floatToRawIntBits(next.getU0() + du*u);
            data[i+5] = Float.floatToRawIntBits(next.getV0() + dv*v);
        }
        return new GeometryQuad(data, quad.getTintIndex(), quad.direction(), next, quad.isShade());
    }

    @Override
    public boolean isVanillaAdapter() { return false; }

    @Override
    public void emitBlockQuads(BlockAndTintGetter world, BlockState state, BlockPos pos, Supplier<RandomSource> random,
                               RenderContext context) {
        var mount = CofferedCeilingBlock.mount(world.getBlockState(pos.below()));
        int layers = state.getValue(CofferedCeilingBlock.LAYERS);
        emit(Mount.NONE, layers, pos, context, null);
        if (mount != Mount.NONE) emit(mount, layers, pos, context, null);
    }

    @Override
    public List<GeometryQuad> getQuads(BlockState state, Direction side, RandomSource random) {
        var terrain = SodiumTerrain.current();
        if (state == null) return wrapped.getQuads(null, side, random);
        int layers = state.getValue(CofferedCeilingBlock.LAYERS);
        if (terrain == null || terrain.world == null) {
            if (layers == 8) return wrapped.getQuads(state, side, random);
            var result = new ArrayList<GeometryQuad>();
            for (var group : parts.get(Mount.NONE))
                if (group.cull == side) result.addAll(group.at(null, layers, false));
            return result;
        }
        if (side != null) return List.of();
        var mount = CofferedCeilingBlock.mount(terrain.world.getBlockState(terrain.pos.below()));
        var result = new ArrayList<GeometryQuad>(320);
        emit(Mount.NONE, layers, terrain.pos, null, result);
        if (mount != Mount.NONE) emit(mount, layers, terrain.pos, null, result);
        return result;
    }

    private void emit(Mount mount, int layers, BlockPos pos, RenderContext context, List<GeometryQuad> result) {
        var groups = parts.get(mount);
        if (result != null) {
            for (var group : groups) result.addAll(group.at(pos, layers, mount != Mount.NONE));
        } else {
            var out = context.getEmitter();
            for (var group : groups) {
                if (group.cull != null && context.isFaceCulled(group.cull)) continue;
                for (var q : group.at(pos, layers, mount != Mount.NONE)) material.load(out, q, group.cull).emit();
            }
        }
    }
}
