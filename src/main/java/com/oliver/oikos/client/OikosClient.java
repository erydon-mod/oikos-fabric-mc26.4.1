package com.oliver.oikos.client;

import com.oliver.oikos.BathroomBlock;
import com.oliver.oikos.BookBinding;
import com.oliver.oikos.CabinetBlock;
import com.oliver.oikos.CofferedCeilingBlock;
import com.oliver.oikos.ChairBlock;
import com.oliver.oikos.TableBlock;
import com.oliver.oikos.HingeMotion;
import com.oliver.oikos.LightFixture;
import com.oliver.oikos.Oikos;
import com.oliver.oikos.PanelDoorBlock;
import com.oliver.oikos.PanellingBlock;
import com.oliver.oikos.RailingBlock;
import com.oliver.oikos.ShallowStairsBlock;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.StairBlock;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.fabric.api.client.model.loading.v1.ModelLoadingPlugin;
import net.fabricmc.fabric.api.client.renderer.v1.Renderer;
import net.fabricmc.fabric.api.client.renderer.v1.mesh.Mesh;
import com.mojang.math.Quadrant;
import net.minecraft.client.renderer.texture.TextureAtlasSprite;
import net.minecraft.client.resources.model.sprite.Material;
import net.minecraft.resources.Identifier;
import net.minecraft.core.Direction;

import java.util.HashMap;
import java.util.Map;
import java.util.List;
import java.util.concurrent.ConcurrentHashMap;
import java.util.function.Function;

public final class OikosClient implements ClientModInitializer {
    private static final Identifier PULL = Identifier.fromNamespaceAndPath(Oikos.MOD_ID, "block/door_pull");

    @Override
    public void onInitializeClient() {
        ModelLoadingPlugin.register(OikosClient::registerModels);
        ClientTickEvents.START_LEVEL_TICK.register(world -> HingeMotion.advance());
        DoorAnimations.register();
        RailingSections.register();
        PictureLighting.register();
        net.minecraft.core.Registry.register(net.minecraft.client.core.registries.BuiltInClientRegistries.BLOCK_ENTITY_RENDERER,
                net.minecraft.core.registries.BuiltInRegistries.BLOCK_ENTITY_TYPE.getKey(Oikos.SWITCH_ENTITY),
                (net.minecraft.client.renderer.blockentity.BlockEntityRendererProvider<com.oliver.oikos.SwitchBlockEntity,
                        SwitchLabelRenderer.State>) SwitchLabelRenderer::new);
        SwitchScreen.register();
        BathroomWater.register();
    }

    static Renderer activeRenderer() {
        try {
            return Renderer.get();
        } catch (UnsupportedOperationException unregistered) {
            // Renderer API 18 throws when no rendering plug-in is installed.
            return null;
        }
    }

    static Renderer meshRenderer() {
        Renderer active = activeRenderer();
        // Keep mesh generation available to previews and vanilla model fallbacks.
        return active != null ? active : net.fabricmc.fabric.impl.client.indigo.renderer.IndigoRenderer.INSTANCE;
    }

    private static void registerModels(ModelLoadingPlugin.Context context) {
        var models = new Models(meshRenderer());
        java.util.Set<Identifier> parts = new java.util.LinkedHashSet<>();
        java.util.Collections.addAll(parts, PULL);
        for (var coffer : Oikos.COFFERS) {
            for (var mount : CofferedCeilingBlock.Mount.values()) {
                java.util.Collections.addAll(parts, CofferModel.part(coffer, mount));
            }
        }
        for (BookBinding binding : BookBinding.values()) {
            for (int i = 0; i < Synapheia.LAYOUTS; i++) {
                java.util.Collections.addAll(parts, bookId(binding, i), jointId(binding, i, "left"), jointId(binding, i, "right"));
            }
            java.util.Collections.addAll(parts, jointId(binding, Synapheia.LAYOUTS, "left"),
                    jointId(binding, Synapheia.LAYOUTS, "right"));
        }
        context.addModel(net.fabricmc.fabric.api.client.model.loading.v1.ExtraModelKey.create(() -> "oikos:parts"),
                new net.fabricmc.fabric.api.client.model.loading.v1.UnbakedExtraModel<Boolean>() {
                    @Override public void resolveDependencies(net.minecraft.client.resources.model.ResolvableModel.Resolver resolver) {
                        parts.forEach(resolver::markDependency);
                    }
                    @Override public Boolean bake(net.minecraft.client.resources.model.ModelBaker baker) { return true; }
                });
        context.modifyBlockModelAfterBake().register((original, bake) -> {
            if (!Oikos.MOD_ID.equals(net.minecraft.core.registries.BuiltInRegistries.BLOCK.getKey(bake.state().getBlock()).getNamespace()))
                return original;
            var id = ModelKey.of(bake.state());
            return models.wrap(OikosModel.of(original), id, FurnitureBaker.of(bake.baker()),
                    material -> bake.baker().materials().get(material, id.id()::toString).sprite());
        });
        InventoryIcon.register(context, models);
    }

