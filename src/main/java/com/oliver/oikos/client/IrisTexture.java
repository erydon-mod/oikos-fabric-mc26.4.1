package com.oliver.oikos.client;

import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.renderpearl.api.GpuFormat;
import com.mojang.renderpearl.api.textures.GpuTexture;
import com.mojang.renderpearl.api.textures.GpuTextureView;
import com.mojang.renderpearl.backend.opengl.FrameBufferAttachment;

import java.util.function.Supplier;

/** Iris 1.12.5 binds texture views. Keep the game and GL passes on the same storage. */
public final class IrisTexture implements AutoCloseable {
    private final GpuTexture texture;
    private final GpuTextureView view;

    IrisTexture(String name, GpuFormat format, int width, int height) {
        var device = RenderSystem.getDevice();
        texture = device.createTexture(name,
                GpuTexture.USAGE_TEXTURE_BINDING | GpuTexture.USAGE_RENDER_ATTACHMENT | GpuTexture.USAGE_COPY_DST,
                format, width, height, 1, 1);
        view = device.createTextureView(texture);
    }

    public static boolean supportedBackend() {
        var device = RenderSystem.tryGetDevice();
        return device != null && "OpenGL".equals(device.getDeviceInfo().backendName());
    }

    int id() { return ((FrameBufferAttachment) texture).glId(); }
    GpuTextureView view() { return view; }

    static boolean add(Object holder, String name, Supplier<GpuTextureView> image, boolean linear)
            throws ReflectiveOperationException {
        var api = Class.forName("net.irisshaders.iris.gl.sampler.SamplerHolder");
        var binding = Class.forName(api.getName() + "$TextureBinding");
        var sampler = Class.forName("net.irisshaders.iris.gl.sampler.GlSampler")
                .getField(linear ? "LINEAR" : "NEAREST").get(null);
        var descriptor = binding.getConstructor(Object.class, Supplier.class, Supplier.class)
                .newInstance(name, image, (Supplier<Object>) () -> sampler);
        return (boolean) api.getMethod("addTextureSampler", binding, boolean.class, String[].class)
                .invoke(holder, descriptor, false, new String[]{name});
    }

    @Override public void close() {
        view.close();
        texture.close();
    }
}
