package com.oliver.oikos.client;

import com.mojang.blaze3d.vertex.PoseStack;
import net.fabricmc.fabric.api.client.renderer.v1.mesh.Mesh;
import net.fabricmc.fabric.api.client.rendering.v1.PictureInPictureRendererRegistry;
import net.minecraft.client.gui.navigation.ScreenRectangle;
import net.minecraft.client.gui.render.pip.PictureInPictureRenderer;
import net.minecraft.client.renderer.Sheets;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.state.gui.pip.PictureInPictureRenderState;
import net.minecraft.client.renderer.texture.OverlayTexture;
import com.oliver.oikos.PictureLightBlock;
import com.oliver.oikos.SwitchLights;
import com.oliver.oikos.SwitchSurvey;
import com.oliver.oikos.WineRackBlock;

import net.minecraft.world.level.block.RenderShape;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.resources.Identifier;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.phys.Vec3;
import net.minecraft.util.RandomSource;

import org.joml.Matrix4f;
import org.joml.Vector3f;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * One editor-local buffer of visible baked block models. No terrain pass or world camera changes.
 */
final class SwitchRoom implements AutoCloseable {
    private static final int MAX_QUADS = 125_000;
    private static final Identifier BULB = Identifier.fromNamespaceAndPath("oikos", "block/lights/bulb_lit");
    private final Minecraft client = Minecraft.getInstance();
    private final ClientLevel world;
    private final SwitchSurvey.Room room;
    private final SodiumTerrain.Scratch scratch = new SodiumTerrain.Scratch();
    private final RandomSource random = RandomSource.create();
    private final Matrix4f projection = new Matrix4f();
    private final List<Vector3f> bounds = new ArrayList<>();
    private final List<BlockPos> sources;
    private final Set<BlockPos> pins;
    private final List<BlockPos> drawOrder;
    private final Map<BlockPos, SwitchLights.Power> devices = new HashMap<>();
    private Mesh mesh;
    private int lastRadius = -1, lastSides, lastBrightness, count;
    private Object atlas;
    private final BlockPos origin;

    SwitchRoom(ClientLevel world, BlockPos origin, List<BlockPos> sources) {
        this.world = world;
        this.origin = origin;
        this.room = SwitchSurvey.room(world, origin);
        this.sources = sources;
        // Previously linked fixtures remain editable in the list, even if
        // the current room no longer contains their models.
        this.pins = mapPins(room.blocks(), sources);
        // Keep selectable bodies ahead of scenery even in a very dense build.
        drawOrder = new ArrayList<>(room.blocks());
        drawOrder.sort(java.util.Comparator.comparing(p -> !pins.contains(p)));
        refresh();
    }

    static Set<BlockPos> mapPins(List<BlockPos> blocks, List<BlockPos> sources) {
        var pins = new HashSet<>(sources);
        pins.retainAll(new HashSet<>(blocks));
        return pins;
    }

    boolean available(BlockPos body) {
        return pins.contains(body) && power(body) != SwitchLights.Power.MISSING;
    }

    boolean lit(BlockPos body) {
        return power(body) == SwitchLights.Power.ON;
    }

    SwitchLights.Power power(BlockPos body) {
        return devices.getOrDefault(body, SwitchLights.Power.MISSING);
    }

    // State changes can come from testing, another switch, or another player.
    void refresh() {
        for (var pos : sources) {
            var state = SwitchLights.power(world, pos);
            // Lowered-open and lowered-closed have different geometry.
            if (devices.put(pos, state) != state) lastRadius = -1;
        }
    }

    static Vec3 centre(ClientLevel world, BlockPos body) {
        if (world.hasChunkAt(body)) {
            var state = world.getBlockState(body);
            if (state.getBlock() instanceof PictureLightBlock)
                return PictureLightBlock.source(world, body, state);
            var outline = state.getShape(world, body);
            if (SwitchLantern.supports(state)) return SwitchLantern.form(state, outline).centre(body);
            if (!outline.isEmpty()) return outline.bounds().getCenter().add(Vec3.atLowerCornerOf(body));
        }
        return Vec3.atCenterOf(body);
    }

    Vector3f project(Vec3 point) {
        return projection.transformPosition(
                new Vector3f(
                        (float) (point.x - origin.getX()),
                        (float) (point.y - origin.getY()),
                        (float) (point.z - origin.getZ())));
    }

    // Vertex colours saturate at 1. Leave headroom above the default 100%.
    static float previewLight(boolean on, int percent) {
        return on ? .66f + .56f * percent / LightingControl.MAX : .66f;
    }