    // Scoped to one resource reload. Books depend on the binding and direction.
    // All 36 wood tiles and their projected boards are shared across bindings.
    static final class Models {
        private record Style(String wood, BookBinding binding) {}
        private record Books(BookBinding binding, Direction facing) {}
        private enum Form { SHELF, CLOSED, OPEN }
        private record Boards(String wood, Direction facing, Form form) {}
        private record Case(Style style, Direction facing, Form form) {}

        private final Map<String, ChairBlock> chairs = new HashMap<>();
        private FurnitureMeshes chairShapes;
        private final Map<ModelKey, SofaModel.Key> sofas = new HashMap<>();
        private SofaModel.Library sofaShapes;
        private WineRackModel.Library racks;
        private final SpiralStairModel.Library spirals;
        private WindowModel.Library windows;
        private final Map<String, WineRackModel> rackModels = new HashMap<>();
        private final Map<ModelKey, BedroomModel.Key> bedroom = new HashMap<>();
        private BedroomModel.Library bedroomShapes;
        private final Map<CofferedCeilingBlock, CofferModel> coffers = new ConcurrentHashMap<>();
        private FurnitureMeshes joineryShapes;
        private FurnitureMeshes gothicAlcoves;
        private final Map<ModelKey, BlockState> joinery = new HashMap<>();
        private FurnitureMeshes railingShapes;
        private GeorgianWallMeshes wallShapes;
        private final Map<String, RailingBlock> railings = new HashMap<>();
        private final Map<RailingBlock, RailingModel.Parts> railingParts = new HashMap<>();
        private final Map<RailingBlock, RailingModel> railingModels = new HashMap<>();
        private final Map<String, TableBlock> tables = new HashMap<>();
        private FurnitureMeshes tableShapes;
        private FurnitureMeshes corniceShapes;
        private FurnitureMeshes lightShapes;
        private LightFixtureModel.Library fixtures;
        private final Map<String, BathroomBlock> bathrooms = new HashMap<>();
        private FurnitureMeshes bathroomShapes;

        private record Panel(PanellingBlock block, Direction front, PanellingBlock.Part part) {}
        private final Map<PanellingBlock, List<GeometryQuad>> panelCoffers = new ConcurrentHashMap<>();
        private final Map<Panel, PanellingModel> panelModels = new ConcurrentHashMap<>();
        private final Map<String, PanellingBlock> panelling = new HashMap<>();
        private PanellingMeshes panelShapes;
        private FurnitureMeshes doorFittings;
        private final Map<String, PanelDoorBlock> panelDoors = new HashMap<>();
        private final Map<PanelDoorBlock, PanelDoorModel> doorModels = new ConcurrentHashMap<>();

        private record Cabinet(CabinetBlock block, Direction front, CabinetBlock.Part part) {}
        private final Map<Cabinet, CabinetModel> cabinetModels = new ConcurrentHashMap<>();
        private final Renderer renderer;
        private final DoorLeaves.Rows rows;
        private final Map<String, CabinetBlock> cabinets = new HashMap<>();
        private CabinetMeshes library;
        private final Map<String, Style> styles = new HashMap<>();
        private record Surface(BlockState state, String pattern, String trim) {}
        private final FloorInlay.Layouts floors = new FloorInlay.Layouts();
        private final Map<String, FloorInlay.Library> inlays = new ConcurrentHashMap<>();
        private final Map<ModelKey, Surface> polishedStates = new HashMap<>();
        private final Map<String, PolishedModel.Library> polished = new ConcurrentHashMap<>();
        private final Map<Books, BookshelfModel.Bank> books = new ConcurrentHashMap<>();
        private final Map<Books, BookshelfModel.Bank> doorBooks = new ConcurrentHashMap<>();
        private final Map<Direction, Mesh> doorPulls = new ConcurrentHashMap<>();
        private final Map<String, TextureAtlasSprite[]> tiles = new ConcurrentHashMap<>();
        private final Map<Boards, BookshelfModel.Panels[]> boards = new ConcurrentHashMap<>();
        private final Map<Direction, OikosModel> pulls = new ConcurrentHashMap<>();
        private final Map<String, DoorLeaves.Casework> casework = new ConcurrentHashMap<>();
        private final Map<Style, DoorLeaves> leaves = new ConcurrentHashMap<>();
        private final Map<Case, OikosModel> cases = new ConcurrentHashMap<>();

