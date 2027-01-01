package com.oliver.oikos.client;

import com.oliver.oikos.PictureLightBlock;
import com.oliver.oikos.SwitchBlock;
import com.oliver.oikos.SwitchBlockEntity;
import com.oliver.oikos.SwitchLayout;
import net.minecraft.client.gui.Font;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.blockentity.BlockEntityRenderer;
import net.minecraft.client.renderer.blockentity.BlockEntityRendererProvider;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;

import java.util.LinkedHashMap;
import java.util.Map;
import java.util.function.ToIntFunction;

/** Only the inscription uses an entity draw. The cast plaque and key stay in terrain. */
final class SwitchLabelRenderer implements BlockEntityRenderer<SwitchBlockEntity, SwitchLabelRenderer.State> {
    private final Font font;
    private final Map<String, Inscription> names = new LinkedHashMap<>(64, .75f, true) {
        @Override protected boolean removeEldestEntry(Map.Entry<String, Inscription> eldest) {
            return size() > 256;
        }
    };

    SwitchLabelRenderer(BlockEntityRendererProvider.Context context) {
        font = context.font();
    }

    record Inscription(String first, String second, float scale) {
        // Keep words whole where possible. A very long unbroken name
        // can fill both lines without breaking a surrogate pair.
        static Inscription fit(String name, ToIntFunction<String> width) {
            int longest = width.applyAsInt(name);
            String first = name, second = "";
            if (longest > 61) {
                for (int i = 1; i < name.length()-1; i++) {
                    if (!Character.isWhitespace(name.charAt(i))) continue;
                    var a = name.substring(0, i).stripTrailing();
                    var b = name.substring(i+1).stripLeading();
                    int span = Math.max(width.applyAsInt(a), width.applyAsInt(b));
                    if (span < longest) {
                        longest = span;
                        first = a;
                        second = b;
                    }
                }
            }
            if (longest > 92 && second.isEmpty()) {
                for (int i = 1; i < name.length(); i++) {
                    if (Character.isLowSurrogate(name.charAt(i))) continue;
                    int span = Math.max(width.applyAsInt(name.substring(0, i)), width.applyAsInt(name.substring(i)));
                    if (span < longest) {
                        longest = span;
                        first = name.substring(0, i);
                        second = name.substring(i);
                    }
                }
            }
            float scale = Math.min(second.isEmpty() ? .46f : .268f, 18f / Math.max(1, longest));
            return new Inscription(first, second, scale / 64);
        }
    }

    @Override public int getViewDistance() { return 20; }

    static final class State extends net.minecraft.client.renderer.blockentity.state.BlockEntityRenderState {
        net.minecraft.core.Direction front;
        double seat;
        String[] labels = new String[0];
    }

    @Override public State createRenderState() { return new State(); }

    @Override public void extractRenderState(SwitchBlockEntity plate, State out, float delta,
            net.minecraft.world.phys.Vec3 camera, net.minecraft.client.renderer.feature.ModelFeatureRenderer.CrumblingOverlay overlay) {
        BlockEntityRenderer.super.extractRenderState(plate, out, delta, camera, overlay);
        var state = plate.getBlockState();
        var world = plate.getLevel();
        out.labels = new String[0];
        if (world == null || !(state.getBlock() instanceof SwitchBlock)) return;
        out.front = state.getValue(SwitchBlock.FACING);
        out.seat = PictureLightBlock.inset(world, plate.getBlockPos(), state);
        out.labels = new String[state.getValue(SwitchBlock.COUNT)];
        for (int i = 0; i < out.labels.length; i++) out.labels[i] = plate.label(i);
    }

    @Override public void submit(State state, PoseStack matrices, SubmitNodeCollector consumers,
            net.minecraft.client.renderer.state.level.CameraRenderState camera) {
        int count = state.labels.length, light = state.lightCoords;
        if (count == 0) return;
        var front = state.front;
        double seat = state.seat;
        matrices.pushPose();
        matrices.translate(.5, .5, .5);
        matrices.rotate(Axis.YP.rotationDegrees(-front.toYRot()));
        for (int key = 0; key < count; key++) {
            String name = state.labels[key];
            if (name == null) continue;
            var text = names.computeIfAbsent(name, n -> Inscription.fit(n, font::width));
            matrices.pushPose();
            matrices.translate(SwitchLayout.x(count, key)/64d, (SwitchLayout.y(count, key)+SwitchLayout.LABEL_Y)/64d,
                    -.5 - seat + (SwitchLayout.LABEL_DEPTH + .075)/64d);
            matrices.scale(text.scale, -text.scale, text.scale);
            boolean pair = !text.second.isEmpty();
            line(text.first, pair ? -9 : -4, matrices, consumers, light);
            if (pair) line(text.second, 1, matrices, consumers, light);
            matrices.popPose();
        }
        matrices.popPose();
    }

    private void line(String name, int y, PoseStack matrices, SubmitNodeCollector consumers, int light) {
        consumers.submitText(matrices, -font.width(name) / 2f, y,
                net.minecraft.network.chat.Component.literal(name).getVisualOrderText(), false,
                Font.DisplayMode.NORMAL, light, 0xff28180e, 0, 0);
    }
}