    private void bake(int radius, int sides) {
        lastBrightness = PictureLighting.intensity;
        lastSides = sides;
        lastRadius = radius;
        count = 0;
        bounds.clear();
        record Point(Vec3 centre, double power) {}
        var points = new ArrayList<Point>();
        for (var pos : pins) {
            int dx = pos.getX() - origin.getX(), dz = pos.getZ() - origin.getZ();
            if (dx*dx + dz*dz > radius*radius || !lit(pos) || !world.hasChunkAt(pos)) continue;
            var block = world.getBlockState(pos).getBlock();
            // A rack lights its own shelves. Its shared switch pin is not a room light.
            if (block instanceof WineRackBlock) continue;
            double power = block instanceof PictureLightBlock ? .44 * lastBrightness / 100 : .44;
            points.add(new Point(centre(world, pos), power));
        }
        var bulb = client.getAtlasManager().getAtlasOrThrow(net.minecraft.data.AtlasIds.BLOCKS).getSprite(BULB);
        var buf = new RoomBuffer();
        for (var pos : drawOrder) {
            int x = pos.getX() - origin.getX(),
                    y = pos.getY() - origin.getY(),
                    z = pos.getZ() - origin.getZ();
            if (x * x + z * z > radius * radius || !world.hasChunkAt(pos))
                continue;
            var state = world.getBlockState(pos);
            boolean fitting = SwitchLights.candidate(state);
            if (state.getRenderShape() != RenderShape.MODEL || !fitting && room.cut(pos, sides))
                continue;
            var model = OikosModel.forState(state);
            bounds.add(new Vector3f(x, y, z));
            if (fitting && SwitchLantern.supports(state)) {
                var lantern = SwitchLantern.form(state, state.getShape(world, pos));
                if (count + lantern.quads() > MAX_QUADS) continue;
                lantern.draw(buf, pos.subtract(origin), model.getParticleIcon(), bulb);
                count += lantern.quads();
                continue;
            }
            double warmth = 0;
            for (var point : points)
                warmth += point.power() / (1 + point.centre().distanceToSqr(
                        pos.getX() + .5, pos.getY() + .5, pos.getZ() + .5));
            float light = (float) Math.min(1.15, .64 + warmth);
            // A wall of wine racks shares one pin, but every strip lights its own case.
            if (state.getBlock() instanceof WineRackBlock) light = previewLight(state.getValue(WineRackBlock.LIT), lastBrightness);
            else if (state.getBlock() instanceof PictureLightBlock) light = previewLight(lit(pos), lastBrightness);
            else if (fitting) light = lit(pos) ? 1.22f : .66f;
            float brightness = light;
            if (count >= MAX_QUADS) break;
            if (SodiumTerrain.furniture(model)) {
                // The same material projection, neighbours and layer offsets as the terrain
                // mesh.
                var terrain = new SodiumTerrain(world, pos, scratch);
                terrain.preview(
                        () -> {
                            append(
                                    buf,
                                    model.getQuads(state, null, random),
                                    pos,
                                    state,
                                    brightness);
                            // Polished boards (including the floor) bucket their exterior faces
                            // by direction.
                            if (model instanceof PolishedModel)
                                for (var d : Direction.values()) {
                                    if (d != Direction.DOWN)
                                        append(
                                                buf,
                                                model.getQuads(state, d, random),
                                                pos,
                                                state,
                                                brightness);
                                }
                            if (!terrain.glass.isEmpty())
                                append(buf, terrain.glass, pos, state, brightness);
                        });
            } else {
                long seed = state.getSeed(pos);
                random.setSeed(seed);
                append(buf, model.getQuads(state, null, random), pos, state, light);
                for (var d : Direction.values()) {
                    if (d == Direction.DOWN) continue;
                    random.setSeed(seed);
                    append(buf, model.getQuads(state, d, random), pos, state, light);
                }
            }
        }
        mesh = buf.mesh.immutableCopy();
    }

    static final class RoomBuffer {
        private final net.fabricmc.fabric.api.client.renderer.v1.mesh.MutableMesh mesh = OikosClient.meshRenderer().mutableMesh();
        private final net.fabricmc.fabric.api.client.renderer.v1.mesh.QuadEmitter out = mesh.emitter();
        private int corner;

        RoomBuffer addVertex(float x, float y, float z) {
            out.pos(corner, x, y, z);
            return this;
        }

        RoomBuffer setUv(float u, float v) {
            out.uv(corner, u, v);
            return this;
        }

        void setColor(int r, int g, int b, int alpha) {
            out.color(corner, (alpha << 24) | (r << 16) | (g << 8) | b).lightmap(corner, 0xf000f0);
            if (++corner == 4) {
                out.emit();
                corner = 0;
            }
        }
    }