        Models(Renderer renderer) {
            this.renderer = renderer != null ? renderer : meshRenderer();
            rows = new DoorLeaves.Rows(this.renderer);
            spirals = new SpiralStairModel.Library(this.renderer);
            Oikos.POLISHED.forEach((path, block) -> registerSurface(path, block, path.substring(0, path.indexOf('_')), null));
            Oikos.PARQUET.forEach((path, block) -> registerSurface(path, block, path.substring(0, path.lastIndexOf('_')), null));
            Oikos.INLAID.forEach((path, floor) -> registerSurface(path, floor.block(), floor.pattern(), floor.trim()));
            Oikos.JOINERY.forEach((path, block) -> {
                for (var state : block.getStateDefinition().getPossibleStates()) joinery.put(ModelKey.of(state), state);
                joinery.put(new ModelKey(Identifier.fromNamespaceAndPath(Oikos.MOD_ID, path), "inventory"), block.defaultBlockState());
            });
            for (var sofa : Oikos.SOFAS) {
                for (var state : sofa.getStateDefinition().getPossibleStates()) {
                    sofas.put(ModelKey.of(state), new SofaModel.Key(sofa, state));
                }
                sofas.put(new ModelKey(Identifier.fromNamespaceAndPath(Oikos.MOD_ID, sofa.path()), "inventory"), new SofaModel.Key(sofa, null));
            }
            for (var piece : Oikos.BEDROOM) {
                for (var state : ((Block) piece).getStateDefinition().getPossibleStates()) {
                    bedroom.put(ModelKey.of(state), new BedroomModel.Key(piece, state));
                }
                bedroom.put(new ModelKey(Identifier.fromNamespaceAndPath(Oikos.MOD_ID, piece.path()), "inventory"), new BedroomModel.Key(piece, null));
            }
            for (var block : Oikos.BATHROOMS) bathrooms.put(block.path(), block);
            for (var block : Oikos.TABLES) tables.put(block.path(), block);
            for (var block : Oikos.RAILINGS) railings.put(block.path(), block);
            for (var block : Oikos.CHAIRS) {
                chairs.put(block.path(), block);
            }
            for (var door : Oikos.PANEL_DOORS) panelDoors.put(door.path(), door);
            for (var block : Oikos.PANELLING) {
                panelling.put(block.wood() + "_" + block.style() + "_panelling", block);
            }
            for (var block : Oikos.CABINETS) {
                cabinets.put(block.wood() + "_" + block.style() + "_cabinet", block);
            }
            for (BookBinding binding : BookBinding.values()) {
                for (String wood : Oikos.WOODS) {
                    var style = new Style(wood, binding);
                    String shelf = binding.shelfId(wood);
                    styles.put(shelf, style);
                    styles.put(shelf + "_door", style);
                }
            }
        }

        private void registerSurface(String path, Block block, String pattern, String trim) {
            if (trim != null) FloorInlay.requireLegacy(path, trim);
            boolean flooring = path.endsWith("_block") || path.endsWith("_layer") || path.endsWith("_stairs");
            for (var state : block.getStateDefinition().getPossibleStates()) {
                polishedStates.put(ModelKey.of(state), new Surface(state, pattern, trim));
                if (flooring) floors.register(state, pattern, trim);
            }
            if (trim != null || block instanceof ShallowStairsBlock) {
                var icon = new ModelKey(Identifier.fromNamespaceAndPath(Oikos.MOD_ID, path), "inventory");
                var state = block.defaultBlockState();
                if (block instanceof StairBlock) state = state.setValue(StairBlock.FACING, Direction.SOUTH);
                polishedStates.put(icon, new Surface(state, pattern, trim));
            }
        }

