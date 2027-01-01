package com.oliver.oikos.client;

import com.mojang.blaze3d.systems.RenderSystem;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientLifecycleEvents;
import org.lwjgl.BufferUtils;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.nio.FloatBuffer;
import com.mojang.renderpearl.api.GpuFormat;

import static org.lwjgl.opengl.GL11.*;
import static org.lwjgl.opengl.GL12.GL_CLAMP_TO_EDGE;
import static org.lwjgl.opengl.GL15.glBindBuffer;
import static org.lwjgl.opengl.GL21.GL_PIXEL_UNPACK_BUFFER;
import static org.lwjgl.opengl.GL21.GL_PIXEL_UNPACK_BUFFER_BINDING;
import static org.lwjgl.opengl.GL30.GL_RGBA32F;

/** Render-thread storage shared by the linked terrain and entity programs. */
public final class LightGridTexture {
    private static final Logger LOG = LoggerFactory.getLogger(LightGridTexture.class);
    private static final String SAMPLER = "oikosLightGrid";
    private static IrisTexture image;
    private static int width, height, maxRows;

    static int maxRows() {
        RenderSystem.assertOnRenderThread();
        if (maxRows == 0) maxRows = glGetInteger(GL_MAX_TEXTURE_SIZE);
        return maxRows;
    }

    private LightGridTexture() {}

    /** Iris chooses an unreserved unit. Programs without the injected sampler use no units. */
    public static void addSampler(Object holder) {
        try {
            var api = Class.forName("net.irisshaders.iris.gl.sampler.SamplerHolder");
            if (!(boolean) api.getMethod("hasSampler", String.class).invoke(holder, SAMPLER)) return;
            if (!IrisTexture.add(holder, SAMPLER, () -> image().view(), false)) {
                LOG.warn("[oikos] Iris did not assign the light grid sampler");
            }
        } catch (ReflectiveOperationException e) {
            LOG.warn("[oikos] Iris light grid sampler unavailable", e);
        }
    }

    static int id() { return image().id(); }

    static IrisTexture image() {
        // Iris can resolve samplers before the first per-frame uniform update.
        if (image == null) upload(BufferUtils.createFloatBuffer(4), 1, 1);
        return image;
    }

    /** A tightly packed direct buffer, one RGBA float tuple per texel. */
    static void upload(FloatBuffer pixels, int w, int h) {
        RenderSystem.assertOnRenderThread();
        if (image == null) {
            ClientLifecycleEvents.CLIENT_STOPPING.register(client -> {
                if (image != null) image.close();
                image = null;
                width = height = maxRows = 0;
            });
        }
        if (image == null || width != w || height != h) {
            var next = new IrisTexture("Oikos light grid", GpuFormat.RGBA32_FLOAT, w, h);
            if (image != null) image.close();
            image = next;
            width = w;
            height = h;
        }
        // Temporarily use the active unit without changing it or the renderer's binding cache.
        int binding = glGetInteger(GL_TEXTURE_BINDING_2D);
        int buffer = glGetInteger(GL_PIXEL_UNPACK_BUFFER_BINDING);
        int row = glGetInteger(GL_UNPACK_ROW_LENGTH);
        int x = glGetInteger(GL_UNPACK_SKIP_PIXELS);
        int y = glGetInteger(GL_UNPACK_SKIP_ROWS);
        try {
            if (buffer != 0) glBindBuffer(GL_PIXEL_UNPACK_BUFFER, 0);
            if (row != 0) glPixelStorei(GL_UNPACK_ROW_LENGTH, 0);
            if (x != 0) glPixelStorei(GL_UNPACK_SKIP_PIXELS, 0);
            if (y != 0) glPixelStorei(GL_UNPACK_SKIP_ROWS, 0);
            glBindTexture(GL_TEXTURE_2D, image.id());
            glTexSubImage2D(GL_TEXTURE_2D, 0, 0, 0, w, h, GL_RGBA, GL_FLOAT, pixels);
        } finally {
            glBindTexture(GL_TEXTURE_2D, binding);
            if (buffer != 0) glBindBuffer(GL_PIXEL_UNPACK_BUFFER, buffer);
            if (row != 0) glPixelStorei(GL_UNPACK_ROW_LENGTH, row);
            if (x != 0) glPixelStorei(GL_UNPACK_SKIP_PIXELS, x);
            if (y != 0) glPixelStorei(GL_UNPACK_SKIP_ROWS, y);
        }
    }
}
