package dev.caecorthus.sparkdlc.compat.mapcontent;

import dev.caecorthus.sparkdlc.compat.mapcontent.scene.SceneClimate;
import dev.caecorthus.sparkdlc.compat.mapcontent.scene.SceneCommerce;
import dev.caecorthus.sparkdlc.mapedit.MapEditConfig;
import dev.caecorthus.sparkdlc.round.mapreset.slime.NativeSlimeWorld;
import dev.doctor4t.wathe.api.event.GameEvents;
import dev.doctor4t.wathe.cca.GameWorldComponent;
import dev.doctor4t.wathe.game.GameFunctions;
import java.util.HashMap;
import java.util.IdentityHashMap;
import java.util.Map;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerBlockEntityEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerLifecycleEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerWorldEvents;
import net.fabricmc.fabric.api.event.player.UseBlockCallback;
import net.minecraft.nbt.NbtCompound;
import net.minecraft.nbt.NbtElement;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.util.ActionResult;
import net.minecraft.util.Hand;
import net.minecraft.util.math.BlockPos;

/** Scene metadata belongs to a template. Signal, device and player state belong to one live round. */
public final class LinkedMapScenes {
    private static final Map<ServerWorld, LinkedMapScenes> COPIES = new IdentityHashMap<>();
    private final ServerWorld world;
    private final NbtCompound settings;
    private final Map<BlockPos, NbtCompound> markers;
    private SceneClimate climate;
    private SceneCommerce devices;
    private SceneItemEffects items;
    private SceneSignals signals;

    private LinkedMapScenes(ServerWorld world, NbtCompound settings, Map<BlockPos, NbtCompound> markers) {
        this.world = world;
        this.settings = settings;
        this.markers = markers;
    }

    public static void register() {
        ServerWorldEvents.LOAD.register((server, world) -> attach(world));
        ServerBlockEntityEvents.BLOCK_ENTITY_LOAD.register((entity, world) -> {
            if (entity instanceof OriginalFogZoneBlock.Entity) {
                var copy = NativeSlimeWorld.find(world);
                if (copy == null || !copy.editor()) {
                    SceneClimate.loadFog(world, entity.getPos());
                }
            }
        });
        ServerBlockEntityEvents.BLOCK_ENTITY_UNLOAD.register((entity, world) -> {
            if (entity instanceof OriginalFogZoneBlock.Entity) {
                SceneClimate.unloadFog(world, entity.getPos());
            }
        });
        ServerWorldEvents.UNLOAD.register((server, world) -> {
            SceneClimate.forgetFog(world);
            var scene = COPIES.remove(world);
            if (scene != null) scene.stop();
        });
        ServerLifecycleEvents.SERVER_STOPPING.register(server -> {
            COPIES.values().forEach(LinkedMapScenes::stop);
            COPIES.clear();
        });
        GameEvents.ON_FINISH_FINALIZE.register((world, game) -> {
            var scene = COPIES.get(world);
            if (scene != null) scene.stop();
        });
        ServerTickEvents.END_WORLD_TICK.register(world -> {
            var scene = COPIES.get(world);
            if (scene != null) {
                scene.tick();
            } else {
                SceneClimate.tickPlacedFog(world, LinkedMapScenes::playing);
            }
        });
        UseBlockCallback.EVENT.register((player, world, hand, hit) -> {
            if (!(player instanceof ServerPlayerEntity p) || hand != Hand.MAIN_HAND) return ActionResult.PASS;
            var scene = COPIES.get(world);
            if (scene == null || !playing(p) || !scene.active()) return ActionResult.PASS;
            var pos = hit.getBlockPos();
            if (!scene.markers.containsKey(pos) || p.squaredDistanceTo(pos.toCenterPos()) > 36) return ActionResult.PASS;
            scene.start();
            return scene.devices.use(p, pos) || scene.climate.use(p, pos) ? ActionResult.SUCCESS : ActionResult.PASS;
        });
    }

    private static void attach(ServerWorld world) {
        var copy = NativeSlimeWorld.find(world);
        if (copy == null || copy.editor() || copy.world() != world) return;
        var metadata = copy.metadata();
        var source = metadata.getCompound("SparkDLCImport");
        if (source.getInt("sceneSchema") != 1) return;
        var area = MapEditConfig.playArea(metadata);
        var list = source.getList("sceneMarkers", NbtElement.COMPOUND_TYPE);
        if (area == null || list.size() > 4096) return;
        Map<BlockPos, NbtCompound> markers = new HashMap<>();
        for (var raw : list) {
            var nbt = (NbtCompound) raw;
            var pos = new BlockPos(nbt.getInt("x"), nbt.getInt("y"), nbt.getInt("z"));
            if (area.contains(pos.toCenterPos()) && world.isInBuildLimit(pos)) markers.put(pos, nbt);
        }
        // The editor may switch the map's status bar or dust cleaning off. The switches are read from the copy's
        // bridged configuration document, never from metadata(): that is the raw template metadata, and a converted
        // map no editor has published since has no switch leaves in it, which would read as "both off".
        // 编辑器可以关闭地图的状态条或清灰。开关取自副本已桥接的配置文档，绝不取自 metadata()：后者是原始模板元数据，
        // 此后未经编辑器发布的转换地图其中没有开关叶子，会被读作“两者皆关”。
        COPIES.put(world, new LinkedMapScenes(world, dev.caecorthus.sparkdlc.mapedit.MapTaskConfiguration.effectiveSceneSettings(
                copy.configDocument(), source.getCompound("sourceData").getCompound("settings")), Map.copyOf(markers)));
    }

    private boolean active() {
        return GameWorldComponent.KEY.get(world).getGameStatus() == GameWorldComponent.GameStatus.ACTIVE;
    }

    private static boolean playing(ServerPlayerEntity p) {
        return !p.isSpectator() && !p.isCreative() && p.isAlive() && GameFunctions.isPlayerPlayingAndAlive(p);
    }

    private void start() {
        if (signals != null) return;
        climate = new SceneClimate(world, settings, markers);
        devices = new SceneCommerce(world, settings, markers);
        items = new SceneItemEffects(world, climate);
        signals = new SceneSignals(world, markers);
    }

    private void tick() {
        if (!active()) { stop(); return; }
        start();
        var players = world.getPlayers(LinkedMapScenes::playing);
        items.tick(players);
        devices.tick(players);
        climate.tick(players);
        signals.tick(players);
    }

    private void stop() {
        if (signals == null) return;
        signals.close();
        items.close();
        devices.close();
        climate.close();
        dev.caecorthus.sparkdlc.compat.mapcontent.scene.SceneSabotage.finishRound(world);
        signals = null;
        items = null;
        devices = null;
        climate = null;
    }

    static SceneItemEffects items(ServerPlayerEntity p) {
        var scene = COPIES.get(p.getServerWorld());
        if (scene == null || !scene.active() || !playing(p)) return null;
        scene.start();
        return scene.items;
    }
}
