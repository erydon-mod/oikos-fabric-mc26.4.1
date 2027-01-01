package com.oliver.oikos.client;

import net.fabricmc.fabric.api.client.renderer.v1.Renderer;
import com.google.gson.Gson;
import com.oliver.oikos.CofferedCeilingBlock;
import com.oliver.oikos.LightFixture;
import com.oliver.oikos.Oikos;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.client.renderer.texture.TextureAtlasSprite;
import net.minecraft.resources.Identifier;
import net.minecraft.core.BlockPos;
import net.minecraft.world.phys.AABB;
import net.minecraft.core.Direction;
import net.minecraft.world.phys.Vec3;
import net.minecraft.client.renderer.block.BlockAndTintGetter;
import org.junit.jupiter.api.Test;

import java.io.IOException;
import java.lang.reflect.Proxy;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.function.Function;

import static com.oliver.oikos.client.BookshelfDoorPreviewTest.render;
import static com.oliver.oikos.client.BookshelfPreviewTest.*;
import static org.junit.jupiter.api.Assertions.*;

class CofferModelTest {
    private static final BlockPos P = new BlockPos(15, 64, -16);

    @Test void allLayerDepthsUseTheSameBoardsAndKeepTheGrainAtTheCeiling() throws IOException {
        var scenes = new LinkedHashMap<String,List<float[]>>();
        withAtlas(sprites -> {
            var models = new OikosClient.Models(Renderer.get());
            Function<String, TextureAtlasSprite> lookup = path -> {
                String[] parts = path.split("/");
                return sprites[timberOffset(parts[1]) + Integer.parseInt(parts[2])];
            };
            FurnitureBaker baker = new FurnitureBaker() {
                public OikosModel bake(Identifier id, com.mojang.math.Quadrant rotation) {
                    return BookshelfPreviewTest.bake(id.getPath().substring(6), Direction.NORTH, sprites[0], lookup);
                }
            };
            for (var coffer : Oikos.COFFERS) {
                var fallback = bake(coffer.path(), Direction.NORTH, sprites[0], lookup);
                OikosModel first = null;
                for (int n = 1; n <= 8; n++) {
                    var state = coffer.defaultBlockState().setValue(CofferedCeilingBlock.LAYERS, n);
                    var model = models.wrap(fallback, ModelKey.of(state), baker, id -> lookup.apply(id.sprite().getPath()));
                    if (first == null) first = model;
                    assertSame(first, model);
                    for (var below : List.of(Blocks.AIR.defaultBlockState(), Blocks.IRON_CHAIN.defaultBlockState())) {
                        var cells = Map.of(P,state,P.below(),below);
                        var world = (BlockAndTintGetter) Proxy.newProxyInstance(getClass().getClassLoader(),
                                new Class<?>[]{BlockAndTintGetter.class}, (proxy, method, args) -> cells.getOrDefault(args[0], Blocks.AIR.defaultBlockState()));
                        var shadow = PictureLighting.shadows(world, Vec3.atLowerCornerOf(P), Direction.NORTH,
                                LightFixture.GEORGIAN_PENDANT, new AABB(P), .5).data();
                        assertEquals(PictureLighting.pack(CofferedCeilingBlock.deck(n), 1), shadow.m20());
                        var quads = new ArrayList<GeometryQuad>();
                        new SodiumTerrain(world, P).preview(() -> quads.addAll(model.getQuads(state,null,null)));
                        var drawing = new ArrayList<float[]>();
                        double[] bounds = {1, 0};
                        render(cells, P, model).forEach(q -> {
                            var baked = quads.get(drawing.size());
                            var face = baked.direction();
                            int tile = Synapheia.repeatTileIndex(P.getX(),P.getY(),P.getZ(),face);
                            int slot = Math.round(baked.getSprite().getU0() * SLOTS);
                            boolean inlay = slot != timberOffset(coffer.wood()) + tile;
                            if (inlay) assertEquals(timberOffset(Oikos.inlayWood(coffer.wood())) + tile, slot);
                            var row = new float[22];
                            row[0] = inlay ? 1 : 0;
                            row[1] = tile;
                            for (int i=0; i<4; i++) {
                                float u = q.u(i)*SLOTS - slot, v = q.v(i);
                                assertTrue(u >= 0 && u <= 1 && v >= 0 && v <= 1, () -> "UV " + u + " " + v + " " + coffer.path());
                                assertEquals(q.y(i), Float.intBitsToFloat(baked.getVertices()[i*8+1]));
                                bounds[0] = Math.min(bounds[0], q.y(i));
                                bounds[1] = Math.max(bounds[1], q.y(i));
                                int k = 2+5*i;
                                row[k] = q.x(i); row[k+1] = q.y(i); row[k+2] = q.z(i);
                                row[k+3] = 16*u; row[k+4] = 16*v;
                            }
                            drawing.add(row);
                        });
                        assertEquals(drawing.size(), quads.size());
                        assertEquals(below.isAir() ? CofferedCeilingBlock.rim(n) : 0, bounds[0]);
                        assertEquals(1, bounds[1]);
                        if (below.isAir() && (n == 1 || n == 3 || n == 8)) scenes.put(coffer.path()+"/"+n, drawing);
                    }
                }
            }
        });
        Files.writeString(Path.of("coffer-layers.json"), new Gson().toJson(scenes));
    }
}
