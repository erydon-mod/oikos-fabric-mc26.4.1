package com.oliver.oikos.client;

import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientLifecycleEvents;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayConnectionEvents;
import net.fabricmc.fabric.api.client.screen.v1.ScreenEvents;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.AlertScreen;
import net.minecraft.client.gui.screens.TitleScreen;
import net.minecraft.world.entity.player.ChatVisiblity;
import net.minecraft.client.gui.components.toasts.SystemToast;
import net.minecraft.network.chat.Component;
import org.slf4j.LoggerFactory;

import java.util.List;
import java.util.StringJoiner;
import java.util.stream.Collectors;

/** Shared Fabric renderer check. Only one family member registers it. */
public final class RendererNotice implements ClientModInitializer {
    private static final FabricLoader LOADER = FabricLoader.getInstance();
    private boolean shown;

    @Override
    public void onInitializeClient() {
        if (LOADER.getObjectShare().putIfAbsent("erydon:renderer_notice", Boolean.TRUE) == null) {
            ClientLifecycleEvents.CLIENT_STARTED.register(this::check);
        }
    }

    private void check(Minecraft client) {
        // Indigo and third-party renderers register in their own client entrypoints.
        if (OikosClient.activeRenderer() != null) return;

        var features = Component.empty();
        // CLIENT_STARTED can precede language loading. Keep diagnostics independent of translations.
        var affected = new StringJoiner(", ");
        for (String id : List.of("erydon", "themelios", "daedalon", "oikos", "botanikos")) {
            if (!LOADER.isModLoaded(id)) continue;
            if (!features.getSiblings().isEmpty()) features.append(", ");
            features.append(Component.translatable("erydon_renderer." + id));
            affected.add(switch (id) {
                case "erydon" -> "masonry, columns, cornices, coping, windows and glazing";
                case "themelios" -> "inlays and connected stone";
                case "daedalon" -> "OBJ decor, lanterns and Glaux";
                case "oikos" -> "wood grain, joins, hidden doors and cabinet glass";
                case "botanikos" -> "lawns, hedges and plant variation";
                default -> id;
            });
        }
        var message = Component.translatable("erydon_renderer.impact", features).append("\n\n")
                .append(Component.translatable(LOADER.isModLoaded("sodium")
                        ? "erydon_renderer.sodium" : "erydon_renderer.fabric"));
        String versions = List.of("minecraft", "fabricloader", "fabric-api", "fabric-renderer-api-v1",
                "fabric-renderer-indigo", "sodium", "indium", "iris", "erydon", "themelios",
                "daedalon", "oikos", "botanikos", "lithotheca", "metrakron").stream()
                .map(id -> id + "=" + LOADER.getModContainer(id)
                        .map(mod -> mod.getMetadata().getVersion().getFriendlyString()).orElse("absent"))
                .collect(Collectors.joining(" "));
        LoggerFactory.getLogger("ERYDON").warn("No Fabric renderer registered. Affected features: {}. "
                + "Restore Indigo with Fabric API 0.170.1 for Minecraft 26.4.1. Restart Minecraft. [{}]", affected, versions);

        // The title can be created before or after CLIENT_STARTED. Never replace a loading screen.
        ScreenEvents.AFTER_INIT.register((mc, screen, width, height) -> {
            if (!shown && screen instanceof TitleScreen) mc.execute(() -> showOnTitle(mc, message));
        });
        showOnTitle(client, message);
        // Quick Play can skip the title entirely.
        ClientPlayConnectionEvents.JOIN.register((handler, sender, mc) -> {
            if (!shown) {
                shown = true;
                if (mc.options.chatVisibility().get() == ChatVisiblity.HIDDEN) {
                    SystemToast.add(mc.gui.toastManager(), SystemToast.SystemToastId.PERIODIC_NOTIFICATION,
                            Component.translatable("erydon_renderer.title"), message);
                } else {
                    mc.player.sendSystemMessage(message);
                }
            }
        });
    }

    private void showOnTitle(Minecraft client, Component message) {
        if (shown || !(client.gui.screen() instanceof TitleScreen title)) return;
        shown = true;
        client.gui.setScreen(new AlertScreen(() -> client.gui.setScreen(title),
                Component.translatable("erydon_renderer.title"), message));
    }
}