        OikosModel wrap(OikosModel model, ModelKey id, FurnitureBaker baker, Function<Material, TextureAtlasSprite> textures) {
            var stair = Oikos.SPIRALS.get(id.id().getPath());
            if (stair != null) return spirals.wrap(model, id.variant(),
                    tiles.computeIfAbsent(stair.wood(), w -> loadTiles(w, textures)));
            var window = Oikos.WINDOWS.get(id.id().getPath());
            if (window != null) return windows(textures).wrap(model, window, id.variant().equals("inventory"),
                    tiles.computeIfAbsent(window.wood, w -> loadTiles(w, textures)));
            if (Oikos.WINE_RACKS.containsKey(id.id().getPath())) return wineRack(model, id, textures);
            var railing = railings.get(id.id().getPath());
            if (railing != null) return railing(model, railing, id.variant().equals("inventory"), textures);
            if (id.id().getPath().endsWith("_coffered_ceiling") && !id.variant().equals("inventory")) {
                for (var coffer : Oikos.COFFERS) if (id.id().getPath().equals(coffer.path())) {
                    String opposite = Oikos.inlayWood(coffer.wood());
                    var main = tiles.computeIfAbsent(coffer.wood(), wood -> loadTiles(wood, textures));
                    var veneer = tiles.computeIfAbsent(opposite, wood -> loadTiles(wood, textures));
                    return coffers.computeIfAbsent(coffer, key -> new CofferModel(model, key, baker, renderer, main, veneer));
                }
            }
            if (id.id().getPath().endsWith("_cornice") && !id.variant().equals("inventory")) {
                for (var trim : Oikos.CORNICES) if (id.id().getPath().equals(trim.path())) {
                    String other = Oikos.inlayWood(trim.wood());
                    return new CorniceModel(model, cornices(), trim.style(),
                            tiles.computeIfAbsent(trim.wood(), w -> loadTiles(w, textures)),
                            tiles.computeIfAbsent(other, w -> loadTiles(w, textures)));
                }
            }
            var surface = polishedStates.get(id);
            if (surface != null) {
                var surfaces = floorLibrary(surface.pattern(), textures);
                boolean item = "inventory".equals(id.variant());
                FloorInlay border = null;
                PolishedModel.Library field = null;
                if (surface.trim() != null) {
                    var trim = inlays.computeIfAbsent(surface.trim(), key -> new FloorInlay.Library(renderer,
                            loadTiles("inlay/" + key, textures, FloorInlay.TILES)));
                    border = new FloorInlay(floors, surface.state(), trim);
                    // Only a polished rim inherits the adjoining parquet.
                    // Explicit inlaid patterns and inventory icons keep their own grain.
                    if (!item && Oikos.WOODS.contains(surface.pattern())) {
                        field = floorLibrary(surface.pattern() + "_herringbone", textures);
                    }
                }
                return surfaces.wrap(model, surface.state(), item, border, field);
            }
            var joineryState = joinery.get(id);
            if (joineryState != null) {
                String wood = id.id().getPath().substring(0, id.id().getPath().indexOf('_'));
                String other = Oikos.inlayWood(wood);
                return new JoineryModel(model, joineryShapes(joineryState), joineryState, "inventory".equals(id.variant()),
                        tiles.computeIfAbsent(wood, w -> loadTiles(w, textures)),
                        tiles.computeIfAbsent(other, w -> loadTiles(w, textures)));
            }
            var seat = sofas.get(id);
            if (seat != null) return sofa(model, seat, textures);
            var piece = bedroom.get(id);
            if (piece != null) return bedroom(model, piece, textures);
            TableBlock table = tables.get(id.id().getPath());
            if (table != null) return table(model, table, id.variant(), textures);
            Style style = styles.get(id.id().getPath());
            CabinetBlock cabinet = cabinets.get(id.id().getPath());
            var door = panelDoors.get(id.id().getPath());
            if (door != null && id.variant().contains("facing=")) {
                return doorModels.computeIfAbsent(door, d -> new PanelDoorModel(model, fittings(textures),
                        d.style(), tiles.computeIfAbsent(d.wood(), w -> loadTiles(w, textures)),
                        tiles.computeIfAbsent(Oikos.inlayWood(d.wood()), w -> loadTiles(w, textures))));
            }
            PanellingBlock panel = panelling.get(id.id().getPath());
            ChairBlock chair = chairs.get(id.id().getPath());
            boolean plate = id.id().getPath().endsWith("_light_switch")
                    && Oikos.SWITCHES.stream().anyMatch(block -> block.path().equals(id.id().getPath()));
            LightFixture light = LightFixture.fromId(id.id().getPath());
            BathroomBlock fixture = bathrooms.get(id.id().getPath());
            if (!plate && light == null && style == null && cabinet == null && panel == null && chair == null && fixture == null) return model;
            String variant = id.variant();
            if (plate && variant.equals("inventory")) {
                return new LightFixtureModel(model, fixtures(textures), id.id().getPath(), Direction.NORTH, variant);
            }
            if (light != null && (light.spotlight() || variant.equals("inventory"))) return light(model, light, Direction.NORTH, variant, textures);
            if (fixture != null && variant.equals("inventory")) {
                return bathroom(model, fixture, Direction.NORTH, variant, textures);
            }
            if (chair != null && variant.equals("inventory")) {
                return chair(model, chair, Direction.NORTH, true, false, textures);
            }
            int start = variant.indexOf("facing=");
            if (start < 0) return model;
            int comma = variant.indexOf(',', start);
            Direction front = Direction.byName(variant.substring(start + 7, comma < 0 ? variant.length() : comma));
            if (front == null || front.getAxis() == Direction.Axis.Y) return model;
            if (plate) return new LightFixtureModel(model, fixtures(textures), id.id().getPath(), front, variant);
            if (light != null) return light(model, light, front, variant, textures);
            if (fixture != null) return bathroom(model, fixture, front, variant, textures);
            if (chair != null) return chair(model, chair, front, false, variant.contains("half=upper"), textures);
            if (panel != null) {
                var profile = PanellingBlock.Part.SINGLE;
                for (var part : PanellingBlock.Part.values()) {
                    if (variant.contains("part=" + part.getSerializedName())) {
                        profile = part;
                        break;
                    }
                }
                // Multiface states share the single-wall wrapper. Select each
                // face's actual carving from its own neighbours at mesh time.
                return panelModels.computeIfAbsent(new Panel(panel, front, profile), key -> {
                    var main = tiles.computeIfAbsent(panel.wood(), w -> loadTiles(w, textures));
                    String opposite = Oikos.inlayWood(panel.wood());
                    var veneer = tiles.computeIfAbsent(opposite, w -> loadTiles(w, textures));
                    var carving = panelCoffers.computeIfAbsent(panel, block -> {
                        var cofferId = Identifier.fromNamespaceAndPath(Oikos.MOD_ID, "block/" + block.wood() + "_" + block.style() + "_coffered_ceiling");
                        return PanellingModel.carving(baker.bake(cofferId, Quadrant.R0));
                    });
                    return new PanellingModel(model, panels(), main, veneer, panel.style(), front, key.part(), carving);
                });
            }
            if (cabinet != null) {
                for (var part : CabinetBlock.Part.values()) {
                    if (variant.contains("part=" + part.getSerializedName())) {
                        return cabinetModels.computeIfAbsent(new Cabinet(cabinet, front, part), key -> {
                            var main = tiles.computeIfAbsent(cabinet.wood(), w -> loadTiles(w, textures));
                            String opposite = Oikos.inlayWood(cabinet.wood());
                            var other = tiles.computeIfAbsent(opposite, w -> loadTiles(w, textures));
                            return new CabinetModel(model, library(textures), main, other, cabinet.style(), front, part);
                        });
                    }
                }
                return model;
            }
            // A closed door and an ordinary shelf have different depths.
            // Reversed open states use the same frame as the opposite facing.
            boolean open = variant.contains(",open=true");
            Form form = open ? Form.OPEN : id.id().getPath().endsWith("_door") ? Form.CLOSED : Form.SHELF;
            Direction side = open && variant.contains("swing_back=true") ? front.getOpposite() : front;
            return cases.computeIfAbsent(new Case(style, side, form), key -> {
                TextureAtlasSprite[] grain = tiles.computeIfAbsent(style.wood, wood -> loadTiles(wood, textures));
                var frame = boards.computeIfAbsent(new Boards(style.wood, side, form),
                        k -> BookshelfModel.bakeCabinet(model, renderer, grain, open));
                if (open) {
                    DoorLeaves panels = leaves.computeIfAbsent(style, s -> bakeLeaves(s, baker, grain));
                    return new OpenDoorModel(model, frame, panels);
                }
                if (form == Form.CLOSED) {
                    var handle = doorPulls.computeIfAbsent(front, f -> {
                        var source = pull(f, baker);
                        return BookshelfModel.bakePull(BookshelfModel.mountPull(source, renderer, f), renderer);
                    });
                    return new BookshelfModel(model, front, doorBank(style.binding, front, baker), null, frame, handle);
                }
                return new BookshelfModel(model, front, bank(style.binding, front, baker),
                        bank(style.binding, front.getOpposite(), baker), frame, null);
            });
        }