    private void append(
            RoomBuffer buf, List<GeometryQuad> quads, BlockPos pos, BlockState state, float light) {
        int x = pos.getX() - origin.getX(),
                y = pos.getY() - origin.getY(),
                z = pos.getZ() - origin.getZ();
        for (var q : quads) {
            if (count == MAX_QUADS) return;
            int[] a = q.getVertices();
            int step = a.length / 4;
            if (step < 6) continue;
            float shade =
                    light
                            * switch (q.direction().getAxis()) {
                                case X -> .81f;
                                case Z -> .95f;
                                case Y -> q.direction() == Direction.DOWN ? .58f : 1f;
                            };
            int color =
                    q.isTinted()
                            ? client.getBlockColors().getTintSource(state, q.getTintIndex()).colorInWorld(state, world, pos)
                            : -1;
            int r = Math.min(255, (int) ((color >> 16 & 255) * shade));
            int g = Math.min(255, (int) ((color >> 8 & 255) * shade * .97f));
            int b = Math.min(255, (int) ((color & 255) * shade * .91f));
            for (int i = 0; i < 4; i++) {
                int j = i * step;
                buf.addVertex(
                                x + Float.intBitsToFloat(a[j]),
                                y + Float.intBitsToFloat(a[j + 1]),
                                z + Float.intBitsToFloat(a[j + 2]))
                        .setUv(Float.intBitsToFloat(a[j + 4]), Float.intBitsToFloat(a[j + 5]))
                        .setColor(r, g, b, 255);
            }
            count++;
        }
    }

    void draw(
            GuiGraphicsExtractor ctx,
            int left,
            int top,
            int width,
            int height,
            float angle,
            boolean plan,
            int radius,
            boolean dimming) {
        float yaw = plan ? 0 : (float) Math.toRadians(angle);
        float pitch = (float) Math.toRadians(plan ? 90 : 30);
        int sides = plan ? 0 : cameraSides(yaw);
        var current = client.getModelManager().getBlockStateModelSet().missingModel();
        // Update once on release, never rebuild a dense room on every slider step.
        if (atlas != current || lastRadius != radius || sides != lastSides
                || !dimming && lastBrightness != PictureLighting.intensity) {
            atlas = current;
            bake(radius, sides);
        }
        var camera = new Matrix4f().rotateX(pitch).rotateY(-yaw);
        var low = new Vector3f(Float.POSITIVE_INFINITY);
        var high = new Vector3f(Float.NEGATIVE_INFINITY);
        var v = new Vector3f();
        for (var p : bounds) {
            camera.transformPosition(v.set(p).add(.5f, .5f, .5f));
            low.min(v);
            high.max(v);
        }
        if (bounds.isEmpty()) {
            low.set(-1, -1, -1);
            high.set(1, 1, 1);
        }
        float scale =
                Math.min(
                        (width - 8) / (high.x - low.x + 1.6f),
                        (height - 6) / (high.y - low.y + 1.9f));
        projection
                .identity()
                .translate(left + width * .5f, top + height * .5f, 100)
                .scale(scale, -scale, 2)
                .translate(-(low.x + high.x) * .5f, -(low.y + high.y) * .5f, 0)
                .mul(camera);
        if (mesh == null || count == 0) return;
        ctx.guiRenderState.addPicturesInPictureState(new Scene(left, top, left + width, top + height, scale,
                ctx.scissorStack.peek(), new Vector3f(low).add(high).mul(.5f), camera, mesh));
    }

    static void register() {
        PictureInPictureRendererRegistry.register(context -> new RoomRenderer());
    }

    private record Scene(int x0, int y0, int x1, int y1, float scale, ScreenRectangle scissorArea,
                         Vector3f centre, Matrix4f rotation, Mesh mesh) implements PictureInPictureRenderState {
        @Override public ScreenRectangle bounds() {
            return PictureInPictureRenderState.getBounds(x0, y0, x1, y1, scissorArea);
        }
    }

    private static final class RoomRenderer extends PictureInPictureRenderer<Scene> {
        @Override public Class<Scene> getRenderStateClass() { return Scene.class; }
        @Override protected String getTextureLabel() { return "Oikos switch room"; }
        @Override protected float getTranslateY(int height, int scale) { return height * .5f; }

        @Override protected void renderToTexture(Scene scene, PoseStack pose, SubmitNodeCollector collector) {
            pose.scale(1, -1, -1);
            pose.translate(-scene.centre.x, -scene.centre.y, 0);
            pose.mulPose(scene.rotation);
            collector.submitCustomGeometry(pose, Sheets.cutoutBlockItemSheet(),
                    (matrix, output) -> scene.mesh.forEach(quad -> quad.buffer(OverlayTexture.NO_OVERLAY, matrix, output)));
        }
    }

    static int cameraSides(float yaw) {
        double x = Math.sin(yaw), z = Math.cos(yaw);
        return (Math.abs(x) < .001 ? 0 : x > 0 ? SwitchSurvey.EAST : SwitchSurvey.WEST)
                | (Math.abs(z) < .001 ? 0 : z > 0 ? SwitchSurvey.SOUTH : SwitchSurvey.NORTH);
    }

    @Override
    public void close() {
        mesh = null;
    }
}
