package com.oliver.oikos.client;

import net.fabricmc.fabric.api.client.renderer.v1.Renderer;
import net.fabricmc.fabric.api.client.renderer.v1.mesh.QuadEmitter;
import net.fabricmc.fabric.api.client.renderer.v1.mesh.QuadView;
import net.minecraft.client.renderer.texture.TextureAtlasSprite;
import net.minecraft.core.BlockPos;
import net.minecraft.client.renderer.block.BlockAndTintGetter;

import java.util.ArrayList;
import java.util.List;

/**
 * Position and mesh storage for offline draws such as the room and mirror
 * previews. Live chunk rendering uses the native Fabric renderer directly.
 */
public final class SodiumTerrain {
    private static final ThreadLocal<SodiumTerrain> ACTIVE = new ThreadLocal<>();

    final BlockAndTintGetter world;
    final BlockPos pos;
    final List<GeometryQuad> glass = new ArrayList<>();
    boolean translucent;
    private final Scratch scratch;
    private int used;

    public static final class Scratch {
        // A synchronous worker may reuse its storage only after both passes.
        // Allocate individual rows lazily and leave cached previews independent.
        private final int[][] vertices = new int[3600][];
        private QuadEmitter editor;
    }

    static final class Quads extends ArrayList<GeometryQuad> {
        private final SodiumTerrain terrain;

        Quads(SodiumTerrain terrain, int capacity) {
            super(capacity);
            this.terrain = terrain;
        }

        // copyFrom fully overwrites this editor. No vertices are emitted to
        // its builder, so one is sufficient even for a whole wall of panels.
        QuadEmitter editor(Renderer renderer) {
            if (terrain == null || terrain.scratch == null) return renderer.mutableMesh().emitter();
            var scratch = terrain.scratch;
            if (scratch.editor == null) scratch.editor = renderer.mutableMesh().emitter();
            return scratch.editor;
        }

        void add(QuadView q, TextureAtlasSprite sprite) {
            if (terrain == null || terrain.scratch == null || terrain.used >= terrain.scratch.vertices.length) {
                add(new GeometryQuad(q, sprite));
                return;
            }
            int row = terrain.used++;
            var pool = terrain.scratch.vertices;
            if (pool[row] == null) pool[row] = new int[32];
            add(new GeometryQuad(q, sprite, pool[row]));
        }
    }

    public SodiumTerrain(BlockAndTintGetter world, BlockPos pos) {
        this(world, pos, null);
    }

    public SodiumTerrain(BlockAndTintGetter world, BlockPos pos, Scratch scratch) {
        this.scratch = scratch;
        this.world = world;
        this.pos = pos;
    }

    public static boolean furniture(OikosModel model) {
        return model instanceof TableModel || model instanceof ChairModel || model instanceof CabinetModel || model instanceof PanellingModel || model instanceof PanelDoorModel
                || model instanceof BookshelfModel || model instanceof OpenDoorModel || model instanceof PictureLightModel
                || model instanceof LightFixtureModel || model instanceof PolishedModel || model instanceof CofferModel
                || model instanceof JoineryModel || model instanceof CorniceModel || model instanceof BedroomModel || model instanceof SofaModel
                || model instanceof RailingModel || model instanceof WineRackModel || model instanceof BathroomModel
                || model instanceof WindowModel || model instanceof SpiralStairModel;
    }

    // A room preview needs the same world-aware quads but does not install
    // a terrain renderer or change which mesh path the game uses.
    boolean preview;

    void preview(Runnable draw) {
        preview = true;
        var previous = ACTIVE.get();
        ACTIVE.set(this);
        try {
            draw.run();
        } finally {
            preview = false;
            if (previous == null) ACTIVE.remove();
            else ACTIVE.set(previous);
        }
    }

    static SodiumTerrain current() {
        return ACTIVE.get();
    }

    public static boolean glassPass() {
        var active = current();
        return active != null && active.translucent;
    }

    // Sodium batches by face. Putting the entire case in the translucent
    // layer lets panes write depth before the back and contents are drawn.
    public void render(Runnable draw) {
        ACTIVE.set(this);
        try {
            draw.run();
            if (!glass.isEmpty()) {
                translucent = true;
                draw.run();
            }
        } finally {
            ACTIVE.remove();
        }
    }
}