        private BookshelfModel.Bank doorBank(BookBinding binding, Direction front, FurnitureBaker baker) {
            return doorBooks.computeIfAbsent(new Books(binding, front),
                    key -> bank(binding, front, baker).inDoor(renderer, front));
        }

        private synchronized BathroomModel bathroom(OikosModel model, BathroomBlock block, Direction front,
                                                     String variant, Function<Material, TextureAtlasSprite> textures) {
            if (bathroomShapes == null) {
                var palette = Identifier.fromNamespaceAndPath(Oikos.MOD_ID, "block/bathroom/palette");
                var brass = Identifier.fromNamespaceAndPath(Oikos.MOD_ID, "block/cabinet/brass");
                bathroomShapes = new FurnitureMeshes(renderer, "/assets/oikos/bathroom/meshes.bin.gz",
                        textures.apply(new Material(palette)),
                        textures.apply(new Material(brass)),
                        textures.apply(new Material(
                                Identifier.fromNamespaceAndPath("minecraft", "block/water_still"))));
            }
            var parts = Synapheia.bathroomParts(bathroomShapes, block, front, variant);
            return new BathroomModel(model, bathroomShapes, parts, block, front, variant);
        }

        private synchronized LightFixtureModel.Library fixtures(Function<Material, TextureAtlasSprite> textures) {
            if (fixtures == null) {
                fixtures = new LightFixtureModel.Library(renderer, path -> sprite(textures, "block/lights/" + path),
                        path -> sprite(textures, "block/" + path));
            }
            return fixtures;
        }

        private synchronized OikosModel light(OikosModel model, LightFixture fixture, Direction front, String variant,
                                              Function<Material, TextureAtlasSprite> textures) {
            boolean item = variant.equals("inventory"), lit = variant.contains("lit=true");
            if (fixture != LightFixture.GEORGIAN_PICTURE) {
                return new LightFixtureModel(model, fixtures(textures), fixture, front, variant);
            }
            if (lightShapes == null) {
                lightShapes = new FurnitureMeshes(renderer, "/assets/oikos/lights/meshes.bin.gz",
                        sprite(textures, "block/light/diffuser"), sprite(textures, "block/cabinet/brass"));
            }
            return new PictureLightModel(model, lightShapes, front, item,
                    lit ? sprite(textures, "block/light/diffuser_lit") : null, variant.contains("size=large"));
        }

        private static TextureAtlasSprite sprite(Function<Material, TextureAtlasSprite> textures, String path) {
            return textures.apply(new Material(
                    Identifier.fromNamespaceAndPath(Oikos.MOD_ID, path)));
        }

        private synchronized WindowModel.Library windows(Function<Material, TextureAtlasSprite> textures) {
            if (windows == null) windows = new WindowModel.Library(renderer, sprite(textures, "block/wine/glass"),
                    sprite(textures, "block/window/lead"), sprite(textures, "block/bedroom/silver"),
                    sprite(textures, "block/lights/bronze"));
            return windows;
        }

        private synchronized FurnitureMeshes joineryShapes(BlockState state) {
            if (JoineryModel.fittedGothic(state)) {
                if (gothicAlcoves == null) gothicAlcoves = new FurnitureMeshes(renderer,
                        "/assets/oikos/joinery/gothic_alcove.bin.gz", null);
                return gothicAlcoves;
            }
            if (joineryShapes == null) joineryShapes = new FurnitureMeshes(renderer,
                    "/assets/oikos/joinery/meshes.bin.gz", null);
            return joineryShapes;
        }

        private synchronized RailingModel railing(OikosModel model, RailingBlock block, boolean item,
                                                  Function<Material, TextureAtlasSprite> textures) {
            if (block.timber()) {
                if (wallShapes == null) wallShapes = new GeorgianWallMeshes(renderer);
                var boards = tiles.computeIfAbsent(block.material(), wood -> loadTiles(wood, textures));
                if (item) return new RailingModel(model, wallShapes, boards, true);
                return railingModels.computeIfAbsent(block, key -> new RailingModel(model, wallShapes, boards, false));
            }
            if (railingShapes == null) railingShapes = new FurnitureMeshes(renderer,
                    "/assets/oikos/railings/meshes.bin.gz", null);
            var parts = railingParts.computeIfAbsent(block, key -> new RailingModel.Parts(railingShapes,
                    key.style(), sprite(textures, key.metal().equals("iron") ? "block/lights/iron" : "block/cabinet/brass")));
            if (item) return new RailingModel(model, parts, true);
            return railingModels.computeIfAbsent(block, key -> new RailingModel(model, parts, false));
        }

        private synchronized SofaModel sofa(OikosModel model, SofaModel.Key key,
                                             Function<Material, TextureAtlasSprite> textures) {
            if (sofaShapes == null) {
                sofaShapes = new SofaModel.Library(renderer, path -> sprite(textures, "block/" + path));
            }
            var main = tiles.computeIfAbsent(key.sofa().wood(), wood -> loadTiles(wood, textures));
            return new SofaModel(model, sofaShapes, main, key);
        }

        private synchronized BedroomModel bedroom(OikosModel model, BedroomModel.Key key,
                                                   Function<Material, TextureAtlasSprite> textures) {
            if (bedroomShapes == null) {
                bedroomShapes = new BedroomModel.Library(renderer, path -> sprite(textures, "block/" + path));
            }
            var main = tiles.computeIfAbsent(key.piece().wood(), wood -> loadTiles(wood, textures));
            String other = Oikos.inlayWood(key.piece().wood());
            var veneer = tiles.computeIfAbsent(other, wood -> loadTiles(wood, textures));
            return new BedroomModel(model, bedroomShapes, main, veneer, key);
        }

        private synchronized TableModel table(OikosModel model, TableBlock block, String variant,
                                              Function<Material, TextureAtlasSprite> textures) {
            if (tableShapes == null) {
                tableShapes = new FurnitureMeshes(renderer, "/assets/oikos/tables/meshes.bin.gz", null);
            }
            var timber = tiles.computeIfAbsent(block.wood(), wood -> loadTiles(wood, textures));
            String opposite = Oikos.inlayWood(block.wood());
            var veneer = tiles.computeIfAbsent(opposite, wood -> loadTiles(wood, textures));
            return new TableModel(model, tableShapes, timber, veneer, block.style(),
                    variant.equals("height=low"), variant.equals("inventory"));
        }

        private synchronized WineRackModel wineRack(OikosModel model, ModelKey id,
                                                     Function<Material, TextureAtlasSprite> textures) {
            if (racks == null) racks = new WineRackModel.Library(renderer, sprite(textures, "block/wine/palette"),
                    sprite(textures, "block/wine/glass"), library(textures), sprite(textures, "block/lights/bulb"),
                    sprite(textures, "block/lights/bulb_lit"));
            String wood = id.id().getPath().substring(0, id.id().getPath().indexOf('_'));
            var boards = tiles.computeIfAbsent(wood, w -> loadTiles(w, textures));
            if (id.variant().equals("inventory")) return new WineRackModel(model, racks, boards, true);
            return rackModels.computeIfAbsent(wood, w -> new WineRackModel(model, racks, boards, false));
        }

        private synchronized ChairModel chair(OikosModel model, ChairBlock block, Direction front,
                                              boolean item, boolean upper, Function<Material, TextureAtlasSprite> textures) {
            if (chairShapes == null) {
                var gilt = Identifier.fromNamespaceAndPath(Oikos.MOD_ID, "block/chair/gilt");
                chairShapes = new FurnitureMeshes(renderer, "/assets/oikos/chairs/meshes.bin.gz",
                        textures.apply(new Material(gilt)));
            }
            var timber = tiles.computeIfAbsent(block.wood(), wood -> loadTiles(wood, textures));
            String opposite = Oikos.inlayWood(block.wood());
            var veneer = tiles.computeIfAbsent(opposite, wood -> loadTiles(wood, textures));
            return new ChairModel(model, chairShapes, timber, veneer, block.design(), front, item, upper);
        }

        private PolishedModel.Library floorLibrary(String pattern, Function<Material, TextureAtlasSprite> textures) {
            return polished.computeIfAbsent(pattern, key -> new PolishedModel.Library(renderer,
                    tiles.computeIfAbsent(key, w -> loadTiles(w, textures))));
        }

        private synchronized FurnitureMeshes cornices() {
            if (corniceShapes == null) {
                corniceShapes = new FurnitureMeshes(renderer, "/assets/oikos/cornices/meshes.bin.gz", null);
            }
            return corniceShapes;
        }

        private synchronized FurnitureMeshes fittings(Function<Material, TextureAtlasSprite> textures) {
            if (doorFittings == null) doorFittings = new FurnitureMeshes(renderer,
                    "/assets/oikos/doors/meshes.bin.gz", null, sprite(textures, "block/cabinet/brass"));
            return doorFittings;
        }

        private synchronized PanellingMeshes panels() {
            if (panelShapes == null) {
                panelShapes = new PanellingMeshes(renderer);
            }
            return panelShapes;
        }

        private synchronized CabinetMeshes library(Function<Material, TextureAtlasSprite> textures) {
            if (library == null) {
                var palette = Identifier.fromNamespaceAndPath(Oikos.MOD_ID, "block/cabinet/palette");
                var brass = Identifier.fromNamespaceAndPath(Oikos.MOD_ID, "block/cabinet/brass");
                library = new CabinetMeshes(renderer,
                        textures.apply(new Material(palette)),
                        textures.apply(new Material(brass)));
            }
            return library;
        }

        private DoorLeaves bakeLeaves(Style style, FurnitureBaker baker, TextureAtlasSprite[] grain) {
            var body = casework.computeIfAbsent(style.wood, wood -> {
                var door = Identifier.fromNamespaceAndPath(Oikos.MOD_ID, "block/" + style.binding.shelfId(wood) + "_door");
                return DoorLeaves.Casework.bake(baker.bake(door, Quadrant.R0),
                        renderer, grain, BookshelfModel.bakePull(pull(Direction.NORTH, baker), renderer));
            });
            return new DoorLeaves(body, doorBank(style.binding, Direction.NORTH, baker), rows);
        }

        private OikosModel pull(Direction front, FurnitureBaker baker) {
            return pulls.computeIfAbsent(BookshelfModel.pullFacing(front),
                    axis -> baker.bake(PULL, rotation(axis)));
        }

        private BookshelfModel.Bank bank(BookBinding binding, Direction side, FurnitureBaker baker) {
            return books.computeIfAbsent(new Books(binding, side), key -> bakeBooks(binding, side, baker, renderer));
        }
    }

    private static Identifier bookId(BookBinding binding, int layout) {
        return Identifier.fromNamespaceAndPath(Oikos.MOD_ID, binding.modelRoot() + "books/" + layout);
    }

    private static Identifier jointId(BookBinding binding, int layout, String end) {
        String name = layout == Synapheia.LAYOUTS ? "edge" : Integer.toString(layout);
        return Identifier.fromNamespaceAndPath(Oikos.MOD_ID, binding.modelRoot() + "join/" + name + "_" + end);
    }

    private static TextureAtlasSprite[] loadTiles(String wood, Function<Material, TextureAtlasSprite> textureGetter) {
        return loadTiles(wood, textureGetter, Synapheia.TILES);
    }

    private static TextureAtlasSprite[] loadTiles(String wood, Function<Material, TextureAtlasSprite> textureGetter, int count) {
        TextureAtlasSprite[] tiles = new TextureAtlasSprite[count];
        for (int i = 0; i < tiles.length; i++) {
            Identifier texture = Identifier.fromNamespaceAndPath(Oikos.MOD_ID, "block/" + wood + "/" + i);
            tiles[i] = textureGetter.apply(new Material(texture));
        }
        return tiles;
    }

    static Quadrant rotation(Direction side) {
        return switch (side) {
            case NORTH -> Quadrant.R0;
            case EAST -> Quadrant.R90;
            case SOUTH -> Quadrant.R180;
            case WEST -> Quadrant.R270;
            default -> throw new IllegalArgumentException("Books face horizontally");
        };
    }

    private static BookshelfModel.Bank bakeBooks(BookBinding binding, Direction side, FurnitureBaker baker, Renderer renderer) {
        var bank = new BookshelfModel.Books[Synapheia.LAYOUTS];
        var left = new BookshelfModel.Books[Synapheia.LAYOUTS + 1];
        var right = new BookshelfModel.Books[Synapheia.LAYOUTS + 1];
        Quadrant rotation = rotation(side);
        for (int i = 0; i < bank.length; i++) {
            bank[i] = BookshelfModel.Books.bake(baker.bake(bookId(binding, i), rotation), renderer);
        }
        for (int i = 0; i < left.length; i++) {
            left[i] = BookshelfModel.Books.bake(baker.bake(jointId(binding, i, "left"), rotation), renderer);
            right[i] = BookshelfModel.Books.bake(baker.bake(jointId(binding, i, "right"), rotation), renderer);
        }
        return new BookshelfModel.Bank(bank, left, right);
    }
}
